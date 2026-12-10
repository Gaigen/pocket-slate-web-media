package com.pocketslate.mediabox.fabric;

import com.pocketslate.mediabox.MediaBox;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;

public final class MediaBoxFabric implements ModInitializer {
    @Override public void onInitialize() {
        var block = Registry.register(BuiltInRegistries.BLOCK, MediaBox.ID, MediaBox.createBlock());
        var item = Registry.register(BuiltInRegistries.ITEM, MediaBox.ID, MediaBox.createItem(block));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(contents -> contents.accept(item));
    }
}
