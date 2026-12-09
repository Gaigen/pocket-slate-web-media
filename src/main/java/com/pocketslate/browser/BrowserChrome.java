package com.pocketslate.browser;

import com.mojang.blaze3d.systems.RenderSystem;
import com.pocketslate.browser.mixin.BrowserFontAccess;
import com.retroconsolemedia.api.client.PhoneAppWindow.Bounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

final class BrowserChrome {
    private static final ResourceLocation FONT = sprite("ui");
    private static final ResourceLocation CHIP = sprite("chip");
    private static final ResourceLocation GLOBE = sprite("textures/gui/globe.png");
    private static final int GLOBE_SIZE = 96;

    private BrowserChrome() {}

    static Font font(Font gameFont) {
        var access = (BrowserFontAccess) gameFont;
        return new Font(id -> access.pocketSlateBrowser$getFontSet(id.equals(Style.DEFAULT_FONT) ? FONT : id), false);
    }

    static void chip(GuiGraphics graphics, Bounds bounds, int colour) {
        tint(colour, () -> graphics.blitSprite(CHIP, bounds.x(), bounds.y(), bounds.width(), bounds.height()));
    }

    static void icon(GuiGraphics graphics, Icon icon, int x, int y, int size, int colour) {
        if (icon == Icon.GLOBE) {
            tint(colour, () -> graphics.blit(GLOBE, x, y, size, size, 0, 0, GLOBE_SIZE, GLOBE_SIZE, GLOBE_SIZE, GLOBE_SIZE));
        } else {
            tint(colour, () -> graphics.blitSprite(icon.sprite, x, y, size, size));
        }
    }

    private static void tint(int colour, Runnable draw) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor((colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f, (colour & 255) / 255f,
                (colour >>> 24) / 255f);
        try {
            draw.run();
        } finally {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
    }

    private static ResourceLocation sprite(String path) {
        return ResourceLocation.fromNamespaceAndPath(BrowserModule.MOD_ID, path);
    }

    enum Icon {
        BACK("back"), FORWARD("forward"), RELOAD("reload"), GO("go"), GLOBE("globe"), ALERT("alert");

        private final ResourceLocation sprite;

        Icon(String path) {
            sprite = BrowserChrome.sprite(path);
        }
    }
}
