package com.pocketslate.browser;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads video cards from YouTube's public search results page. */
final class YouTubeSearch {
    static final int MAX_QUERY = 140;
    private static final int MAX_PAGE_BYTES = 5 * 1024 * 1024;
    private static final int MAX_RESULTS = 20;
    private static final Pattern INITIAL_DATA = Pattern.compile(
            "<script[^>]*>\\s*(?:var\\s+ytInitialData|window\\[\"ytInitialData\"\\])\\s*=\\s*(?=\\{)");
    private static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern CHANNEL_ID = Pattern.compile("UC[A-Za-z0-9_-]{22}");
    private static final Pattern SUPPLEMENTARY = Pattern.compile("[\\x{10000}-\\x{10FFFF}]");

    private YouTubeSearch() {}

    static URI resultsPage(String query, boolean russian) {
        return URI.create("https://www.youtube.com/results?search_query="
                + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&hl=" + (russian ? "ru" : "en"));
    }

    static CompletableFuture<String> search(HttpClient client, String query, boolean russian) {
        return fetch(client, resultsPage(query, russian), russian, YouTubeSearch::parse);
    }

    static boolean validChannel(String id) { return CHANNEL_ID.matcher(id).matches(); }

    static URI channelPage(String id, boolean russian, boolean shorts) {
        return URI.create("https://www.youtube.com/channel/" + id + (shorts ? "/shorts" : "/videos")
                + "?hl=" + (russian ? "ru" : "en"));
    }

    static CompletableFuture<String> channel(HttpClient client, String id, boolean russian, boolean shorts) {
        return fetch(client, channelPage(id, russian, shorts), russian, html -> parseChannel(html, id, shorts));
    }

    private static CompletableFuture<String> fetch(HttpClient client, URI address, boolean russian,
                                                   Function<String, JsonObject> parsePage) {
        var request = HttpRequest.newBuilder(address)
                .header("Accept", "text/html")
                .header("Accept-Language", russian ? "ru,en;q=0.8" : "en-US,en;q=0.8")
                .timeout(Duration.ofSeconds(9))
                .GET().build();
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream())
                .thenApplyAsync(response -> {
                    try (var body = response.body()) {
                        if (response.statusCode() != 200) return unavailable();
                        byte[] bytes = body.readNBytes(MAX_PAGE_BYTES + 1);
                        if (bytes.length > MAX_PAGE_BYTES) return unavailable();
                        var answer = parsePage.apply(new String(bytes, StandardCharsets.UTF_8));
                        answer.addProperty("ok", true);
                        return jsonForBridge(answer);
                    } catch (IOException | RuntimeException error) {
                        return unavailable();
                    }
                })
                .completeOnTimeout(unavailable(), 12, TimeUnit.SECONDS)
                .exceptionally(error -> unavailable());
    }

    static JsonObject parse(String html) {
        var sections = member(initialData(html), "contents", "twoColumnSearchResultsRenderer",
                "primaryContents", "sectionListRenderer", "contents");
        if (sections == null || !sections.isJsonArray()) {
            throw new IllegalArgumentException("YouTube search layout has changed");
        }

        var videos = new JsonArray();
        var channels = new JsonArray();
        var seenVideos = new HashSet<String>();
        var seenChannels = new HashSet<String>();
        for (var section : sections.getAsJsonArray()) {
            for (var card : array(member(section, "itemSectionRenderer", "contents"))) {
                var video = video(member(card, "videoRenderer"), "", "");
                if (video != null && videos.size() < MAX_RESULTS && seenVideos.add(string(member(video, "id")))) {
                    videos.add(video);
                }
                var renderer = member(card, "channelRenderer");
                var id = string(member(renderer, "channelId"));
                var name = text(member(renderer, "title"));
                if (validChannel(id) && !name.isBlank() && channels.size() < 4 && seenChannels.add(id)) {
                    var channel = new JsonObject();
                    channel.addProperty("id", id);
                    channel.addProperty("name", name);
                    channel.addProperty("avatar", avatar(member(renderer, "thumbnail")));
                    channel.addProperty("handle", text(member(renderer, "subscriberCountText")));
                    channels.add(channel);
                }
            }
        }
        var answer = new JsonObject();
        answer.add("videos", videos);
        answer.add("shorts", shorts(sections, "", ""));
        answer.add("channels", channels);
        return answer;
    }

    static JsonObject parseChannel(String html, String id) {
        return parseChannel(html, id, false);
    }

    static JsonObject parseChannel(String html, String id, boolean shorts) {
        var data = initialData(html);
        var metadata = member(data, "metadata", "channelMetadataRenderer");
        var name = trim(string(member(metadata, "title")));
        var channelId = string(member(metadata, "externalId"));
        if (name.isBlank() || !id.equals(channelId)) throw new IllegalArgumentException("Unexpected channel");
        var tabs = array(member(data, "contents", "twoColumnBrowseResultsRenderer", "tabs"));
        var videos = new JsonArray();
        for (var tab : tabs) {
            var renderer = member(tab, "tabRenderer");
            var selected = member(renderer, "selected");
            if (selected == null || !selected.isJsonPrimitive() || !selected.getAsBoolean()) continue;
            var grid = member(renderer, "content", "richGridRenderer", "contents");
            if (shorts) {
                videos = shorts(grid, name, id);
                break;
            }
            for (var item : array(grid)) {
                var content = member(item, "richItemRenderer", "content");
                var card = member(content, "lockupViewModel");
                var video = lockup(card, name, id);
                if (video == null) video = video(member(content, "videoRenderer"), name, id);
                if (video != null) videos.add(video);
                if (videos.size() == MAX_RESULTS) break;
            }
            break;
        }
        var answer = new JsonObject();
        answer.addProperty("name", name);
        answer.addProperty("avatar", avatar(member(metadata, "avatar")));
        answer.add("videos", videos);
        return answer;
    }

