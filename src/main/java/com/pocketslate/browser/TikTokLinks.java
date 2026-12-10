package com.pocketslate.browser;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

final class TikTokLinks {
    private static final String ORIGIN = "https://www.tiktok.com";
    private static final Set<String> HOSTS = Set.of("tiktok.com", "www.tiktok.com", "m.tiktok.com",
            "vm.tiktok.com", "vt.tiktok.com");
    private static final Pattern POST = Pattern.compile(
            "/@([A-Za-z0-9._]{1,30})/(video/|playlist/[A-Za-z0-9._%~-]{0,200}-)([0-9]{16,23})/?");
    private static final Pattern SHORT = Pattern.compile("/[A-Za-z0-9_-]{1,64}/?");
    private static final String UNAVAILABLE = "{\"ok\":false}";

    record Post(String id, String author, URI url, boolean playlist) {
        String toBridge() {
            var value = new JsonObject();
            value.addProperty("ok", true);
            value.addProperty("id", id);
            value.addProperty("author", author);
            value.addProperty("url", url.toString());
            return value.toString();
        }
    }

    private TikTokLinks() {}

    static Post post(String input) { return post(parse(input)); }

    static String discover() { return ORIGIN + "/explore"; }

    static String search(String input) {
        var query = input.strip();
        if (query.isEmpty() || query.length() > 160 || query.chars().anyMatch(Character::isISOControl)) return null;
        return ORIGIN + "/search/video?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8);
    }

    static CompletableFuture<String> resolve(HttpClient client, String input) {
        var address = parse(input);
        return resolve(client, address, 4).exceptionally(failure -> UNAVAILABLE);
    }

    private static CompletableFuture<String> resolve(HttpClient client, URI address, int redirects) {
        var post = post(address);
        if (post != null) return CompletableFuture.completedFuture(post.toBridge());
        if (address == null || redirects == 0 || !isShort(address)) {
            return CompletableFuture.completedFuture(UNAVAILABLE);
        }
        // Follow only known TikTok short paths. Treat every Location as new untrusted input.
        return client.sendAsync(request(address), HttpResponse.BodyHandlers.ofInputStream()).thenCompose(response -> {
            try (var body = response.body()) {
                int status = response.statusCode();
                if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
                    return CompletableFuture.completedFuture(UNAVAILABLE);
                }
                var location = response.headers().firstValue("location").orElseThrow();
                var target = parse(address.resolve(location).toString());
                return resolve(client, target, redirects - 1);
            } catch (IOException | RuntimeException ignored) {
                return CompletableFuture.completedFuture(UNAVAILABLE);
            }
        });
    }

    static CompletableFuture<String> metadata(HttpClient client, String input) {
        var post = post(input);
        if (post == null || post.playlist) return CompletableFuture.completedFuture(UNAVAILABLE);
        var endpoint = URI.create(ORIGIN + "/oembed?url=" + URLEncoder.encode(post.url.toString(), StandardCharsets.UTF_8));
        return client.sendAsync(request(endpoint), HttpResponse.BodyHandlers.ofInputStream()).handle((response, failure) -> {
            if (response == null) return UNAVAILABLE;
            try (var body = response.body()) {
                if (response.statusCode() != 200) return UNAVAILABLE;
                var source = JsonParser.parseString(new String(body.readNBytes(24_576), StandardCharsets.UTF_8)).getAsJsonObject();
                var result = new JsonObject();
                result.addProperty("ok", true);
                WebMediaApp.copyMetadata(source, result, "title", "title");
                WebMediaApp.copyMetadata(source, result, "author_name", "name");
                return YouTubeSearch.jsonForBridge(result);
            } catch (IOException | RuntimeException ignored) {
                return UNAVAILABLE;
            }
        });
    }

    private static HttpRequest request(URI address) {
        return HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(6)).GET().build();
    }

    private static Post post(URI address) {
        if (address == null) return null;
        var match = POST.matcher(address.getRawPath());
        if (!match.matches()) return null;
        var path = match.group(2);
        var id = match.group(3);
        return new Post(id, "@" + match.group(1), URI.create(ORIGIN + "/@" + match.group(1)
                + "/" + path + id), path.startsWith("playlist/"));
    }

    private static boolean isShort(URI address) {
        var path = address.getRawPath();
        return address.getHost().equalsIgnoreCase("vm.tiktok.com") || address.getHost().equalsIgnoreCase("vt.tiktok.com")
                ? SHORT.matcher(path).matches() : path.startsWith("/t/") && SHORT.matcher(path.substring(2)).matches();
    }

    private static URI parse(String input) {
        if (input.length() > 2048) return null;
        try {
            var address = URI.create(input.strip());
            if (!"https".equalsIgnoreCase(address.getScheme()) || address.getHost() == null
                    || !HOSTS.contains(address.getHost().toLowerCase(java.util.Locale.ROOT))
                    || address.getPort() != -1 || address.getRawUserInfo() != null) return null;
            return address;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
