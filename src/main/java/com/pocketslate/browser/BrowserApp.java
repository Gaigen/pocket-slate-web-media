package com.pocketslate.browser;

import com.retroconsolemedia.api.client.PhoneAppCanvas;
import com.retroconsolemedia.api.client.PhoneAppContext;
import com.retroconsolemedia.api.client.PhoneHandset;
import com.retroconsolemedia.api.client.PhoneHeldApp;
import com.retroconsolemedia.api.client.PhoneOrientation;
import com.retroconsoleweb.BrowserSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.function.Function;

/** Owns one private tab while the player holds the handset that opened it. */
final class BrowserApp implements PhoneHeldApp {
    private Tab active;
    private BrowserProfile profile;

    BrowserProfile profile(Minecraft minecraft) {
        if (profile == null) {
            profile = new BrowserProfile(minecraft.gameDirectory.toPath().resolve("config"));
        }
        return profile;
    }

    Screen open(PhoneAppContext context) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (context.window() == null || player == null) return context.home();
        var stack = player.getItemInHand(context.hand());
        if (!PhoneHandset.isPhone(stack)) return context.home();
        if (!ownsDisplay(minecraft, stack)) {
            close(minecraft);
            active = new Tab(player, stack);
        }
        return screen(context);
    }

    Screen openAddress(PhoneAppContext context, String address, Function<PhoneAppContext, Screen> returnToApp) {
        var view = open(context);
        if (!(view instanceof BrowserScreen) || !active.surface.navigate(address)) return null;
        active.startPage = false;
        active.requestedAddress = address;
        active.navigationSource = null;
        active.returnToApp = returnToApp;
        return view;
    }

    private BrowserScreen screen(PhoneAppContext context) {
        boolean handheld = context.handheld() && PhoneHandset.canInteractInHand(Minecraft.getInstance());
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
        active.view.renderHeld(graphics, PhoneHandset.orientation(stack) == PhoneOrientation.LANDSCAPE);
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
        private final PhoneHandset handset;
        final BrowserSurface surface = BrowserSurface.openWeb(384, 574, true);
        final PhoneAppCanvas canvas = new PhoneAppCanvas();
        BrowserScreen view;
        boolean startPage = true;
        boolean fitPage;
        BrowserStartPage.View startView = BrowserStartPage.View.HOME;
        BrowserStartPage.Section startSection = BrowserStartPage.Section.BOOKMARKS;
        String requestedAddress;
        String navigationSource;
        String lastVisit = "";
        boolean waitingForVisitTitle;
        Function<PhoneAppContext, Screen> returnToApp;
        private int width = 384;
        private int height = 574;

        Tab(LocalPlayer player, ItemStack stack) {
            this.player = player;
            this.handset = new PhoneHandset(stack);
        }

        boolean matches(ItemStack candidate) {
            return handset.matches(candidate);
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
