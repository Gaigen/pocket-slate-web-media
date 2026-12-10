package com.pocketslate.browser;

import com.retroconsolemedia.api.client.PhoneApp;
import com.retroconsolemedia.api.client.PhoneAppRegistrar;
import com.retroconsolemedia.api.client.PhoneHeldApp;
import com.retroconsolemedia.api.client.PhoneModule;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

public final class BrowserModule implements PhoneModule {
    public static final String MOD_ID = "pocket_slate_browser";
    static final ResourceLocation ICON = id("textures/gui/browser.png");
    static final ResourceLocation SOUNDCLOUD_ICON = id("textures/gui/soundcloud.png");
    static final ResourceLocation YOUTUBE_ICON = id("textures/gui/youtube.png");
    static final ResourceLocation TIKTOK_ICON = id("textures/gui/tiktok.png");
    private final BrowserApp browser = new BrowserApp();
    private final WebMediaApp soundCloud = new WebMediaApp(WebMediaApp.Service.SOUNDCLOUD);
    private final WebMediaApp youtube = new WebMediaApp(WebMediaApp.Service.YOUTUBE);

    private final WebMediaApp tiktok = new WebMediaApp(WebMediaApp.Service.TIKTOK, browser);

    @Override
    public void registerApps(PhoneAppRegistrar apps) {
        apps.register(new PhoneApp(id("browser"), text("title"), ICON, browser::open));
        apps.register(new PhoneApp(id("soundcloud"), text("soundcloud.title"), SOUNDCLOUD_ICON, soundCloud::open));
        apps.register(new PhoneApp(id("youtube"), text("youtube.title"), YOUTUBE_ICON, youtube::open));
        apps.register(new PhoneApp(id("tiktok"), text("tiktok.title"), TIKTOK_ICON, tiktok::open));
    }

    @Override
    public void registerHeldApps(Consumer<PhoneHeldApp> apps) {
        apps.accept(browser);
        apps.accept(soundCloud);
        apps.accept(youtube);
        apps.accept(tiktok);
    }

    private static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, key);
    }

    static Component text(String key, Object... args) {
        return Component.translatable("pocket_slate_browser." + key, args);
    }
}
