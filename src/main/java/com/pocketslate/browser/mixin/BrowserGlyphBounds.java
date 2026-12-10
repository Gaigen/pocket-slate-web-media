package com.pocketslate.browser.mixin;

import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BakedGlyph.class)
public interface BrowserGlyphBounds {
    @Accessor("left") float pocketSlateBrowser$getLeft();
    @Accessor("right") float pocketSlateBrowser$getRight();
    @Accessor("up") float pocketSlateBrowser$getUp();
    @Accessor("down") float pocketSlateBrowser$getDown();
}
