package com.pocketslate.browser;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.retroconsoleweb.BrowserSurface;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

final class BrowserProfile {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final TypeToken<List<Page>> LEGACY_BOOKMARKS = new TypeToken<>() {};
    private static final int HISTORY_LIMIT = 100;

    private final Path path;
    private Snapshot data = new Snapshot(List.of(), List.of(), StartLayout.MINIMAL);
    private boolean readable = true;

    BrowserProfile(Path config) {
        path = config.resolve("pocket-slate-browser.json");
        try {
            try (var reader = Files.newBufferedReader(path)) {
                var saved = JSON.fromJson(reader, Snapshot.class);
                if (saved != null) {
                    var history = cleanPages(saved.history());
                    data = new Snapshot(cleanPages(saved.bookmarks()), history.stream().limit(HISTORY_LIMIT).toList(),
                            saved.startLayout() == null ? StartLayout.MINIMAL : saved.startLayout());
                }
            } catch (NoSuchFileException missingProfile) {
                var legacyFile = config.resolve("pocket-slate-browser-bookmarks.json");
                try (var reader = Files.newBufferedReader(legacyFile)) {
                    data = new Snapshot(cleanPages(JSON.fromJson(reader, LEGACY_BOOKMARKS)),
                            List.of(), StartLayout.MINIMAL);
                } catch (NoSuchFileException missingBookmarks) {
                    // This is the first time the browser has been opened.
                }
            }
        } catch (IOException | JsonParseException error) {
            readable = false;
            LoggerFactory.getLogger(BrowserModule.MOD_ID).warn("Could not read the browser profile", error);
        }
    }

    List<Page> bookmarks() { return data.bookmarks(); }
    List<Page> history() { return data.history(); }
    StartLayout startLayout() { return data.startLayout(); }

    boolean bookmarked(String url) {
        return bookmarks().stream().anyMatch(page -> page.url().equals(url));
    }

    boolean toggleBookmark(String url, String title) {
        var changed = new ArrayList<>(bookmarks());
        if (!changed.removeIf(page -> page.url().equals(url))) {
            if (!BrowserSurface.isWebAddress(url)) return false;
            changed.addFirst(new Page(url, cleanTitle(title)));
        }
        return save(new Snapshot(List.copyOf(changed), history(), startLayout()));
    }

    boolean setStartLayout(StartLayout value) {
        return value == startLayout() || save(new Snapshot(bookmarks(), history(), value));
    }

    void visit(String url, String title) {
        var changed = new ArrayList<>(history());
        int existing = -1;
        for (int i = 0; i < changed.size(); i++) {
            if (changed.get(i).url().equals(url)) {
                existing = i;
                break;
            }
        }
        String label = cleanTitle(title);
        if (existing >= 0) {
            var previous = changed.remove(existing);
            if (label.isEmpty()) label = previous.title();
        }
        changed.addFirst(new Page(url, label));
        if (changed.size() > HISTORY_LIMIT) changed.removeLast();
        if (changed.equals(history())) return;
        var updated = new Snapshot(bookmarks(), List.copyOf(changed), startLayout());
        if (!save(updated)) data = updated;
    }

    private boolean save(Snapshot changed) {
        if (!readable) return false;
        try {
            Files.createDirectories(path.getParent());
            Path temporary = Files.createTempFile(path.getParent(), "pocket-slate-browser-", ".tmp");
            try {
                Files.writeString(temporary, JSON.toJson(changed) + "\n");
                try {
                    Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
            data = changed;
            return true;
        } catch (IOException error) {
            LoggerFactory.getLogger(BrowserModule.MOD_ID).warn("Could not save the browser profile", error);
            return false;
        }
    }

    private static List<Page> cleanPages(List<Page> pages) {
        if (pages == null) return List.of();
        var unique = new LinkedHashMap<String, Page>();
        for (var entry : pages) {
            if (entry == null || entry.url() == null || !BrowserSurface.isWebAddress(entry.url())) continue;
            unique.putIfAbsent(entry.url(), new Page(entry.url(), cleanTitle(entry.title())));
        }
        return List.copyOf(unique.values());
    }

    private static String cleanTitle(String title) {
        if (title == null) return "";
        String clean = title.replaceAll("[\\p{Cntrl}]+", " ").strip();
        return clean.codePointCount(0, clean.length()) <= 120 ? clean : clean.substring(0, clean.offsetByCodePoints(0, 120));
    }

    enum StartLayout { MINIMAL, LIBRARY }

    record Page(String url, String title) {
        String label() { return title.isEmpty() ? BrowserAddress.host(url) : title; }
    }

    private record Snapshot(List<Page> bookmarks, List<Page> history, StartLayout startLayout) {}
}
