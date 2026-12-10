package com.pocketslate.browser;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.retroconsolemedia.api.client.PhoneAppContext;
import com.retroconsolemedia.api.client.PhoneAppView;
import com.retroconsolemedia.api.client.PhoneAppWindow.Bounds;
import com.retroconsolemedia.api.client.PhoneHandset;
import com.retroconsolemedia.api.client.PhoneOrientation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

import static com.pocketslate.browser.BrowserModule.text;

final class WebMediaScreen extends Screen implements PhoneAppView {
    private static final Gson JSON = new Gson();
    // The held model fits the live texture inside a 98 by 176 glass quad.
    private static final float HELD_GLASS_ASPECT = 98f / 176f;
    private final WebMediaApp owner;
    private final WebMediaApp.Session session;
    private final PhoneAppContext phone;
    private final PhoneAppView.Pointer pointer;
    private Bounds window;
    private int pressedButton;
    private double wheelRemainder;

    WebMediaScreen(WebMediaApp owner, WebMediaApp.Session session, PhoneAppContext phone) {
        super(text(owner.serviceKey() + ".title"));
        this.owner = owner;
        this.session = session;
        this.phone = phone;
        pointer = phone.handheld() ? PhoneAppView.createPointer(session::matches) : null;
    }

    boolean uses(WebMediaApp.Session active) { return session == active; }
    PhoneAppContext phoneContext() { return phone; }

    @Override
    protected void init() {
        if (pointer != null) {
            pointer.reset();
            return;
        }
        window = phone.window().glass(width, height);
        // Keep the content and its home gesture aligned to the glass after a turn or GUI resize.
        int logicalHeight = phone.orientation() == PhoneOrientation.LANDSCAPE
                ? WebMediaApp.LANDSCAPE_HEIGHT : WebMediaApp.PORTRAIT_HEIGHT;
        int logicalWidth = Math.max(1, Math.round((float) logicalHeight * window.width() / window.height()));
        owner.startSurface(minecraft, session, logicalWidth, logicalHeight, density(window, logicalWidth, logicalHeight), phone);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (pointer != null) {
            owner.renderDisplay(minecraft);
            return;
        }
        if (!phone.window().drawLauncher(graphics, width, height)) return;
        var colours = phone.theme().content();
        graphics.fill(window.x(), window.y(), window.right(), window.bottom(), colours.background());
        var surface = session.surface;
        if (surface != null && !surface.failed()) {
            surface.resizeScale(density(window, session.width, session.height));
            surface.draw(graphics, window.x(), window.y(), window.width(), window.height());
            if (surface.ready()) return;
        }
        String service = owner.serviceKey();
        var label = text(service + (surface == null || surface.failed() ? ".unavailable" : ".loading"));
        graphics.drawCenteredString(font, label, width / 2, height / 2, colours.text());
    }

    private int density(Bounds bounds, int logicalWidth, int logicalHeight) {
        var scale = minecraft.getWindow().getGuiScale();
        double ratio = Math.max(bounds.width() * scale / logicalWidth, bounds.height() * scale / logicalHeight);
        return Math.clamp((int) Math.ceil(ratio), 1, 3);
    }

    private Point webPoint(double x, double y) {
        if (pointer == null) {
            return new Point((int) Math.floor((x - window.x()) * session.width / window.width()),
                    (int) Math.floor((y - window.y()) * session.height / window.height()));
        }
        var glass = pointer.point(x, y, width, height);
        if (glass == null) return new Point(-1, -1);
        float frameAspect = (float) session.width / session.height;
        float glassAspect = session.width > session.height ? 1 / HELD_GLASS_ASPECT : HELD_GLASS_ASPECT;
        float fittedWidth = Math.min(1, frameAspect / glassAspect);
        float fittedHeight = Math.min(1, glassAspect / frameAspect);
        return new Point((int) Math.floor((glass.x() - (1 - fittedWidth) / 2) * session.width / fittedWidth),
                (int) Math.floor((glass.y() - (1 - fittedHeight) / 2) * session.height / fittedHeight));
    }

    private boolean inside(Point point) {
        return point.x >= 0 && point.x < session.width && point.y >= 0 && point.y < session.height;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        var point = webPoint(x, y);
        boolean inside = inside(point);
        boolean outerHome = pointer == null && (owner.isSoundCloud() || !inside)
                && phone.window().homeGesture(width, height, x, y);
        boolean soundCloudHome = owner.isSoundCloud() && inside
                && point.y >= session.height - 19 && Math.abs(point.x - session.width / 2) <= 48;
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && (outerHome || soundCloudHome)) {
            leave();
            return true;
        }
        if (session.surface == null || !inside || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        session.surface.focus(true);
        pressedButton = MouseEvent.BUTTON1;
        session.surface.mouse(MouseEvent.MOUSE_PRESSED, point.x, point.y, pressedButton, InputEvent.BUTTON1_DOWN_MASK);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (session.surface == null || pressedButton == 0 || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        var point = webPoint(x, y);
        session.surface.mouse(MouseEvent.MOUSE_RELEASED, point.x, point.y, pressedButton, 0);
        pressedButton = 0;
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (session.surface == null) return;
        var point = webPoint(x, y);
        session.surface.mouse(MouseEvent.MOUSE_MOVED, point.x, point.y, MouseEvent.NOBUTTON, 0);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (session.surface == null || pressedButton == 0 || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        var point = webPoint(x, y);
        session.surface.mouse(MouseEvent.MOUSE_DRAGGED, point.x, point.y, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        var point = webPoint(x, y);
        if (session.surface == null || !inside(point)) return false;
        if (owner.isTikTok() && vertical != 0) {
            session.surface.sendLocalEvent("phone-wheel", JSON.toJsonTree(vertical));
        }
        wheelRemainder += vertical * 36;
        int steps = (int) wheelRemainder;
        if (steps != 0) {
            wheelRemainder -= steps;
            session.surface.wheel(point.x, point.y, steps);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (session.surface == null) return false;
        session.surface.focus(true);
        int shortcut = modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER);
        if (shortcut != 0 && key == GLFW.GLFW_KEY_L) session.surface.sendLocalEvent("phone-focus-search", new JsonObject());
        else if (shortcut != 0 && key == GLFW.GLFW_KEY_V) {
            session.surface.sendLocalEvent("phone-paste", JSON.toJsonTree(minecraft.keyboardHandler.getClipboard()));
        } else BrowserInput.key(session.surface, key, modifiers, true);
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (session.surface == null) return false;
        BrowserInput.key(session.surface, key, modifiers, false);
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (session.surface == null) return false;
        session.surface.key(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, character, BrowserInput.modifiers(modifiers));
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean hidesHandsAndHud() { return pointer == null; }
    @Override public PhoneAppView.Pointer heldPointer() { return pointer; }
    @Override public void onClose() { minecraft.setScreen(null); }

    @Override
    public void tick() {
        if (pointer != null && (!PhoneHandset.canInteractInHand(minecraft)
                || !session.matches(minecraft.player.getItemInHand(phone.hand())))) onClose();
    }

    void leave() {
        owner.leave(minecraft, session);
        minecraft.setScreen(phone.home());
    }

    @Override
    public void removed() {
        var surface = session.surface;
        if (surface != null) {
            if (pressedButton != 0) surface.mouse(MouseEvent.MOUSE_RELEASED, -1, -1, pressedButton, 0);
            surface.focus(false);
        }
        pressedButton = 0;
        if (pointer != null) pointer.reset();
        super.removed();
    }

    private record Point(int x, int y) {}
}
