package com.pocketslate.browser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Uses the vanilla text shader with linear sampling on this app's glyph atlases. */
public final class BrowserFontRenderType extends RenderType {
    public BrowserFontRenderType(RenderType original, ResourceLocation atlas) {
        super("pocket_slate_browser_text", original.format(), original.mode(), original.bufferSize(),
                original.affectsCrumbling(), original.sortOnUpload(), () -> {
                    original.setupRenderState();
                    Minecraft.getInstance().getTextureManager().getTexture(atlas).setFilter(true, false);
                }, original::clearRenderState);
    }
}
