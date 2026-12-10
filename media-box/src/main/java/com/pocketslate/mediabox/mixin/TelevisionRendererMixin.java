package com.pocketslate.mediabox.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.pocketslate.mediabox.client.MediaBoxClient;
import com.retroconsole.block.ScreenBlockEntity;
import com.retroconsole.client.ScreenBlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.objectweb.asm.Opcodes;

@Mixin(ScreenBlockEntityRenderer.class)
abstract class TelevisionRendererMixin {
    @ModifyExpressionValue(
            method = "render",
            at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
                    target = "Lcom/retroconsole/client/ScreenBlockEntityRenderer;SCREENSAVER:Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation mediaBoxPicture(ResourceLocation screensaver, @Local(argsOnly = true) ScreenBlockEntity screen) {
        return MediaBoxClient.picture(screen, screensaver);
    }
}
