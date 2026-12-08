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

    private BrowserChrome() {}

    static Font font(Font gameFont) {
        var access = (BrowserFontAccess) gameFont;
        return new Font(id -> access.pocketSlateBrowser$getFontSet(id.equals(Style.DEFAULT_FONT) ? FONT : id), false);
    }

    static void chip(GuiGraphics graphics, Bounds bounds, int colour) {
        tint(graphics, CHIP, bounds.x(), bounds.y(), bounds.width(), bounds.height(), colour);
    }

    static void icon(GuiGraphics graphics, Icon icon, int x, int y, int size, int colour) {
        tint(graphics, icon.sprite, x, y, size, size, colour);
    }

    private static void tint(GuiGraphics graphics, ResourceLocation sprite, int x, int y, int w, int h, int colour) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor((colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f, (colour & 255) / 255f,
                (colour >>> 24) / 255f);
        try {
            graphics.blitSprite(sprite, x, y, w, h);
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
