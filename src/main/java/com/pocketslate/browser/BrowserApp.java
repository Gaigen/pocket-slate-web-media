package com.pocketslate.browser;

import com.retroconsolemedia.PhoneItem;
import com.retroconsolemedia.api.client.PhoneAppCanvas;
import com.retroconsolemedia.api.client.PhoneAppContext;
import com.retroconsolemedia.api.client.PhoneHeldApp;
import com.retroconsolemedia.client.PhoneOverlayScreen;
import com.retroconsoleweb.BrowserSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** Owns one private tab while the player holds the handset that opened it. */
final class BrowserApp implements PhoneHeldApp {
    private Tab active;

    Screen open(PhoneAppContext context) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (context.window() == null || player == null) return context.home();
        var stack = player.getItemInHand(context.hand());
        if (!(stack.getItem() instanceof PhoneItem)) return context.home();
        if (!ownsDisplay(minecraft, stack)) {
            close(minecraft);
            active = new Tab(player, stack);
        }
        return screen(context);
    }

    private BrowserScreen screen(PhoneAppContext context) {
        boolean handheld = context.handheld() && PhoneOverlayScreen.canInteractWithHeldPhone(Minecraft.getInstance());
        return new BrowserScreen(this, active, context, handheld);
    }

    @Override
    public Screen resume(Minecraft minecraft, PhoneAppContext context) {
        return context.window() != null && minecraft.player != null
                && ownsDisplay(minecraft, minecraft.player.getItemInHand(context.hand())) ? screen(context) : null;
    }

    @Override
    public void tick(Minecraft minecraft) {
        if (active == null || active.holding(minecraft)) return;
        close(minecraft);
        if (minecraft.screen instanceof BrowserScreen) minecraft.setScreen(null);
    }

    @Override
    public boolean ownsDisplay(Minecraft minecraft, ItemStack handset) {
        return active != null && active.holding(minecraft) && active.matches(handset);
    }

    @Override
    public boolean sharesDisplay(Minecraft minecraft, ItemStack handset) {
        return false;
    }

    @Override
    public Frame frame(Minecraft minecraft, ItemStack handset) {
        if (!ownsDisplay(minecraft, handset)) return null;
        var texture = active.canvas.texture();
        return texture == null ? Frame.waiting(BrowserModule.text("loading"))
                : new Frame(texture, active.view.aspect(), null, true);
    }

    @Override
    public void renderDisplay(Minecraft minecraft) {
        if (active == null || active.view == null || !active.holding(minecraft)) return;
        var player = minecraft.player;
        var stack = active.matches(player.getMainHandItem()) ? player.getMainHandItem() : player.getOffhandItem();
        var graphics = new GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
        active.view.renderHeld(graphics, PhoneItem.isLandscape(stack));
    }

    @Override
    public void close(Minecraft minecraft) {
        if (active == null) return;
        active.canvas.close(minecraft);
        active.surface.close();
        active = null;
    }

    static final class Tab {
        private final LocalPlayer player;
        private final ItemStack stack;
        private final UUID handset;
        final BrowserSurface surface = BrowserSurface.openWeb(384, 574);
        final PhoneAppCanvas canvas = new PhoneAppCanvas();
        BrowserScreen view;
        private int width = 384;
        private int height = 574;

        Tab(LocalPlayer player, ItemStack stack) {
            this.player = player;
            this.stack = stack;
            this.handset = PhoneItem.handsetId(stack);
        }

        boolean matches(ItemStack candidate) {
            return candidate.getItem() instanceof PhoneItem
                    && (candidate == stack || handset != null && handset.equals(PhoneItem.handsetId(candidate)));
        }

        boolean holding(Minecraft minecraft) {
            return minecraft.player == player && player.isAlive()
                    && (matches(player.getMainHandItem()) || matches(player.getOffhandItem()));
        }

        void resize(int width, int height, int deviceScale) {
            this.width = width;
            this.height = height;
            surface.resizeWeb(width, height, deviceScale);
        }

        int webX(double fraction) { return (int) Math.floor(fraction * width); }
        int webY(double fraction) { return (int) Math.floor(fraction * height); }
    }
}
