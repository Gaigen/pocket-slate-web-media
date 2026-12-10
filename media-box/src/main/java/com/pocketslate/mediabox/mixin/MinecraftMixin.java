package com.pocketslate.mediabox.mixin;

import com.pocketslate.mediabox.client.MediaBoxClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void mediaBoxTick(CallbackInfo ci) {
        MediaBoxClient.tick((Minecraft) (Object) this);
    }
}
