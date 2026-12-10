package com.pocketslate.mediabox;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.function.Consumer;

public final class MediaBox {
    public static final String MOD_ID = "pocket_slate_media_box";
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "media_box");
    private static Consumer<BlockPos> clientUse;

    private MediaBox() {}

    public static Block createBlock() {
        return new MediaBoxBlock(BlockBehaviour.Properties.of().strength(1.2f).sound(SoundType.METAL).noOcclusion());
    }

    public static Item createItem(Block block) { return new BlockItem(block, new Item.Properties()); }

    public static void setClientUse(Consumer<BlockPos> use) { clientUse = use; }

    static void useOnClient(BlockPos pos) {
        if (clientUse != null) clientUse.accept(pos.immutable());
    }
}
