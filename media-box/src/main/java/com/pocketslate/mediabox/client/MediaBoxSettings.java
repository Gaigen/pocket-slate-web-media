package com.pocketslate.mediabox.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Local listening preferences for this Minecraft instance. */
final class MediaBoxSettings {
    private static final Logger LOGGER = LoggerFactory.getLogger("pocket-slate-media-box");
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final double DEFAULT_VOLUME = 0.7;
    private static final int DEFAULT_RANGE = 24;

    private final Path path;
    private double volume = DEFAULT_VOLUME;
    private int soundRange = DEFAULT_RANGE;
    private boolean dirty;

    MediaBoxSettings(Path gameDirectory) {
        path = gameDirectory.resolve("config/pocket-slate-media-box.json");
        try (var reader = Files.newBufferedReader(path)) {
            var stored = JSON.fromJson(reader, Values.class);
            if (stored == null) return;
            if (stored.volume() != null) setVolume(stored.volume());
            if (stored.soundRange() != null) setSoundRange(stored.soundRange());
            dirty = false;
        } catch (NoSuchFileException missing) {
            // Use the defaults until the player changes either slider.
        } catch (IOException | JsonParseException invalid) {
            LOGGER.warn("Could not read Media Box audio settings", invalid);
        }
    }

    double volume() { return volume; }

    int soundRange() { return soundRange; }

    void setVolume(double value) {
        if (!Double.isFinite(value)) return;
        double bounded = Math.clamp(value, 0, 1);
        dirty |= volume != bounded;
        volume = bounded;
    }

    void setSoundRange(int blocks) {
        int bounded = Math.clamp(blocks, MediaBoxClient.MIN_RANGE, MediaBoxClient.MAX_RANGE);
        dirty |= soundRange != bounded;
        soundRange = bounded;
    }

    void save() {
        if (!dirty) return;
        try {
            Files.createDirectories(path.getParent());
            Path temporary = Files.createTempFile(path.getParent(), "pocket-slate-media-box-", ".tmp");
            try {
                Files.writeString(temporary, JSON.toJson(new Values(volume, soundRange)) + "\n");
                try {
                    Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
                }
                dirty = false;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException error) {
            LOGGER.warn("Could not save Media Box audio settings", error);
        }
    }

    private record Values(Double volume, Integer soundRange) {}
}
