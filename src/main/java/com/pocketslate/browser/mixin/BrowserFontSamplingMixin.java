package com.pocketslate.browser.mixin;

import com.pocketslate.browser.BrowserFontRenderType;
import com.pocketslate.browser.BrowserModule;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GlyphRenderTypes.class)
abstract class BrowserFontSamplingMixin {
    @Inject(method = {"createForIntensityTexture", "createForColorTexture"}, at = @At("RETURN"), cancellable = true)
    private static void pocketSlateBrowser$smoothFont(ResourceLocation atlas, CallbackInfoReturnable<GlyphRenderTypes> callback) {
        String path = atlas.getPath();
        if (!atlas.getNamespace().equals(BrowserModule.MOD_ID)
                || !(path.startsWith("ui/") || path.startsWith("ui_held/"))) return;
        var types = callback.getReturnValue();
        callback.setReturnValue(new GlyphRenderTypes(
                new BrowserFontRenderType(types.normal(), atlas),
                new BrowserFontRenderType(types.seeThrough(), atlas),
                new BrowserFontRenderType(types.polygonOffset(), atlas)));
    }
}
