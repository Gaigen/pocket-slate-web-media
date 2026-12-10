package com.pocketslate.browser;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/** Resolves a public HLS stream and relays its requests from the local YouTube surface. */
final class YouTubeStream {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private static final Set<String> RESPONSE_HEADERS = Set.of("content-type", "content-length", "content-range");
    private static final int MAX_RESPONSE = 8 * 1024 * 1024;
    private static final String INVALID = error("stream");
    private static final int MAX_FORMATS_JSON = 3 * 1024 * 1024;

    enum StreamType { HLS, DASH, MP4 }
    private volatile Ticket active;
    private boolean closed;

    synchronized CompletableFuture<String> resolve(String videoId, StreamType type, YouTubeTools.Executables tools) {
        if (closed) return CompletableFuture.completedFuture(INVALID);
        if (active == null || type == StreamType.HLS || !active.videoId.equals(videoId)) {
            active = new Ticket(UUID.randomUUID(), videoId);
        }
        var ticket = active;
        return background(() -> resolve(ticket, type, tools));
    }

    synchronized void close() {
        closed = true;
        active = null;
    }

    CompletableFuture<String> media(String request) {
        var ticket = active;
        if (ticket == null || request.length() > 8192) return CompletableFuture.completedFuture(error("media_session"));
        var parts = request.split(" ", 4);
        if (parts.length != 4 || !ticket.id.toString().equals(parts[1])
                || !("-".equals(parts[2]) || parts[2].matches("bytes=[0-9]{1,14}-[0-9]{0,14}"))) {
            return CompletableFuture.completedFuture(error("media_request"));
        }
        try {
            var url = URI.create(parts[3]);
            if (ticket.dash != null && url.equals(ticket.dashUrl())) {
                return CompletableFuture.completedFuture(data(url, ticket.dash.getBytes(StandardCharsets.UTF_8)));
            }
            if (allowed(url)) return background(() -> read(ticket, url, parts[2]));
        } catch (IllegalArgumentException ignored) {
            // Invalid request from the page.
        }
        return CompletableFuture.completedFuture(error("media_address"));
    }

    private String resolve(Ticket ticket, StreamType type, YouTubeTools.Executables tools) {
        try {
            if (active != ticket) return INVALID;
            if (ticket.info == null) ticket.info = readFormats(ticket, tools);
            if (active != ticket) return INVALID;
            var formats = ticket.info.getAsJsonArray("formats");
            String original = value(ticket.info, "language");
            if (original.isBlank()) {
                for (var item : formats) {
                    var format = item.getAsJsonObject();
                    if (number(format, "language_preference") >= 10) {
                        original = value(format, "language");
                        if (!original.isBlank()) break;
                    }
                }
            }

            var reply = success();
            reply.addProperty("ticket", ticket.id.toString());
            reply.addProperty("language", original);
            long availableResolutions = formats.asList().stream().map(JsonElement::getAsJsonObject)
                    .filter(format -> "https".equals(value(format, "protocol")) && value(format, "vcodec").startsWith("avc1."))
                    .mapToInt(format -> (int) Math.min(number(format, "width"), number(format, "height")))
                    .filter(size -> size > 0).distinct().count();
            reply.addProperty("adaptiveResolutions", availableResolutions);
            URI source = switch (type) {
                case HLS -> select(formats, true, original);
                case MP4 -> select(formats, false, original);
                case DASH -> {
                    var dash = YouTubeDash.create(formats, value(ticket.info, "duration"), original,
                            address -> readIndex(ticket, address));
                    if (dash == null || active != ticket) yield null;
                    ticket.dash = dash;
                    yield ticket.dashUrl();
                }
            };
            if (source == null || active != ticket) return INVALID;
            reply.addProperty("url", source.toString());
            return reply.toString();
        } catch (ResolverMissing missing) {
            return error("resolver");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return INVALID;
        } catch (IOException | ExecutionException | TimeoutException | RuntimeException unavailable) {
            return INVALID;
        }
    }

    private static JsonObject readFormats(Ticket ticket, YouTubeTools.Executables tools)
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        Process process;
        try {
            process = new ProcessBuilder(tools.resolver(), "--ignore-config", "--no-plugin-dirs", "--no-playlist", "--no-warnings",
                    "--no-js-runtimes", "--js-runtimes", tools.node(), "--socket-timeout", "6", "--retries", "0", "--extractor-retries", "0",
                    "--skip-download", "--dump-single-json", "--", "https://www.youtube.com/watch?v=" + ticket.videoId)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException unavailable) {
            throw new ResolverMissing();
        }

