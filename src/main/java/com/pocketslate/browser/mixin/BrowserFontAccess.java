package com.pocketslate.browser.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Font.class)
public interface BrowserFontAccess {
    @Invoker("getFontSet")
    FontSet pocketSlateBrowser$getFontSet(ResourceLocation id);
}
