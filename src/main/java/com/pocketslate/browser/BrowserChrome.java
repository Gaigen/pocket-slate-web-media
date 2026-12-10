package com.pocketslate.browser;

import com.mojang.blaze3d.systems.RenderSystem;
import com.pocketslate.browser.mixin.BrowserFontAccess;
import com.pocketslate.browser.mixin.BrowserGlyphBounds;
import com.retroconsolemedia.api.client.PhoneAppWindow.Bounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

final class BrowserChrome {
    private static final ResourceLocation FONT = sprite("ui");
    private static final ResourceLocation HELD_FONT = sprite("ui_held");
    private static final ResourceLocation CHIP = sprite("chip");
    private static final ResourceLocation GLOBE = sprite("textures/gui/globe.png");
    private static final int GLOBE_SIZE = 96;
    private static final ResourceLocation ICONS = sprite("textures/gui/browser-icons.png");
    private static final int ICON_CELL = 72;
    private static final int ICON_COLUMNS = 4;
    private static final int ICON_ROWS = 3;

    private BrowserChrome() {}

    static Font font(Font gameFont, boolean held) {
        var access = (BrowserFontAccess) gameFont;
        var face = held ? HELD_FONT : FONT;
        return new Font(id -> access.pocketSlateBrowser$getFontSet(id.equals(Style.DEFAULT_FONT) ? face : id), false);
    }

    static String fit(Font font, String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - font.width("…")) + "…";
    }

    static void monogram(GuiGraphics graphics, Font font, String letter, Bounds badge, int colour) {
        var fonts = (BrowserFontAccess) font;
        var glyph = fonts.pocketSlateBrowser$getFontSet(Style.DEFAULT_FONT).getGlyph(letter.codePointAt(0));
        var bounds = (BrowserGlyphBounds) glyph;
        float x = badge.x() + badge.width() / 2f
                - (bounds.pocketSlateBrowser$getLeft() + bounds.pocketSlateBrowser$getRight()) / 2f;
        float y = badge.y() + badge.height() / 2f
                - (bounds.pocketSlateBrowser$getUp() + bounds.pocketSlateBrowser$getDown()) / 2f;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.drawString(font, letter, 0, 0, colour, false);
        graphics.pose().popPose();
    }

    static void chip(GuiGraphics graphics, Bounds bounds, int colour) {
        tint(colour, () -> graphics.blitSprite(CHIP, bounds.x(), bounds.y(), bounds.width(), bounds.height()));
    }

    static void icon(GuiGraphics graphics, Icon icon, int x, int y, int size, int colour) {
        if (icon == Icon.GLOBE) {
            tint(colour, () -> graphics.blit(GLOBE, x, y, size, size, 0, 0, GLOBE_SIZE, GLOBE_SIZE, GLOBE_SIZE, GLOBE_SIZE));
        } else {
            int u = (icon.cell % ICON_COLUMNS) * ICON_CELL;
            int v = (icon.cell / ICON_COLUMNS) * ICON_CELL;
            tint(colour, () -> graphics.blit(ICONS, x, y, size, size, u, v, ICON_CELL, ICON_CELL,
                    ICON_COLUMNS * ICON_CELL, ICON_ROWS * ICON_CELL));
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
        BACK(0), FORWARD(1), RELOAD(2), GO(3), ALERT(4), STAR(5), SAVED(6),
        REMOVE(7), SETTINGS(8), BOOKMARKS(9), CHECK(10), GLOBE(-1);

        private final int cell;

        Icon(int cell) {
            this.cell = cell;
        }
    }
}
