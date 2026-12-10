package com.pocketslate.browser;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.retroconsolemedia.api.client.PhoneAppContext;
import com.retroconsolemedia.api.client.PhoneHandset;
import com.retroconsolemedia.api.client.PhoneHeldApp;
import com.retroconsolemedia.api.client.PhoneOrientation;
import com.retroconsoleweb.BrowserSurface;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;

import static com.pocketslate.browser.BrowserModule.text;

/** Owns a media session while its handset is held, across views and hand swaps. */
final class WebMediaApp implements PhoneHeldApp {
    static final int PORTRAIT_HEIGHT = 640;
    static final int LANDSCAPE_HEIGHT = 380;
    private static final Gson JSON = new Gson();
    private static final String ASSETS = "/assets/pocket_slate_browser/";
    private static final int MAX_LIBRARY_LENGTH = 180_000;
    private static final int MISSING_HANDSET_TICKS = 3;
    private static final String YOUTUBE_ORIGIN = "https://com.pocketslate.browser/";
    private static final String TIKTOK_ORIGIN = "https://com.pocketslate.tiktok/";
    private static final HttpClient METADATA = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();

    enum Service {
        SOUNDCLOUD("soundcloud"), YOUTUBE("youtube"), TIKTOK("tiktok");

        final String key;

        Service(String key) { this.key = key; }
    }

    private final Service service;
    private final BrowserApp browser;
    private Session active;
    private YouTubeTools tools;

    WebMediaApp(Service service) { this(service, null); }

    WebMediaApp(Service service, BrowserApp browser) {
        this.service = service;
        this.browser = browser;
    }

    String serviceKey() { return service.key; }
    boolean isSoundCloud() { return service == Service.SOUNDCLOUD; }
    boolean isTikTok() { return service == Service.TIKTOK; }
    private boolean isYouTube() { return service == Service.YOUTUBE; }