        // Drain stdout while the process runs. Format metadata can exceed the OS pipe buffer.
        var stdout = CompletableFuture.supplyAsync(() -> {
            try (var input = process.getInputStream()) {
                return input.readNBytes(MAX_FORMATS_JSON + 1);
            } catch (IOException problem) {
                throw new java.io.UncheckedIOException(problem);
            }
        }, Thread::startVirtualThread);
        try {
            if (!process.waitFor(24, TimeUnit.SECONDS) || process.exitValue() != 0) throw new IOException("Format resolution failed");
            byte[] raw = stdout.get(2, TimeUnit.SECONDS);
            if (raw.length > MAX_FORMATS_JSON) throw new IOException("Format response exceeds limit");
            return JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    private static URI select(JsonArray formats, boolean adaptive, String original) {
        URI chosen = null;
        JsonObject best = null;
        var preference = Comparator.<JsonObject>comparingInt(format -> adaptive ? 0
                        : sameLanguage(value(format, "language"), original) ? 2 : value(format, "language").isBlank() ? 1 : 0)
                .thenComparingDouble(format -> adaptive ? 0 : number(format, "language_preference"))
                .thenComparingDouble(format -> number(format, "height"))
                .thenComparingDouble(format -> number(format, "tbr"));
        for (var item : formats) {
            var format = item.getAsJsonObject();
            String protocol = value(format, "protocol");
            if (adaptive ? !protocol.startsWith("m3u8")
                    : !"https".equals(protocol) || !"mp4".equals(value(format, "ext"))
                    || "none".equals(value(format, "vcodec")) || "none".equals(value(format, "acodec"))) continue;
            if ("true".equals(value(format, "has_drm"))) continue;
            var url = mediaUri(value(format, adaptive ? "manifest_url" : "url"));
            if (url == null || adaptive != "manifest.googlevideo.com".equalsIgnoreCase(url.getHost())) continue;
            if (best == null || preference.compare(format, best) >= 0) {
                best = format;
                chosen = url;
            }
        }
        return chosen;
    }

    private byte[] readIndex(Ticket ticket, URI address) {
        var index = JsonParser.parseString(read(ticket, address, "bytes=0-65535")).getAsJsonObject();
        return index.get("ok").getAsBoolean() ? Base64.getDecoder().decode(value(index, "data")) : null;
    }

    static boolean sameLanguage(String left, String right) {
        return !left.isBlank() && !right.isBlank()
                && (left.equalsIgnoreCase(right) || left.split("-", 2)[0].equalsIgnoreCase(right.split("-", 2)[0]));
    }

    static String value(JsonObject format, String name) {
        JsonElement element = format.get(name);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : "";
    }

    static double number(JsonObject format, String name) {
        String raw = value(format, name);
        try {
            double number = Double.parseDouble(raw);
            return Double.isFinite(number) ? number : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    static URI mediaUri(String url) {
        try {
            var address = URI.create(url);
            return allowed(address) ? address : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static String data(URI uri, byte[] payload) {
        var reply = success();
        reply.addProperty("url", uri.toString());
        reply.addProperty("data", Base64.getEncoder().encodeToString(payload));
        var headers = new JsonObject();
        headers.addProperty("content-type", "application/dash+xml");
        reply.add("headers", headers);
        return reply.toString();
    }

    private String read(Ticket ticket, URI url, String range) {
        try {
            for (int attempt = 0; attempt < 3 && active == ticket; attempt++) {
                var request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(10)).GET();
                if (!"-".equals(range)) request.header("Range", range);
                var buffer = new ByteArrayOutputStream();
                var exchange = HTTP.sendAsync(request.build(), head -> {
                    if (head.statusCode() != 200 && head.statusCode() != 206) return HttpResponse.BodySubscribers.discarding();
                    if (head.headers().firstValueAsLong("Content-Length").orElse(0) > MAX_RESPONSE) {
                        throw new IllegalArgumentException("Media response exceeds the size limit");
                    }
                    return HttpResponse.BodySubscribers.ofByteArrayConsumer(chunk -> chunk.ifPresent(bytes -> {
                        if (buffer.size() + bytes.length > MAX_RESPONSE) {
                            throw new IllegalArgumentException("Media response exceeds the size limit");
                        }
                        buffer.writeBytes(bytes);
                    }));
                });
                HttpResponse<Void> response;
                try {
                    response = exchange.get(12, TimeUnit.SECONDS);
                } finally {
                    if (!exchange.isDone()) exchange.cancel(true);
                }
                int status = response.statusCode();
                if (status >= 300 && status < 400) {
                    var target = response.headers().firstValue("location");
                    if (target.isEmpty()) return INVALID;
                    url = url.resolve(target.get());
                    if (!allowed(url)) return error("media_redirect");
                    continue;
                }
                if (status != 200 && status != 206) return error("media_http_" + status);
                if (active != ticket) return INVALID;
                var headers = new JsonObject();
                for (String name : RESPONSE_HEADERS) {
                    response.headers().firstValue(name).ifPresent(value -> headers.addProperty(name, value));
                }
                var reply = success();
                reply.addProperty("url", url.toString());
                reply.addProperty("data", Base64.getEncoder().encodeToString(buffer.toByteArray()));
                reply.add("headers", headers);
                return reply.toString();
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | IllegalArgumentException ignored) {
            // The player can retry a request without exposing a signed media URL.
        }
        return error("media_network");
    }

    private static boolean allowed(URI uri) {
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null || uri.getPort() != -1
                || uri.getRawFragment() != null || uri.getHost() == null) return false;
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getRawPath();
        if ("manifest.googlevideo.com".equals(host)) return path.startsWith("/api/manifest/");
        return host.endsWith(".googlevideo.com") && (path.equals("/videoplayback") || path.startsWith("/videoplayback/"));
    }

    private static CompletableFuture<String> background(Supplier<String> work) {
        return CompletableFuture.supplyAsync(work, Thread::startVirtualThread);
    }

    private static JsonObject success() {
        var reply = new JsonObject();
        reply.addProperty("ok", true);
        return reply;
    }

    private static String error(String code) {
        var reply = new JsonObject();
        reply.addProperty("ok", false);
        reply.addProperty("error", code);
        return reply.toString();
    }

    private static final class ResolverMissing extends IOException {}

    private static final class Ticket {
        final UUID id;
        final String videoId;
        volatile JsonObject info;
        volatile String dash;

        Ticket(UUID id, String videoId) {
            this.id = id;
            this.videoId = videoId;
        }

        URI dashUrl() {
            return URI.create("https://manifest.googlevideo.com/api/manifest/pocket-slate/" + id + ".mpd");
        }
    }
}
