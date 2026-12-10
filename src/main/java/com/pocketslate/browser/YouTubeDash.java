package com.pocketslate.browser;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.net.URI;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.pocketslate.browser.YouTubeStream.mediaUri;
import static com.pocketslate.browser.YouTubeStream.number;
import static com.pocketslate.browser.YouTubeStream.sameLanguage;
import static com.pocketslate.browser.YouTubeStream.value;

/** Creates an on-demand DASH manifest using the MP4 indexes of YouTube's public adaptive formats. */
final class YouTubeDash {
    private static final int MOOV = 0x6d6f6f76;
    private static final int SIDX = 0x73696478;

    private YouTubeDash() {}

    static String create(JsonArray formats, String duration, String original, Function<URI, byte[]> readIndex) {
        if (!duration.matches("[0-9]{1,7}(?:\\.[0-9]{1,6})?") || Double.parseDouble(duration) <= 0) return null;
        var video = new LinkedHashMap<Integer, Format>();
        var audio = new LinkedHashMap<String, Format>();
        for (var value : formats) {
            var format = value.getAsJsonObject();
            if (!"https".equals(value(format, "protocol")) || "true".equals(value(format, "has_drm"))) continue;
            URI uri = mediaUri(value(format, "url"));
            if (uri == null) continue;
            int width = (int) number(format, "width");
            int height = (int) number(format, "height");
            var language = value(format, "language");
            if (!language.matches("[A-Za-z0-9-]{1,35}")) language = "und";
            int bandwidth = (int) Math.max(1000, number(format, "tbr") * 1000);
            String videoCodec = value(format, "vcodec");
            String audioCodec = value(format, "acodec");
            if (width > 0 && height > 0 && videoCodec.matches("avc1\\.[A-Fa-f0-9]{6}") && audioCodec.equals("none")) {
                addBest(video, Math.min(width, height), new Format(uri, videoCodec, bandwidth, width, height, "", 0));
            } else if (videoCodec.equals("none") && audioCodec.matches("mp4a\\.[0-9.]+")) {
                addBest(audio, language.toLowerCase(Locale.ROOT), new Format(uri, audioCodec,
                        bandwidth, 0, 0, language, number(format, "language_preference")));
            }
        }
        if (video.isEmpty() || audio.isEmpty()) return null;

        var tracks = new ArrayList<>(video.values());
        tracks.addAll(audio.values().stream().sorted(Comparator.<Format>comparingInt(
                        track -> sameLanguage(track.language, original) ? 1 : 0).reversed())
                .limit(32).toList());
        List<CompletableFuture<IndexedFormat>> indexes = tracks.stream().map(format ->
                CompletableFuture.supplyAsync(() -> {
                    var index = readIndex.apply(format.uri);
                    var ranges = ranges(index);
                    return ranges == null ? null : new IndexedFormat(format, ranges);
                }, Thread::startVirtualThread).completeOnTimeout(null, 14, TimeUnit.SECONDS)
                        .exceptionally(error -> null)).toList();
        CompletableFuture.allOf(indexes.toArray(CompletableFuture[]::new)).join();

        var videoXml = new StringBuilder();
        var audioXml = new StringBuilder();
        int id = 0;
        boolean mainAudio = false;
        for (var future : indexes) {
            var indexed = future.join();
            if (indexed == null) continue;
            var format = indexed.format;
            String representation = representation(indexed, ++id);
            if (format.width > 0) {
                videoXml.append(representation);
            } else {
                boolean preferred = sameLanguage(format.language, original) || format.preference >= 10;
                mainAudio |= preferred;
                audioXml.append("<AdaptationSet mimeType=\"audio/mp4\" lang=\"").append(format.language)
                        .append("\"><Role schemeIdUri=\"urn:mpeg:dash:role:2011\" value=\"")
                        .append(preferred ? "main" : "alternate").append("\"/>")
                        .append(representation).append("</AdaptationSet>");
            }
        }
        if (videoXml.isEmpty() || audioXml.isEmpty() || (!original.isBlank() && !mainAudio)) return null;
        return """
                <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static"
                     profiles="urn:mpeg:dash:profile:isoff-on-demand:2011" minBufferTime="PT2S" mediaPresentationDuration="PT%sS">
                  <Period><AdaptationSet mimeType="video/mp4" segmentAlignment="true">%s</AdaptationSet>%s</Period>
                </MPD>
                """.formatted(duration, videoXml, audioXml);
    }

    private static <K> void addBest(Map<K, Format> list, K key, Format candidate) {
        list.merge(key, candidate, (current, next) ->
                next.preference > current.preference || next.preference == current.preference && next.bandwidth > current.bandwidth
                        ? next : current);
    }

    private static Ranges ranges(byte[] data) {
        if (data == null) return null;
        var buffer = ByteBuffer.wrap(data);
        int initializationEnd = -1;
        while (buffer.remaining() >= 8) {
            int start = buffer.position();
            long size = Integer.toUnsignedLong(buffer.getInt());
            int type = buffer.getInt();
            if (size == 1 && buffer.remaining() >= 8) size = buffer.getLong();
            if (size < buffer.position() - start || size > data.length - start) return null;
            int end = start + (int) size;
            if (type == MOOV) initializationEnd = end - 1;
            if (type == SIDX && initializationEnd >= 0) return new Ranges(initializationEnd, start, end - 1);
            buffer.position(end);
        }
        return null;
    }

    private static String representation(IndexedFormat indexed, int id) {
        var format = indexed.format;
        var range = indexed.ranges;
        String size = format.width > 0 ? " width=\"%d\" height=\"%d\"".formatted(format.width, format.height) : "";
        String url = format.uri.toASCIIString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return """
                <Representation id="%d" bandwidth="%d" codecs="%s"%s><BaseURL>%s</BaseURL>
                <SegmentBase indexRange="%d-%d"><Initialization range="0-%d"/></SegmentBase></Representation>
                """.formatted(id, format.bandwidth, format.codec, size, url, range.indexStart, range.indexEnd, range.initializationEnd);
    }

    private record Format(URI uri, String codec, int bandwidth, int width, int height, String language, double preference) {}
    private record IndexedFormat(Format format, Ranges ranges) {}
    private record Ranges(int initializationEnd, int indexStart, int indexEnd) {}
}
