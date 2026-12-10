package com.pocketslate.mediabox.client;

import com.retroconsole.block.ScreenBlock;
import com.retroconsole.block.ScreenBlockEntity;
import com.retroconsole.client.ScreenShell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

record Television(BlockPos corner, Direction facing, Direction orientation, int columns, int rows) {
    private static final Direction[] INPUTS = {Direction.UP, Direction.NORTH, Direction.SOUTH,
            Direction.WEST, Direction.EAST, Direction.DOWN};

    static ScreenBlockEntity near(Level level, BlockPos box) {
        return near(level, box, null);
    }

    static ScreenBlockEntity near(Level level, BlockPos box, BlockPos preferred) {
        if (preferred != null && level.hasChunkAt(preferred)
                && level.getBlockEntity(preferred) instanceof ScreenBlockEntity screen) return screen;
        for (Direction side : INPUTS) {
            BlockPos neighbor = box.relative(side);
            if (level.hasChunkAt(neighbor) && level.getBlockEntity(neighbor) instanceof ScreenBlockEntity screen) return screen;
        }
        return null;
    }

    static Viewport viewport(ScreenBlockEntity screen) {
        double aspect = aspect(screen);
        int height = aspect < 1 ? 640 : 480;
        int width = Math.min(960, Math.max(160, (int) Math.round(height * aspect)));
        return new Viewport(width, width == 960 ? (int) Math.round(width / aspect) : height);
    }

    record Viewport(int width, int height) {}

    static Television of(ScreenBlockEntity screen) {
        var state = screen.getBlockState();
        Direction facing = state.getValue(ScreenBlock.FACING);
        Direction orientation = state.getValue(ScreenBlock.ORIENTATION);
        Direction down = switch (orientation) {
            case UP -> facing;
            case DOWN -> facing.getOpposite();
            default -> Direction.DOWN;
        };
        BlockPos corner = screen.getBlockPos().relative(facing.getClockWise(), screen.getXIndex())
                .relative(down.getOpposite(), screen.getYIndex());
        return new Television(corner, facing, orientation, screen.getGridWidth(), screen.getGridHeight());
    }

    static double aspect(ScreenBlockEntity screen) {
        var aperture = ScreenShell.aperture(screen.getBlockState().getValue(ScreenBlock.DESIGN),
                screen.getGridWidth(), screen.getGridHeight());
        return Math.clamp((aperture.right() - aperture.left()) / (aperture.top() - aperture.bottom()), .30, 4.0);
    }
}
