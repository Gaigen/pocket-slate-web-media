package com.pocketslate.mediabox.neoforge;

import com.pocketslate.mediabox.MediaBox;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(MediaBox.MOD_ID)
public final class MediaBoxNeoForge {
    public MediaBoxNeoForge(IEventBus bus) {
        var blocks = DeferredRegister.createBlocks(MediaBox.MOD_ID);
        var items = DeferredRegister.createItems(MediaBox.MOD_ID);
        var block = blocks.register(MediaBox.ID.getPath(), MediaBox::createBlock);
        var item = items.register(MediaBox.ID.getPath(), () -> MediaBox.createItem(block.get()));
        blocks.register(bus);
        items.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey().equals(CreativeModeTabs.REDSTONE_BLOCKS)) event.accept(item.get());
        });
    }
}