    Screen open(PhoneAppContext context) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (context.window() == null || player == null) return context.home();
        var stack = player.getItemInHand(context.hand());
        if (!PhoneHandset.isPhone(stack)) return context.home();
        var resumed = resume(minecraft, context);
        if (resumed != null) return resumed;
        close(minecraft);
        active = new Session(player, stack);
        return new WebMediaScreen(this, active, context);
    }

    @Override
    public Screen resume(Minecraft minecraft, PhoneAppContext context) {
        if (context.window() == null || minecraft.player == null
                || context.handheld() && (isSoundCloud() || !PhoneHandset.canInteractInHand(minecraft))
                || !ownsDisplay(minecraft, minecraft.player.getItemInHand(context.hand()))) return null;
        return new WebMediaScreen(this, active, context);
    }

    @Override
    public void tick(Minecraft minecraft) {
        var session = active;
        if (session == null) return;
        if (minecraft.player == session.player && session.player.isAlive()) {
            if (session.holding(minecraft)) {
                session.ticksMissing = 0;
                if (!isSoundCloud()) updateVisibility(minecraft, session);
                return;
            }
            // The server can update the two inventory slots on different ticks during a swap.
            if (++session.ticksMissing < MISSING_HANDSET_TICKS) return;
        }
        close(minecraft);
        if (minecraft.screen instanceof WebMediaScreen screen && screen.uses(session)) minecraft.setScreen(null);
    }

    @Override
    public boolean ownsDisplay(Minecraft minecraft, ItemStack handset) {
        return active != null && active.holding(minecraft) && active.matches(handset);
    }

    @Override
    public boolean sharesDisplay(Minecraft minecraft, ItemStack handset) { return false; }

    @Override
    public void renderDisplay(Minecraft minecraft) {
        var session = active;
        if (session == null || session.surface == null || !session.holding(minecraft)) return;
        var player = minecraft.player;
        var stack = session.matches(player.getMainHandItem()) ? player.getMainHandItem() : player.getOffhandItem();
        boolean landscape = PhoneHandset.orientation(stack) == PhoneOrientation.LANDSCAPE;
        layoutSurface(session, landscape ? 680 : 360, landscape ? LANDSCAPE_HEIGHT : PORTRAIT_HEIGHT, 1);
        var region = session.surface.textureRegion(0, 0, session.width, session.height);
        session.frame = region != null && region.u1() == 1 && region.v1() == 1
                ? new Frame(region.texture(), (float) session.width / session.height) : null;
    }

    @Override
    public Frame frame(Minecraft minecraft, ItemStack handset) {
        if (!ownsDisplay(minecraft, handset)) return null;
        if (active.frame != null) return active.frame;
        return Frame.waiting(text(active.surface != null && !active.surface.failed()
                ? service.key + ".loading" : service.key + ".unavailable"));
    }

    @Override
    public void close(Minecraft minecraft) {
        var session = active;
        active = null;
        if (session != null) {
            session.stream.close();
            if (session.surface != null) session.surface.close();
        }
    }

    void leave(Minecraft minecraft, Session session) {
        if (active == session) close(minecraft);
    }

    void startSurface(Minecraft minecraft, Session session, int width, int height, int density, PhoneAppContext context) {
        if (active != session) return;
        layoutSurface(session, width, height, density);
        if (session.surface != null) return;

        var directory = minecraft.gameDirectory.toPath().resolve("config/pocket-slate-" + service.key);
        var profile = directory.resolve(minecraft.getUser().getProfileId() + ".json");
        var settings = appearance(minecraft, context);

        try {
            Files.createDirectories(directory);
            if (isYouTube() && tools == null) tools = new YouTubeTools(directory.resolve("tools"));
            var youtubeTools = tools;
            Function<String, CompletionStage<String>> bridge = request -> {
                if (youtubeTools != null && request.equals("prepare-tools")) return youtubeTools.prepare();
                if (youtubeTools != null && request.equals("tools-status")) {
                    return CompletableFuture.completedFuture(youtubeTools.status().toString());
                }
                if (isYouTube() && request.startsWith("stream ") && validVideoId(request.substring(7))) {
                    return session.stream.resolve(request.substring(7), YouTubeStream.StreamType.HLS, youtubeTools.executables());
                }
                if (isYouTube() && request.startsWith("dash ") && validVideoId(request.substring(5))) {
                    return session.stream.resolve(request.substring(5), YouTubeStream.StreamType.DASH, youtubeTools.executables());
                }
                if (isYouTube() && request.startsWith("progressive ") && validVideoId(request.substring(12))) {
                    return session.stream.resolve(request.substring(12), YouTubeStream.StreamType.MP4, youtubeTools.executables());
                }
                if (isYouTube() && request.startsWith("media ")) return session.stream.media(request);
                if (isYouTube() && request.startsWith("metadata ") && validVideoId(request.substring(9))) {
                    return metadata(request.substring(9));
                }
                if (isYouTube() && request.startsWith("search ") && validSearch(request.substring(7))) {
                    return YouTubeSearch.search(METADATA, request.substring(7).strip(), russian(settings));
                }
                if (isYouTube() && request.startsWith("channel ") && YouTubeSearch.validChannel(request.substring(8))) {
                    return YouTubeSearch.channel(METADATA, request.substring(8), russian(settings), false);
                }
                if (isYouTube() && request.startsWith("channel-shorts ") && YouTubeSearch.validChannel(request.substring(15))) {
                    return YouTubeSearch.channel(METADATA, request.substring(15), russian(settings), true);
                }
                if (service == Service.TIKTOK && request.startsWith("resolve-tiktok ")) {
                    return TikTokLinks.resolve(METADATA, request.substring(15));
                }
                if (service == Service.TIKTOK && request.startsWith("metadata-tiktok ")) {
                    return TikTokLinks.metadata(METADATA, request.substring(16));
                }
                return CompletableFuture.completedFuture(handleRequest(request, profile, settings, minecraft, session, youtubeTools));
            };
            if (isYouTube()) {
                session.surface = BrowserSurface.openDocument(YOUTUBE_ORIGIN, youtubeDocument(), width, height, density, bridge);
            } else if (service == Service.TIKTOK) {
                session.surface = BrowserSurface.openDocument(TIKTOK_ORIGIN, tiktokDocument(), width, height, density, bridge);
            } else {
                var ui = directory.resolve("ui");
                Files.createDirectories(ui);
                copyResource("soundcloud/index.html", ui.resolve("index.html"));
                copyResource("soundcloud/app.css", ui.resolve("app.css"));
                copyResource("soundcloud/app.js", ui.resolve("app.js"));
                copyResource("font/inter.ttf", ui.resolve("inter.ttf"));
                copyResource("textures/gui/soundcloud.png", ui.resolve("soundcloud.png"));
                session.surface = BrowserSurface.openLocal(ui.resolve("index.html"), width, height, density, bridge);
            }
        } catch (IOException problem) {
            LoggerFactory.getLogger(BrowserModule.MOD_ID).warn("Could not load the media app UI", problem);
        }
    }

    private static void layoutSurface(Session session, int width, int height, int density) {
        if (session.width != width || session.height != height) session.frame = null;
        session.width = width;
        session.height = height;
        if (session.surface != null) session.surface.resizeViewport(width, height, density);
    }

    private static void updateVisibility(Minecraft minecraft, Session session) {
        var player = minecraft.player;
        var view = minecraft.screen instanceof WebMediaScreen screen && screen.uses(session) ? screen : null;
        boolean visibleInHand = minecraft.screen == null && !minecraft.options.hideGui
                && minecraft.options.getCameraType().isFirstPerson() && minecraft.getCameraEntity() == player
                && !player.isScoping() && !player.isSleeping() && !player.isInvisible() && !player.isSpectator();
        setVisible(session, minecraft.isWindowActive() && (view != null || visibleInHand));
        if (session.surface != null && session.surface.ready()) {
            boolean held = minecraft.screen == null || view != null && !view.hidesHandsAndHud();
            if (session.heldUi != held) {
                session.heldUi = held;
                session.surface.sendLocalEvent("phone-held-display", JSON.toJsonTree(held));
            }
        }
    }

    private static void setVisible(Session session, boolean visible) {
        if (session.surface == null || !session.surface.ready() || session.visible == visible) return;
        session.visible = visible;
        session.surface.sendLocalEvent("phone-visibility", JSON.toJsonTree(visible));
    }

    private static String youtubeDocument() throws IOException {
        var nonce = UUID.randomUUID().toString();
        return readText("youtube/index.html")
                .replace("{{NONCE}}", nonce)
                .replace("{{FONT}}", encodedAsset("font/inter.ttf"))
                .replace("{{ICON}}", encodedAsset("textures/gui/youtube.png"))
                .replace("{{STYLE}}", readText("youtube/app.css"))
                .replace("{{SHAKA}}", readText("youtube/shaka-player.js"))
                .replace("{{SCRIPT}}", readText("youtube/app.js"));
    }

    private static String tiktokDocument() throws IOException {
        return readText("tiktok/index.html")
                .replace("{{NONCE}}", UUID.randomUUID().toString())
                .replace("{{FONT}}", encodedAsset("font/inter.ttf"))
                .replace("{{ICON}}", encodedAsset("textures/gui/tiktok.png"))
                .replace("{{STYLE}}", readText("tiktok/app.css"))
                .replace("{{SCRIPT}}", readText("tiktok/app.js"));
    }

    private static byte[] readAsset(String path) throws IOException {
        try (var stream = WebMediaApp.class.getResourceAsStream(ASSETS + path)) {
            if (stream == null) throw new IOException("Missing asset " + path);
            return stream.readAllBytes();
        }
    }

    private static String readText(String path) throws IOException {
        return new String(readAsset(path), StandardCharsets.UTF_8);
    }

    private static String encodedAsset(String path) throws IOException {
        return Base64.getEncoder().encodeToString(readAsset(path));
    }

    private static boolean validVideoId(String id) { return id.matches("[a-zA-Z0-9_-]{11}"); }

    private static URI watchUrl(String id) { return URI.create("https://www.youtube.com/watch?v=" + id); }

    private static URI watchUrl(String id, int seconds) {
        return seconds > 0 && seconds <= 86400
                ? URI.create(watchUrl(id) + "&t=" + seconds + "s") : watchUrl(id);
    }

    private static boolean validSearch(String query) {
        return query.length() <= YouTubeSearch.MAX_QUERY && !query.isBlank()
                && query.chars().noneMatch(Character::isISOControl);
    }

    private static boolean russian(JsonObject settings) { return settings.get("language").getAsString().startsWith("ru"); }

    private static CompletableFuture<String> metadata(String id) {
        var request = HttpRequest.newBuilder(URI.create("https://www.youtube.com/oembed?format=json&url="
                        + URLEncoder.encode(watchUrl(id).toString(), StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(8)).GET().build();
        return METADATA.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream()).handle((response, error) -> {
            var answer = new JsonObject();
            answer.addProperty("ok", true);
            if (response == null) return JSON.toJson(answer);
            try (var body = response.body()) {
                if (response.statusCode() != 200) return JSON.toJson(answer);
                var data = JsonParser.parseString(new String(body.readNBytes(16_384), StandardCharsets.UTF_8)).getAsJsonObject();
                copyMetadata(data, answer, "title", "title");
                copyMetadata(data, answer, "author_name", "author");
            } catch (IOException | RuntimeException ignored) {
                // Metadata is optional. The official embed can still try to load the video.
            }
            return YouTubeSearch.jsonForBridge(answer);
        });
    }

    static void copyMetadata(JsonObject source, JsonObject result, String key, String field) {
        var value = source.get(key);
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            var text = value.getAsString().strip();
            result.addProperty(field, text.substring(0, Math.min(200, text.length())));
        }
    }

    private static void copyResource(String source, Path destination) throws IOException {
        try (var stream = WebMediaApp.class.getResourceAsStream(ASSETS + source)) {
            if (stream == null) throw new IOException("Missing asset " + source);
            Files.copy(stream, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static JsonObject appearance(Minecraft minecraft, PhoneAppContext context) {
        var theme = context.theme();
        var content = theme.content();
        var settings = new JsonObject();
        settings.addProperty("language", minecraft.getLanguageManager().getSelected());
        settings.addProperty("base", colour(content.background()));
        settings.addProperty("panel", colour(content.card()));
        settings.addProperty("raised", colour(content.subdued()));
        settings.addProperty("ink", colour(content.text()));
        settings.addProperty("muted", colour(content.mutedText()));
        settings.addProperty("focus", colour(theme.primary().focus()));
        return settings;
    }

    private static String colour(int argb) {
        return String.format("#%06x", argb & 0xFFFFFF);
    }

    private String handleRequest(String request, Path profile, JsonObject settings, Minecraft minecraft, Session session,
                                 YouTubeTools youtubeTools) {
        var answer = new JsonObject();
        try {
            if (request.equals("setup")) {
                answer.add("settings", settings);
                if (youtubeTools != null) answer.add("tools", youtubeTools.status());
                if (Files.isRegularFile(profile) && Files.size(profile) <= MAX_LIBRARY_LENGTH) {
                    var value = JsonParser.parseString(Files.readString(profile));
                    if (value.isJsonObject()) answer.add("library", value);
                }
            } else if (request.equals("minimize")) {
                minecraft.execute(() -> {
                    if (active == session && minecraft.screen instanceof WebMediaScreen screen && screen.uses(session)) {
                        screen.onClose();
                    }
                });
            } else if (!isSoundCloud() && request.equals("home")) {
                minecraft.execute(() -> {
                    if (active == session && minecraft.screen instanceof WebMediaScreen screen && screen.uses(session)) {
                        screen.leave();
                    }
                });
            } else if (isTikTok() && request.equals("tiktok-discover")) {
                browseTikTok(minecraft, session, TikTokLinks.discover());
            } else if (isTikTok() && request.startsWith("tiktok-search ")) {
                var address = TikTokLinks.search(request.substring(14));
                if (address == null) throw new IllegalArgumentException("Invalid TikTok search");
                browseTikTok(minecraft, session, address);
            } else if (isTikTok() && request.startsWith("open-tiktok ")) {
                var post = TikTokLinks.post(request.substring(12));
                if (post == null) throw new IllegalArgumentException("Invalid TikTok URL");
                minecraft.execute(() -> {
                    if (active == session && minecraft.screen instanceof WebMediaScreen screen && screen.uses(session)) {
                        Util.getPlatform().openUri(post.url());
                    }
                });
            } else if (isYouTube() && request.matches("open(?:-short)? [A-Za-z0-9_-]{11}(?: [0-9]{1,5})?")) {
                var fields = request.split(" ");
                var address = fields[0].equals("open-short") ? URI.create("https://www.youtube.com/shorts/" + fields[1])
                        : watchUrl(fields[1], fields.length == 3 ? Integer.parseInt(fields[2]) : 0);
                minecraft.execute(() -> {
                    if (active == session && minecraft.screen instanceof WebMediaScreen screen && screen.uses(session)) {
                        Util.getPlatform().openUri(address);
                    }
                });
            } else if (isYouTube() && request.startsWith("search-web ") && validSearch(request.substring(11))) {
                minecraft.execute(() -> {
                    if (active == session && minecraft.screen instanceof WebMediaScreen screen && screen.uses(session)) {
                        Util.getPlatform().openUri(YouTubeSearch.resultsPage(request.substring(11).strip(), russian(settings)));
                    }
                });
            } else if (isYouTube() && request.matches("channel(?:-shorts)?-web UC[A-Za-z0-9_-]{22}")) {
                var fields = request.split(" ", 2);
                minecraft.execute(() -> {
                    if (active == session && minecraft.screen instanceof WebMediaScreen screen && screen.uses(session)) {
                        Util.getPlatform().openUri(YouTubeSearch.channelPage(fields[1], russian(settings),
                                fields[0].equals("channel-shorts-web")));
                    }
                });
            } else if (isYouTube() && request.matches("error [0-9]{1,5} (?:visible|hidden) [0-9]{1,5}")) {
                var fields = request.split(" ");
                LoggerFactory.getLogger(BrowserModule.MOD_ID).warn(
                        "YouTube player reported error {} with a {} display at {}s", fields[1], fields[2], fields[3]);
            } else if (request.startsWith("save ") && request.length() <= MAX_LIBRARY_LENGTH) {
                JsonElement value = JsonParser.parseString(request.substring(5));
                if (!value.isJsonObject()) throw new IllegalArgumentException("Invalid media library");
                saveLibrary(profile, value);
            } else {
                throw new IllegalArgumentException("Unknown media request");
            }
            answer.addProperty("ok", true);
        } catch (Exception problem) {
            answer.addProperty("ok", false);
            LoggerFactory.getLogger(BrowserModule.MOD_ID).warn("Media app request failed", problem);
        }
        return JSON.toJson(answer);
    }

    private void browseTikTok(Minecraft minecraft, Session session, String address) {
        minecraft.execute(() -> {
            if (active != session || !(minecraft.screen instanceof WebMediaScreen screen) || !screen.uses(session)) return;
            var next = browser.openAddress(screen.phoneContext(), address, this::open);
            if (next != null) {
                close(minecraft);
                minecraft.setScreen(next);
            }
        });
    }

    private static void saveLibrary(Path profile, JsonElement value) throws IOException {
        Path pending = Files.createTempFile(profile.getParent(), "library-", ".tmp");
        try {
            Files.writeString(pending, JSON.toJson(value));
            if (Files.size(pending) > MAX_LIBRARY_LENGTH) throw new IOException("SoundCloud library too large");
            try {
                Files.move(pending, profile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(pending, profile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    static final class Session {
        final YouTubeStream stream = new YouTubeStream();
        private final LocalPlayer player;
        private final PhoneHandset handset;
        private int ticksMissing;
        BrowserSurface surface;
        int width;
        int height;
        private Frame frame;
        private boolean visible = true;
        private boolean heldUi;

        Session(LocalPlayer player, ItemStack stack) {
            this.player = player;
            handset = new PhoneHandset(stack);
        }

        boolean matches(ItemStack stack) {
            return handset.matches(stack);
        }

        boolean holding(Minecraft minecraft) {
            return minecraft.player == player && player.isAlive()
                    && (matches(player.getMainHandItem()) || matches(player.getOffhandItem()));
        }
    }
}
