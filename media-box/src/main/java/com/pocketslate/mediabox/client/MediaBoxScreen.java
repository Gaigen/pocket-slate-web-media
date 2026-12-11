package com.pocketslate.mediabox.client;

import com.pocketslate.mediabox.youtube.MediaBoxYouTube;
import com.retroconsoleweb.ChromiumRuntime;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.net.URI;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

final class MediaBoxScreen extends Screen {
    private static final int PANEL_HEIGHT = 211;
    private static final int INK = 0xFFEDEEE3;
    private static final int MUTED = 0xFFADB9AE;
    private static final int ACCENT = 0xFFE8B674;
    private static final int SURFACE = 0xFF263530;
    private static final int INSET = 0xFF121D19;
    private final BlockPos box;
    private EditBox address;
    private Button start;
    private Button playback;
    private Button mute;
    private Button stop;
    private Button quality;
    private Button audio;
    private ControlSlider timeline;
    private ControlSlider volume;
    private ControlSlider range;
    private Component error;
    private CompletableFuture<String> youtubePreparation;
    private URI pendingYouTube;
    private int panelX;
    private int panelY;
    private int panelWidth;

    MediaBoxScreen(BlockPos box) {
        super(label("title"));
        this.box = box;
    }

    @Override protected void init() {
        String text = address == null ? MediaBoxClient.address(box) : address.getValue();
        panelWidth = Math.min(286, width - 18);
        panelX = (width - panelWidth) / 2;
        panelY = (height - PANEL_HEIGHT) / 2;
        int innerX = panelX + 12;
        int innerWidth = panelWidth - 24;
        int actionWidth = 69;
        int fieldWidth = innerWidth - actionWidth - 6;
        button("close", innerX + innerWidth - 48, panelY + 7, 48, false, this::onClose);
        address = addRenderableWidget(new EditBox(font, innerX + 6, panelY + 47, fieldWidth - 12, 20, label("url")) {
            @Override public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 6, 0);
                super.renderWidget(graphics, mouseX, mouseY, delta);
                graphics.pose().popPose();
            }
        });
        address.setBordered(false);
        address.setTextColor(INK);
        address.setMaxLength(2048);
        address.setHint(label("url"));
        address.setValue(text);
        address.moveCursorToStart(false);
        address.setResponder(value -> { error = null; updateControls(); });
        start = button("start", innerX + fieldWidth + 6, panelY + 47, actionWidth, true, this::start);
        int side = (innerWidth - 8) / 4;
        int middle = innerWidth - 8 - 2 * side;
        playback = button("play", innerX, panelY + 103, side, false, () -> MediaBoxClient.togglePlayback(box));
        mute = button("sound_on", innerX + side + 4, panelY + 103, middle, false, () -> MediaBoxClient.toggleMute(box));
        stop = button("stop", innerX + side + middle + 8, panelY + 103, side, false, () -> MediaBoxClient.stop(box));
        timeline = addRenderableWidget(new ControlSlider(innerX, panelY + 128, innerWidth, 0, true,
                value -> Component.translatable("media_box.time", time(value * MediaBoxClient.duration(box)),
                        time(MediaBoxClient.duration(box))),
                value -> MediaBoxClient.seek(box, value * MediaBoxClient.duration(box))));
        int half = (innerWidth - 5) / 2;
        int right = innerX + half + 5;
        int rightWidth = innerWidth - half - 5;
        quality = button("quality", innerX, panelY + 153, half, false, this::selectQuality);
        audio = button("audio", right, panelY + 153, rightWidth, false, this::selectAudio);
        volume = addRenderableWidget(new ControlSlider(innerX, panelY + 178, half, MediaBoxClient.volume(), false,
                value -> Component.translatable("media_box.volume", Math.round(value * 100)), MediaBoxClient::setVolume));
        range = addRenderableWidget(new ControlSlider(right, panelY + 178, rightWidth,
                (MediaBoxClient.soundRange() - MediaBoxClient.MIN_RANGE) / (double) (MediaBoxClient.MAX_RANGE - MediaBoxClient.MIN_RANGE),
                false, value -> Component.translatable("media_box.range", range(value)),
                value -> MediaBoxClient.setSoundRange(range(value))));
        if (text.isEmpty()) setInitialFocus(address);
        updateControls();
    }

    @Override public void removed() {
        super.removed();
        MediaBoxClient.saveSettings();
    }

    private void start() {
        if (ChromiumRuntime.needsPreparation()) {
            ChromiumRuntime.prepare();
            updateControls();
            return;
        }
        var target = MediaBoxClient.videoAddress(address.getValue());
        if (target == null) {
            error = label("invalid_url");
            return;
        }
        var clip = MediaBoxYouTube.clip(target);
        if (clip == null && MediaBoxYouTube.isYouTube(target)) {
            error = label("invalid_youtube");
            return;
        }
        if (clip != null && MediaBoxClient.youtube(minecraft).needsPreparation()) {
            error = null;
            pendingYouTube = target;
            youtubePreparation = MediaBoxClient.youtube(minecraft).prepare();
            updateControls();
            return;
        }
        play(target, clip);
    }

    @Override public void tick() {
        if (youtubePreparation != null && youtubePreparation.isDone()) {
            youtubePreparation = null;
            var target = pendingYouTube;
            pendingYouTube = null;
            if (MediaBoxClient.youtube(minecraft).needsPreparation()) error = label("youtube_setup_failed");
            else play(target, MediaBoxYouTube.clip(target));
        }
        updateControls();
    }

    private void play(URI target, MediaBoxYouTube.Clip clip) {
        error = MediaBoxClient.play(minecraft, box, target, clip) ? null : label("no_tv");
        if (error == null) {
            address.moveCursorToStart(false);
            setFocused(null);
        }
    }

    private void updateControls() {
        if (start == null) return;
        var runtime = ChromiumRuntime.status();
        boolean downloading = runtime.state() == ChromiumRuntime.State.DOWNLOADING
                || runtime.state() == ChromiumRuntime.State.EXTRACTING;
        var target = MediaBoxClient.videoAddress(address.getValue());
        boolean prepareYouTube = target != null && MediaBoxYouTube.clip(target) != null
                && MediaBoxClient.youtube(minecraft).needsPreparation();
        boolean active = MediaBoxClient.active(box);
        String status = MediaBoxClient.status(box);
        boolean same = target != null && target.toASCIIString().equals(MediaBoxClient.address(box));
        boolean waiting = MediaBoxClient.waiting(status);
        boolean failed = MediaBoxClient.failed(status);
        String action = "start";
        if (runtime.needsPreparation()) action = "prepare";
        else if (prepareYouTube) action = "youtube_prepare";
        else if (active && !same) action = "change";
        else if (same && failed) action = "retry";
        else if (same && waiting) action = "opening";
        else if (same && !status.equals("ended")) action = "on_tv";
        start.setMessage(label(action));
        start.active = youtubePreparation == null && !downloading
                && (runtime.needsPreparation() || !address.getValue().isBlank()
                && (!same || failed || status.equals("ended")));
        address.setEditable(youtubePreparation == null);
        playback.active = mute.active = active && !waiting && !failed;
        stop.active = active;
        playback.setMessage(label(status.equals("playing") ? "pause" : "play"));
        mute.setMessage(label(MediaBoxClient.muted(box) ? "sound_on" : "sound_off"));
        double duration = MediaBoxClient.duration(box);
        timeline.active = active && !waiting && !failed && duration > 0;
        timeline.display(duration > 0 ? MediaBoxClient.position(box) / duration : 0);
        var tracks = MediaBoxClient.tracks(box);
        quality.active = active && !failed && tracks.qualities().size() > 1;
        audio.active = active && !failed && tracks.languages().size() > 1;
        quality.setMessage(tracks.actualQuality() == 0 ? label("quality")
                : tracks.selectedQuality() > 0 || !quality.active
                ? Component.translatable("media_box.quality_value", tracks.selectedQuality() > 0
                        ? tracks.selectedQuality() : tracks.actualQuality())
                : Component.translatable("media_box.quality_auto_value", tracks.actualQuality()));
        audio.setMessage(tracks.selectedLanguage().isEmpty() ? label("audio")
                : Component.translatable("media_box.audio_value", language(tracks.selectedLanguage())));
    }

    private void selectQuality() {
        var tracks = MediaBoxClient.tracks(box);
        var options = new ArrayList<MediaTrackScreen.Option>();
        options.add(new MediaTrackScreen.Option(label("quality_auto"), tracks.selectedQuality() == 0,
                () -> MediaBoxClient.selectQuality(box, 0)));
        for (int height : tracks.qualities()) options.add(new MediaTrackScreen.Option(
                Component.literal(height + "p"), height == tracks.selectedQuality(),
                () -> MediaBoxClient.selectQuality(box, height)));
        minecraft.setScreen(new MediaTrackScreen(this, label("quality"), options));
    }

    private void selectAudio() {
        var tracks = MediaBoxClient.tracks(box);
        var options = new ArrayList<MediaTrackScreen.Option>();
        for (String code : tracks.languages()) {
            Component title = Component.literal(language(code));
            if (Locale.forLanguageTag(code).getLanguage().equalsIgnoreCase(
                    Locale.forLanguageTag(tracks.originalLanguage()).getLanguage())) {
                title = Component.translatable("media_box.audio_original", title);
            }
            options.add(new MediaTrackScreen.Option(title, code.equals(tracks.selectedLanguage()),
                    () -> MediaBoxClient.selectAudio(box, code)));
        }
        minecraft.setScreen(new MediaTrackScreen(this, label("audio"), options));
    }

    private String language(String code) {
        var selected = Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-'));
        return Locale.forLanguageTag(code).getDisplayName(selected);
    }

    private static String time(double seconds) {
        long total = (long) seconds;
        if (total >= 3600) return String.format(Locale.ROOT, "%d:%02d:%02d", total / 3600, total / 60 % 60, total % 60);
        return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60);
    }

    private static int range(double value) {
        return MediaBoxClient.MIN_RANGE + (int) Math.round(value * (MediaBoxClient.MAX_RANGE - MediaBoxClient.MIN_RANGE));
    }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && address.isFocused() && start.active) {
            start();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x66000000);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + PANEL_HEIGHT, 0xFF1C2823);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 2, ACCENT);
        int left = panelX + 12;
        int right = panelX + panelWidth - 12;
        graphics.drawString(font, title, left, panelY + 13, INK, false);
        var nearby = minecraft.level == null ? null : Television.near(minecraft.level, box);
        int connectionColor = nearby != null ? 0xFFAACDB7 : ACCENT;
        graphics.fill(left, panelY + 33, left + 4, panelY + 37, connectionColor);
        graphics.drawString(font, font.plainSubstrByWidth(label(nearby != null ? "tv_connected" : "no_tv").getString(),
                panelWidth - 32), left + 8, panelY + 31, connectionColor, false);
        int linkWidth = address.getWidth() + 12;
        graphics.fill(left, panelY + 47, left + linkWidth, panelY + 67, INSET);
        if (address.isFocused()) graphics.renderOutline(left, panelY + 47, linkWidth, 20, 0xFF9AB4A2);

        graphics.fill(left, panelY + 74, right, panelY + 98, INSET);
        var message = status();
        String current = MediaBoxClient.status(box);
        boolean waiting = MediaBoxClient.waiting(current);
        var duration = waiting ? Component.translatable("media_box.seconds", MediaBoxClient.waitingSeconds(box)) : Component.empty();
        int durationWidth = font.width(duration);
        if (durationWidth > 0) graphics.drawString(font, duration, right - durationWidth - 7, panelY + 82, ACCENT, false);
        graphics.drawString(font, font.plainSubstrByWidth(message.getString(), right - left - 14 - durationWidth),
                left + 7, panelY + 82, error != null || MediaBoxClient.failed(current) ? ACCENT : MUTED, false);
    }

    private Component status() {
        if (error != null) return error;
        if (youtubePreparation != null) {
            var tools = MediaBoxClient.youtube(minecraft).toolsStatus();
            int percent = (int) (tools.get("received").getAsLong() * 100 / tools.get("total").getAsLong());
            return Component.translatable("media_box.youtube_download", percent);
        }
        var runtime = ChromiumRuntime.status();
        if (runtime.state() == ChromiumRuntime.State.DOWNLOADING && runtime.total() > 0) {
            return Component.translatable("media_box.download", runtime.received() * 100 / runtime.total());
        }
        if (runtime.state() == ChromiumRuntime.State.EXTRACTING) return label("extracting");
        if (runtime.state() == ChromiumRuntime.State.FAILED) return label("setup_failed");
        if (runtime.needsPreparation()) return label("requires_chromium");
        var target = MediaBoxClient.videoAddress(address.getValue());
        if (target != null && MediaBoxYouTube.clip(target) != null && MediaBoxClient.youtube(minecraft).needsPreparation()) {
            return label("requires_youtube_tools");
        }
        String status = MediaBoxClient.status(box);
        return label(status.isEmpty() ? "idle" : status);
    }

    @Override public boolean isPauseScreen() { return false; }

    private Button button(String key, int x, int y, int width, boolean primary, Runnable press) {
        return addRenderableWidget(new Button(x, y, width, 20, label(key), button -> press.run(), Supplier::get) {
            @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                boolean highlighted = active && isHoveredOrFocused();
                int background = primary && active ? (highlighted ? 0xFFF2C58E : ACCENT) : highlighted ? 0xFF3B4D45 : SURFACE;
                int foreground = !active ? 0xFF87938A : primary ? 0xFF232219 : INK;
                graphics.fill(getX(), getY(), getRight(), getBottom(), background);
                if (isFocused()) graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), INK);
                drawCentered(graphics, getMessage(), getX(), getY() + 6, getWidth(), foreground);
            }
        });
    }

    private void drawCentered(GuiGraphics graphics, Component message, int x, int y, int width, int color) {
        String title = font.plainSubstrByWidth(message.getString(), width - 8);
        graphics.drawString(font, title, x + (width - font.width(title)) / 2, y, color, false);
    }

    private final class ControlSlider extends AbstractSliderButton {
        private final DoubleFunction<Component> caption;
        private final DoubleConsumer changed;
        private final boolean deferred;
        private boolean dragging;
        private long localChange;

        ControlSlider(int x, int y, int width, double value, boolean deferred,
                      DoubleFunction<Component> caption, DoubleConsumer changed) {
            super(x, y, width, 20, Component.empty(), value);
            this.caption = caption;
            this.changed = changed;
            this.deferred = deferred;
            updateMessage();
        }

        @Override protected void updateMessage() {
            setMessage(caption.apply(value));
        }

        @Override protected void applyValue() {
            if (!dragging) {
                localChange = System.nanoTime();
                changed.accept(value);
            }
        }

        @Override public void onClick(double x, double y) {
            dragging = deferred;
            super.onClick(x, y);
        }

        @Override public void onRelease(double x, double y) {
            if (dragging) {
                dragging = false;
                applyValue();
            }
            super.onRelease(x, y);
        }

        void display(double next) {
            if (dragging || System.nanoTime() - localChange < 650_000_000L) return;
            value = Math.clamp(next, 0, 1);
            updateMessage();
        }

        @Override public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int x = getX();
            int y = getY();
            int sliderWidth = getWidth();
            int filled = (int) Math.round((sliderWidth - 8) * value);
            graphics.fill(x, y, x + sliderWidth, y + 20, active && isHoveredOrFocused() ? 0xFF3B4D45 : SURFACE);
            graphics.fill(x + 4, y + 16, x + sliderWidth - 4, y + 18, INSET);
            graphics.fill(x + 4, y + 16, x + 4 + filled, y + 18, ACCENT);
            if (isFocused()) graphics.renderOutline(x, y, sliderWidth, 20, INK);
            drawCentered(graphics, getMessage(), x, y + 4, sliderWidth, active ? INK : MUTED);
        }
    }

    private static Component label(String key) { return Component.translatable("media_box." + key); }
}