    private static JsonArray shorts(JsonElement root, String author, String channel) {
        var results = new JsonArray();
        collectShorts(root, results, new HashSet<>(), author, channel, 0);
        return results;
    }

    private static void collectShorts(JsonElement node, JsonArray results, HashSet<String> seen,
                                      String author, String channel, int depth) {
        if (node == null || depth == 24 || results.size() == MAX_RESULTS) return;
        if (node.isJsonArray()) {
            for (var child : node.getAsJsonArray()) collectShorts(child, results, seen, author, channel, depth + 1);
            return;
        }
        if (!node.isJsonObject()) return;
        var lockup = member(node, "shortsLockupViewModel");
        var reel = member(node, "reelItemRenderer");
        if (lockup != null || reel != null) {
            var id = lockup != null
                    ? string(member(lockup, "onTap", "innertubeCommand", "reelWatchEndpoint", "videoId"))
                    : string(member(reel, "videoId"));
            var title = lockup != null
                    ? trim(string(member(lockup, "overlayMetadata", "primaryText", "content")))
                    : text(member(reel, "headline"));
            var shortVideo = video(id, title, author, channel, "");
            if (shortVideo != null && seen.add(id)) {
                shortVideo.addProperty("shorts", true);
                results.add(shortVideo);
            }
            return;
        }
        for (var entry : node.getAsJsonObject().entrySet()) {
            collectShorts(entry.getValue(), results, seen, author, channel, depth + 1);
        }
    }

    private static JsonObject lockup(JsonElement card, String author, String channel) {
        if (!"LOCKUP_CONTENT_TYPE_VIDEO".equals(string(member(card, "contentType")))) return null;
        var id = string(member(card, "contentId"));
        var title = trim(string(member(card, "metadata", "lockupMetadataViewModel", "title", "content")));
        for (var overlay : array(member(card, "contentImage", "thumbnailViewModel", "overlays"))) {
            for (var badge : array(member(overlay, "thumbnailBottomOverlayViewModel", "badges"))) {
                var duration = string(member(badge, "thumbnailBadgeViewModel", "text"));
                if (duration.matches("[0-9]+(?::[0-9]{2}){1,2}")) return video(id, title, author, channel, duration);
            }
        }
        return video(id, title, author, channel, "");
    }

    private static JsonObject video(JsonElement renderer, String fallbackAuthor, String fallbackChannel) {
        var owner = member(renderer, "ownerText");
        var author = text(owner);
        var channel = fallbackChannel;
        for (var run : array(member(owner, "runs"))) {
            var id = string(member(run, "navigationEndpoint", "browseEndpoint", "browseId"));
            if (validChannel(id)) {
                channel = id;
                break;
            }
        }
        return video(string(member(renderer, "videoId")), text(member(renderer, "title")),
                author.isEmpty() ? fallbackAuthor : author, channel, text(member(renderer, "lengthText")));
    }

    private static JsonObject video(String id, String title, String author, String channel, String duration) {
        if (!VIDEO_ID.matcher(id).matches() || title.isBlank()) return null;
        var video = new JsonObject();
        video.addProperty("id", id);
        video.addProperty("title", title);
        video.addProperty("author", author);
        video.addProperty("channel", channel);
        video.addProperty("duration", duration);
        return video;
    }

    private static String avatar(JsonElement container) {
        for (var thumbnail : array(member(container, "thumbnails"))) {
            var url = string(member(thumbnail, "url"));
            if (url.startsWith("//")) url = "https:" + url;
            if (url.length() <= 512 && (url.startsWith("https://yt3.ggpht.com/")
                    || url.startsWith("https://yt3.googleusercontent.com/"))) return url;
        }
        return "";
    }

    private static JsonElement initialData(String html) {
        var marker = INITIAL_DATA.matcher(html);
        if (!marker.find()) throw new IllegalArgumentException("Page data was not returned");
        return JsonParser.parseReader(new JsonReader(new StringReader(html.substring(marker.end()))));
    }

    private static Iterable<JsonElement> array(JsonElement value) {
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : List.of();
    }

    private static JsonElement member(JsonElement value, String... path) {
        for (var key : path) {
            if (value == null || !value.isJsonObject()) return null;
            value = value.getAsJsonObject().get(key);
        }
        return value;
    }

    // Keep supplementary Unicode characters intact across the native browser bridge.
    static String jsonForBridge(JsonObject answer) {
        return SUPPLEMENTARY.matcher(answer.toString()).replaceAll(match -> Matcher.quoteReplacement(
                String.format("\\u%04x\\u%04x", (int) match.group().charAt(0), (int) match.group().charAt(1))));
    }

    private static String text(JsonElement value) {
        var simple = string(member(value, "simpleText"));
        if (!simple.isEmpty()) return trim(simple);
        var runs = member(value, "runs");
        if (runs == null || !runs.isJsonArray()) return "";
        var text = new StringBuilder();
        for (var run : runs.getAsJsonArray()) {
            text.append(string(member(run, "text")));
            if (text.length() >= 200) break;
        }
        return trim(text.toString());
    }

    private static String trim(String value) {
        return value.substring(0, Math.min(200, value.length())).strip();
    }

    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : "";
    }

    private static String unavailable() {
        return "{\"ok\":true,\"unavailable\":true}";
    }
}
