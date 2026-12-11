package com.pocketslate.mediabox.client;

import com.google.gson.Gson;
import com.google.gson.JsonPrimitive;
import com.pocketslate.mediabox.MediaBox;
import com.pocketslate.mediabox.MediaBoxBlock;
import com.pocketslate.mediabox.youtube.MediaBoxYouTube;
import com.retroconsole.block.ScreenBlockEntity;
import com.retroconsoleweb.BrowserSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class MediaBoxClient {
    private static final String ORIGIN = "https://com.pocketslate.mediabox/";
    static final int MIN_RANGE = 4;
    static final int MAX_RANGE = 64;
    private static final long WAIT_LIMIT = TimeUnit.SECONDS.toNanos(75);
    private static final Gson JSON = new Gson();
    private static Session session;
    private static MediaBoxYouTube youtube;
    private static MediaBoxSettings settings;

    private MediaBoxClient() {}

    public static void initialize() {
        MediaBox.setClientUse(pos -> Minecraft.getInstance().setScreen(new MediaBoxScreen(pos)));
    }

    static String address(BlockPos box) {
        return session != null && session.box.equals(box) ? session.address : "";
    }

    static String status(BlockPos box) {
        return session != null && session.box.equals(box) ? session.status : "";
    }

    static boolean active(BlockPos box) {
        return session != null && session.box.equals(box);
    }

    static boolean muted(BlockPos box) {
        return !active(box) || session.muted;
    }

    private static MediaBoxSettings settings() {
        if (settings == null) settings = new MediaBoxSettings(Minecraft.getInstance().gameDirectory.toPath());
        return settings;
    }

    static double volume() { return settings().volume(); }
    static void setVolume(double value) { settings().setVolume(value); }
    static int soundRange() { return settings().soundRange(); }
    static void setSoundRange(int blocks) { settings().setSoundRange(blocks); }
    static void saveSettings() { if (settings != null) settings.save(); }

    static VideoTracks tracks(BlockPos box) {
        return active(box) ? session.tracks : VideoTracks.EMPTY;
    }

    static void selectQuality(BlockPos box, int quality) {
        if (active(box) && session.surface != null
                && (quality == 0 || session.tracks.qualities().contains(quality))) {
            session.surface.sendLocalEvent("media-box-quality", new JsonPrimitive(quality));
        }
    }

    static void selectAudio(BlockPos box, String language) {
        if (active(box) && session.surface != null && session.tracks.languages().contains(language)) {
            session.surface.sendLocalEvent("media-box-audio", new JsonPrimitive(language));
        }
    }

    static double duration(BlockPos box) { return active(box) ? session.duration : 0; }
    static double position(BlockPos box) { return active(box) ? session.position : 0; }

    static void seek(BlockPos box, double seconds) {
        if (active(box) && session.surface != null && Double.isFinite(seconds)) {
            session.surface.sendLocalEvent("media-box-seek", new JsonPrimitive(Math.clamp(seconds, 0, session.duration)));
        }
    }

    static boolean waiting(String status) {
        return status.equals("loading") || status.equals("resolving") || status.equals("buffering");
    }

    static boolean failed(String status) {
        return status.equals("error") || status.equals("timed_out") || status.startsWith("youtube_");
    }

    static long waitingSeconds(BlockPos box) {
        return active(box) ? TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - session.waitingSince) : 0;
    }

    static MediaBoxYouTube youtube(Minecraft game) {
        if (youtube == null) youtube = new MediaBoxYouTube(game.gameDirectory.toPath());
        return youtube;
    }

    static URI videoAddress(String input) {
        String address = input.strip();
        if (address.length() > 2048) return null;
        try {
            var uri = URI.create(address);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443)
                    ? uri : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static boolean play(Minecraft game, BlockPos box, URI address, MediaBoxYouTube.Clip clip) {
        if (game.level == null || !game.level.hasChunkAt(box)
                || !(game.level.getBlockState(box).getBlock() instanceof MediaBoxBlock)) return false;
        var screen = Television.near(game.level, box);
        if (screen == null) return false;

        var playback = clip != null ? youtube(game).playback(clip) : null;
        var next = new Session(game.level, box, screen, address.toASCIIString(), playback);
        final String page;
        try {
            page = document(next.address, clip, volume());
        } catch (IOException missingPlayer) {
            if (playback != null) playback.close();
            return false;
        }
        stop();
        next.surface = BrowserSurface.openDocument(ORIGIN, page, next.width, next.height, 1, request -> {
            if (request.startsWith("tracks ")) {
                var tracks = VideoTracks.parse(request.substring(7));
                if (tracks != null) game.execute(() -> {
                    if (session == next && next.surface != null) next.tracks = tracks;
                });
            } else if (request.startsWith("position ")) {
                var values = request.split(" ", 4);
                if (values.length == 3 && request.length() <= 80) {
                    try {
                        double position = Double.parseDouble(values[1]);
                        double duration = Double.parseDouble(values[2]);
                        if (Double.isFinite(position) && Double.isFinite(duration) && duration > 0) game.execute(() -> {
                            if (session == next && next.surface != null) {
                                next.duration = duration;
                                next.position = Math.clamp(position, 0, duration);
                            }
                        });
                    } catch (NumberFormatException ignored) {
                        // The player may briefly report an unknown duration while changing streams.
                    }
                }
            } else if (request.equals("muted") || request.equals("unmuted")) {
                game.execute(() -> {
                    if (session == next) next.muted = request.equals("muted");
                });
            } else if (request.equals("playing") || request.equals("paused") || request.equals("ended")
                    || request.equals("blocked") || request.equals("resolving") || request.equals("buffering")
                    || request.equals("error") || request.equals("youtube_error")
                    || request.equals("youtube_codecs") || request.equals("youtube_tools")) {
                game.execute(() -> {
                    if (session == next && next.surface != null && (!request.equals("paused") || next.started)) {
                        next.updateStatus(request);
                    }
                });
            } else if (playback != null) return playback.request(request);
            return CompletableFuture.completedFuture("{}");
        });
        session = next;
        return true;
    }

    static boolean togglePlayback(BlockPos box) {
        return clickOnVideo(box, 0.5);
    }

    static void toggleMute(BlockPos box) { clickOnVideo(box, 0.9); }

    private static boolean clickOnVideo(BlockPos box, double xFraction) {
        if (!active(box) || session.surface == null || !session.surface.ready()) return false;
        var surface = session.surface;
        int x = (int) (session.width * xFraction);
        int y = session.height / 2;
        // Deliver the menu click as a trusted Chromium input for media that requires a gesture.
        surface.focus(true);
        surface.mouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        surface.mouse(MouseEvent.MOUSE_RELEASED, x, y, MouseEvent.BUTTON1, 0);
        return true;
    }

    static void stop(BlockPos box) {
        if (active(box)) stop();
    }

    private static void stop() {
        if (session == null) return;
        session.release();
        session = null;
    }

    public static void tick(Minecraft game) {
        var active = session;
        if (active == null) return;
        if (game.level != active.level || game.player == null) {
            stop();
            return;
        }
        boolean boxLoaded = active.level.hasChunkAt(active.box);
        if (boxLoaded && !(active.level.getBlockState(active.box).getBlock() instanceof MediaBoxBlock)) {
            stop();
            return;
        }
        var screen = boxLoaded ? Television.near(active.level, active.box, active.input) : null;
        active.bind(screen);
        if (active.surface != null) {
            if (waiting(active.status) && System.nanoTime() - active.waitingSince >= WAIT_LIMIT) {
                active.updateStatus("timed_out");
                active.release();
            } else if (active.surface.failed()) {
                active.updateStatus("error");
                active.release();
            } else if (active.surface.ready()) {
                double gain = gain(game, active, screen);
                if (Math.abs(active.appliedVolume - gain) >= 0.002 || gain == 0 && active.appliedVolume != 0) {
                    active.surface.sendLocalEvent("media-box-volume", new JsonPrimitive(gain));
                    active.appliedVolume = gain;
                }
            }
        }
    }

    private static double gain(Minecraft game, Session active, ScreenBlockEntity screen) {
        if (screen == null) return 0;
        var listener = game.getCameraEntity() == null ? game.player.getEyePosition() : game.getCameraEntity().getEyePosition();
        double distance = Math.sqrt(active.box.distToCenterSqr(listener));
        double attenuation = Math.clamp(1 - distance / soundRange(), 0, 1);
        return Math.round(volume() * attenuation * 1000) / 1000.0;
    }

    public static ResourceLocation picture(ScreenBlockEntity screen, ResourceLocation fallback) {
        var active = session;
        if (active == null || active.surface == null || active.television == null || active.level != screen.getLevel()
                || !active.television.equals(Television.of(screen))) return fallback;
        var frame = active.surface.textureRegion(0, 0, active.width, active.height);
        return frame == null ? fallback : frame.texture();
    }

    private static String document(String address, MediaBoxYouTube.Clip clip, double volume) throws IOException {
        String nonce = UUID.randomUUID().toString();
        String playerScripts = clip == null ? "" : script(nonce, resource("shaka-player.js")) + script(nonce, resource("youtube.js"));
        String launch = clip != null ? "void startYouTube(video, " + clip.start() + ", report);" : """
                video.addEventListener("error", () => report("error"));
                video.src = %s;
                report("buffering");
                video.play().catch(error => report(error.name === "NotAllowedError" ? "blocked" : "error"));
                """.formatted(JSON.toJson(address));
        return """
                <!doctype html>
                <html><head><meta charset="utf-8">
                <meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'nonce-%1$s'; style-src 'nonce-%1$s'; media-src https: blob:; worker-src blob:; base-uri 'none'; form-action 'none'">
                <style nonce="%1$s">
                  html,body { margin:0; width:100%%; height:100%%; background:#080909; overflow:hidden }
                  video { display:block; width:100%%; height:100%%; object-fit:contain; }
                </style></head>
                <body><video id="video" muted autoplay playsinline></video>
                %2$s
                <script nonce="%1$s">
                  const video = document.getElementById("video");
                  const report = request => window.inlayQuery?.({request, onSuccess() {}, onFailure() {}});
                  video.volume = %4$s;
                  window.addEventListener("media-box-volume", event => { video.volume = event.detail; });
                  window.addEventListener("media-box-seek", event => {
                    if (Number.isFinite(video.duration)) video.currentTime = Math.min(event.detail, video.duration);
                  });
                  let lastPosition = -Infinity;
                  function position(force = false) {
                    if (!Number.isFinite(video.duration) || !force && performance.now() - lastPosition < 250) return;
                    lastPosition = performance.now();
                    report("position " + video.currentTime + " " + video.duration);
                  }
                  video.addEventListener("timeupdate", () => position());
                  video.addEventListener("loadedmetadata", () => position(true));
                  video.addEventListener("seeked", () => position(true));
                  video.addEventListener("playing", () => report("playing"));
                  video.addEventListener("pause", () => report("paused"));
                  video.addEventListener("waiting", () => { if (!video.paused) report("buffering"); });
                  video.addEventListener("ended", () => report("ended"));
                  let previousMute = video.muted;
                  video.addEventListener("volumechange", () => {
                    if (previousMute === video.muted) return;
                    previousMute = video.muted;
                    report(video.muted ? "muted" : "unmuted");
                  });
                  video.addEventListener("click", event => {
                    if (event.clientX > innerWidth * .75) {
                      video.muted = !video.muted;
                      return;
                    }
                    if (video.paused) video.play().catch(() => report("blocked"));
                    else video.pause();
                  });
                  %3$s
                </script></body></html>
                """.formatted(nonce, playerScripts, launch, Double.toString(volume));
    }

    private static String script(String nonce, String body) {
        return "<script nonce=\"" + nonce + "\">" + body + "</script>";
    }

    private static String resource(String name) throws IOException {
        try (var stream = MediaBoxClient.class.getResourceAsStream("/assets/pocket_slate_media_box/player/" + name)) {
            if (stream == null) throw new IOException("Missing media box player resource " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static final class Session {
        final ClientLevel level;
        final BlockPos box;
        Television television;
        BlockPos input;
        final String address;
        int width;
        int height;
        final MediaBoxYouTube.Playback playback;
        BrowserSurface surface;
        String status = "loading";
        boolean muted = true;
        boolean started;
        long waitingSince = System.nanoTime();
        double appliedVolume = volume();
        VideoTracks tracks = VideoTracks.EMPTY;
        double position;
        double duration;

        Session(ClientLevel level, BlockPos box, ScreenBlockEntity screen, String address, MediaBoxYouTube.Playback playback) {
            this.level = level;
            this.box = box;
            this.address = address;
            this.playback = playback;
            bind(screen);
        }

        void bind(ScreenBlockEntity screen) {
            if (screen == null) {
                television = null;
                return;
            }
            input = screen.getBlockPos();
            television = Television.of(screen);
            var size = Television.viewport(screen);
            if (width == size.width() && height == size.height()) return;
            width = size.width();
            height = size.height();
            if (surface != null) surface.resizeViewport(width, height, 1);
        }

        void updateStatus(String next) {
            if (waiting(next) && !waiting(status)) waitingSince = System.nanoTime();
            if (next.equals("playing")) started = true;
            status = next;
        }

        void release() {
            if (surface != null) {
                surface.close();
                surface = null;
            }
            if (playback != null) playback.close();
        }
    }
}
