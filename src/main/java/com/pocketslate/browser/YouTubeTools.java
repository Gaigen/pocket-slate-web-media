package com.pocketslate.browser;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class YouTubeTools {
    private static final String NODE_VERSION = "24.24.0";
    private static final String RESOLVER_VERSION = "2026.12.06";
    private static final Binary NODE = new Binary("node-" + NODE_VERSION + ".exe",
            URI.create("https://nodejs.org/dist/v" + NODE_VERSION + "/win-x64/node.exe"),
            91_081_032, "48d1892809ac34d21aed7b21b3fbf6d6a4273b34a6637215e02f2d8fcefcb38e");
    private static final Binary RESOLVER = new Binary("yt-dlp-" + RESOLVER_VERSION + ".exe",
            URI.create("https://github.com/yt-dlp/yt-dlp/releases/download/" + RESOLVER_VERSION + "/yt-dlp.exe"),
            23_634_477, "ac8abef21e2c2a6a341cff7969b05497aad40390b22beb5ab1bd1cdcf8792df5");
    private static final long TOTAL = NODE.size + RESOLVER.size;
    private static final HttpClient DOWNLOADS = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private final Path directory;
    private final boolean windowsX64;
    private CompletableFuture<String> preparation;
    private volatile long received;

    YouTubeTools(Path directory) {
        this.directory = directory.toAbsolutePath().normalize().resolve("windows-x64");
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String architecture = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        windowsX64 = os.startsWith("windows") && ("amd64".equals(architecture) || "x86_64".equals(architecture));
    }

    JsonObject status() {
        var reply = new JsonObject();
        reply.addProperty("ok", true);
        reply.addProperty("available", windowsX64);
        reply.addProperty("ready", managedReady());
        reply.addProperty("received", received);
        reply.addProperty("total", TOTAL);
        return reply;
    }

    synchronized CompletableFuture<String> prepare() {
        if (!windowsX64) return CompletableFuture.completedFuture(error("platform"));
        if (preparation != null && !preparation.isDone()) return preparation;
        received = 0;
        preparation = CompletableFuture.supplyAsync(this::downloadTools, Thread::startVirtualThread);
        return preparation;
    }

    Executables executables() {
        boolean managed = managedReady();
        String resolver = System.getProperty("pocket.slate.youtube.ytdlp",
                managed ? directory.resolve(RESOLVER.name).toString() : "yt-dlp");
        String node = System.getProperty("pocket.slate.youtube.node");
        if (node == null && managed) node = directory.resolve(NODE.name).toString();
        return new Executables(resolver, node == null ? "node" : "node:" + node);
    }

    private boolean managedReady() {
        return windowsX64 && hasSize(directory.resolve(NODE.name), NODE.size)
                && hasSize(directory.resolve(RESOLVER.name), RESOLVER.size);
    }

    private String downloadTools() {
        try {
            Files.createDirectories(directory);
            install(NODE, 0);
            install(RESOLVER, NODE.size);
            return status().toString();
        } catch (ChecksumMismatch problem) {
            return error("checksum");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return error("download");
        } catch (ExecutionException | TimeoutException problem) {
            return error("download");
        } catch (IOException problem) {
            return error("storage");
        }
    }

    private void install(Binary binary, long alreadyReceived)
            throws IOException, ExecutionException, TimeoutException, InterruptedException {
        var target = directory.resolve(binary.name);
        if (hasSize(target, binary.size) && matches(target, binary)) {
            received = alreadyReceived + binary.size;
            return;
        }

        var staging = Files.createTempFile(directory, binary.name + ".", ".part");
        try {
            var checksum = sha256();
            try (var output = Files.newOutputStream(staging)) {
                var request = HttpRequest.newBuilder(binary.url).timeout(Duration.ofSeconds(180)).GET().build();
                var exchange = DOWNLOADS.sendAsync(request, head -> {
                    if (head.statusCode() != 200) return HttpResponse.BodySubscribers.discarding();
                    return HttpResponse.BodySubscribers.ofByteArrayConsumer(chunk -> chunk.ifPresent(bytes -> {
                        if (received - alreadyReceived + bytes.length > binary.size) {
                            throw new IllegalArgumentException("Tool download exceeds its expected size");
                        }
                        try {
                            output.write(bytes);
                            checksum.update(bytes);
                            received += bytes.length;
                        } catch (IOException problem) {
                            throw new UncheckedIOException(problem);
                        }
                    }));
                });
                HttpResponse<Void> response;
                try {
                    response = exchange.get(180, TimeUnit.SECONDS);
                } finally {
                    if (!exchange.isDone()) exchange.cancel(true);
                }
                if (response.statusCode() != 200) throw new ExecutionException("Tool download failed", null);
            }

            if (Files.size(staging) != binary.size || !binary.sha256.equals(HexFormat.of().formatHex(checksum.digest()))) {
                throw new ChecksumMismatch();
            }
            try {
                Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    private static boolean hasSize(Path path, long length) {
        try {
            return Files.isRegularFile(path) && Files.size(path) == length;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static boolean matches(Path path, Binary binary) throws IOException {
        var digest = sha256();
        try (var source = new DigestInputStream(Files.newInputStream(path), digest)) {
            source.transferTo(OutputStream.nullOutputStream());
        }
        return binary.sha256.equals(HexFormat.of().formatHex(digest.digest()));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String error(String code) {
        var reply = new JsonObject();
        reply.addProperty("ok", false);
        reply.addProperty("error", code);
        return reply.toString();
    }

    record Executables(String resolver, String node) {}
    private record Binary(String name, URI url, long size, String sha256) {}
    private static final class ChecksumMismatch extends IOException {}
}
