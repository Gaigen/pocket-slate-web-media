package com.pocketslate.browser.neoforge;

import com.pocketslate.browser.BrowserModule;
import com.retroconsolemedia.api.neoforge.RegisterPhoneModulesEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(value = BrowserModule.MOD_ID, dist = Dist.CLIENT)
public final class BrowserNeoForge {
    public BrowserNeoForge(IEventBus modBus) {
        modBus.addListener((RegisterPhoneModulesEvent event) ->
                event.register(BrowserModule.MOD_ID, BrowserModule::new));
    }
}
