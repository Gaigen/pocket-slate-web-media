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
    private final BrowserApp browser = new BrowserApp();

    @Override
    public void registerApps(PhoneAppRegistrar apps) {
        apps.register(new PhoneApp(id("browser"), text("title"), ICON, browser::open));
    }

    @Override
    public void registerHeldApps(Consumer<PhoneHeldApp> apps) {
        apps.accept(browser);
    }

    private static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, key);
    }

    static Component text(String key) {
        return Component.translatable("pocket_slate_browser." + key);
    }
}
