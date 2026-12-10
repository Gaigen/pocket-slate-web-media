package com.pocketslate.mediabox.fabric;

import com.pocketslate.mediabox.MediaBox;
import com.pocketslate.mediabox.client.MediaBoxClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class MediaBoxFabricClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        if (FabricLoader.getInstance().isModLoaded("retroconsole_web")) {
            MediaBoxClient.initialize();
        } else {
            MediaBox.setClientUse(pos -> {
                var player = Minecraft.getInstance().player;
                if (player != null) player.displayClientMessage(Component.translatable("media_box.runtime_missing"), true);
            });
        }
    }
}
