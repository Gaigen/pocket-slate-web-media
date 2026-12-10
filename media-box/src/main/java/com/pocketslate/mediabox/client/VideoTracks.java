package com.pocketslate.mediabox.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

record VideoTracks(List<Integer> qualities, int selectedQuality, int actualQuality, List<String> languages,
                   String selectedLanguage, String originalLanguage) {
    static final VideoTracks EMPTY = new VideoTracks(List.of(), 0, 0, List.of(), "", "");

    static VideoTracks parse(String message) {
        if (message.length() > 4096) return null;
        try {
            var object = JsonParser.parseString(message).getAsJsonObject();
            var qualities = qualities(array(object, "qualities"));
            var languages = languages(array(object, "languages"));
            int selected = resolution(object, "selectedQuality");
            return new VideoTracks(qualities, qualities.contains(selected) ? selected : 0,
                    resolution(object, "actualQuality"), languages,
                    language(object, "selectedLanguage"), language(object, "originalLanguage"));
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    private static List<Integer> qualities(JsonArray array) {
        var result = new ArrayList<Integer>();
        for (var entry : array) {
            if (result.size() >= 16) break;
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isNumber()) continue;
            int value = entry.getAsInt();
            if (value >= 16 && value <= 4320 && !result.contains(value)) result.add(value);
        }
        result.sort(Comparator.reverseOrder());
        return List.copyOf(result);
    }

    private static List<String> languages(JsonArray array) {
        var result = new ArrayList<String>();
        for (var entry : array) {
            if (result.size() >= 32) break;
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) continue;
            var value = entry.getAsString();
            if (validLanguage(value) && !result.contains(value)) result.add(value);
        }
        return List.copyOf(result);
    }

    private static JsonArray array(JsonObject data, String name) {
        var value = data.get(name);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }

    private static int resolution(JsonObject data, String name) {
        var value = data.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return 0;
        int result = value.getAsInt();
        return result >= 16 && result <= 4320 ? result : 0;
    }

    private static String language(JsonObject data, String name) {
        var value = data.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return "";
        return validLanguage(value.getAsString()) ? value.getAsString() : "";
    }

    private static boolean validLanguage(String value) {
        return value.length() <= 35 && value.matches("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*") && !value.equals("und");
    }
}
