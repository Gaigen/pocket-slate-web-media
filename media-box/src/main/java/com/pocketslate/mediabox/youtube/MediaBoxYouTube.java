package com.pocketslate.mediabox.youtube;

import com.google.gson.JsonObject;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

public final class MediaBoxYouTube {
    private static final Set<String> HOSTS = Set.of("youtube.com", "www.youtube.com", "m.youtube.com",
            "music.youtube.com", "youtu.be", "www.youtu.be", "youtube-nocookie.com", "www.youtube-nocookie.com");
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern VIDEO_PATH = Pattern.compile("/(?:shorts|live|embed)/([A-Za-z0-9_-]{11})/?");
    private static final Pattern CLOCK = Pattern.compile("(?:(\\d{1,2})h)?(?:(\\d{1,3})m)?(?:(\\d{1,6})s?)?");

    private final YouTubeTools tools;

    public MediaBoxYouTube(Path gameDirectory) {
        tools = new YouTubeTools(gameDirectory.resolve("config/pocket-slate-youtube/tools"));
    }

    public JsonObject toolsStatus() { return tools.status(); }
    public CompletableFuture<String> prepare() { return tools.prepare(); }

    public boolean needsPreparation() {
        var status = tools.status();
        return System.getProperty("pocket.slate.youtube.ytdlp") == null
                && status.get("available").getAsBoolean() && !status.get("ready").getAsBoolean();
    }

    public static boolean isYouTube(URI address) {
        return address.getHost() != null && HOSTS.contains(address.getHost().toLowerCase(Locale.ROOT));
    }

    public static Clip clip(URI address) {
        if (!isYouTube(address)) return null;
        var path = address.getRawPath();
        String id;
        String host = address.getHost().toLowerCase(Locale.ROOT);
        if (host.equals("youtu.be") || host.equals("www.youtu.be")) {
            id = path.startsWith("/") ? path.substring(1) : "";
        } else if (path.equals("/watch")) {
            id = parameter(address, "v");
        } else {
            var match = VIDEO_PATH.matcher(path);
            id = match.matches() ? match.group(1) : "";
        }
        if (!ID.matcher(id).matches()) return null;

        var start = parameter(address, "t");
        if (start.isEmpty()) start = parameter(address, "start");
        var clock = CLOCK.matcher(start);
        int seconds = clock.matches() ? Math.min(
                number(clock.group(1)) * 3600 + number(clock.group(2)) * 60 + number(clock.group(3)), 86400) : 0;
        return new Clip(id, seconds);
    }

    private static String parameter(URI address, String key) {
        var query = address.getRawQuery();
        if (query == null) return "";
        for (String part : query.split("&")) {
            if (part.startsWith(key + "=")) {
                return URLDecoder.decode(part.substring(key.length() + 1), StandardCharsets.UTF_8);
            }
        }
        return "";
    }

    private static int number(String value) { return value == null ? 0 : Integer.parseInt(value); }

    public record Clip(String id, int start) {}

    public Playback playback(Clip clip) { return new Playback(clip); }

    public final class Playback implements AutoCloseable {
        private final Clip clip;
        private final YouTubeStream stream = new YouTubeStream();

        private Playback(Clip clip) { this.clip = clip; }

        public CompletableFuture<String> request(String request) {
            var source = switch (request) {
                case "hls" -> YouTubeStream.StreamType.HLS;
                case "dash" -> YouTubeStream.StreamType.DASH;
                case "mp4" -> YouTubeStream.StreamType.MP4;
                default -> null;
            };
            if (source != null) return stream.resolve(clip.id(), source, tools.executables());
            if (request.startsWith("media ")) return stream.media(request);
            return CompletableFuture.completedFuture("{\"ok\":false}");
        }

        @Override public void close() { stream.close(); }
    }
}
