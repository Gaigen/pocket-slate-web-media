package com.pocketslate.browser;

import com.retroconsolemedia.api.client.PhoneAppCanvas;
import com.retroconsolemedia.api.client.PhoneAppContext;
import com.retroconsolemedia.api.client.PhoneAppWindow.Bounds;
import com.retroconsolemedia.api.client.PhoneOrientation;
import com.retroconsolemedia.client.PhoneHeldPointer;
import com.retroconsolemedia.client.PhoneOverlayScreen;
import com.retroconsolemedia.client.PhoneSharedScreen;
import com.retroconsoleweb.BrowserSurface;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import org.lwjgl.glfw.GLFW;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

import static com.pocketslate.browser.BrowserModule.text;

final class BrowserScreen extends Screen implements PhoneOverlayScreen, PhoneSharedScreen {
    private static final int BAR = 23;
    private static final int FOOTER = 12;
    private static final int EDGE = 5;

    private final BrowserApp owner;
    private final BrowserApp.Tab tab;
    private final PhoneAppContext phone;
    private final boolean handheld;
    private final PhoneHeldPointer pointer;
    private final PhoneAppCanvas canvas = new PhoneAppCanvas();
    private Bounds window;
    private Bounds page;
    private EditBox address;
    private Button back;
    private Button forward;
    private int panelWidth;
    private int panelHeight;
    private double scale;
    private String shownAddress;
    private boolean invalidAddress;
    private boolean pageFocused;
    private boolean pagePressed;
    private double wheelRemainder;

    BrowserScreen(BrowserApp owner, BrowserApp.Tab tab, PhoneAppContext phone, boolean handheld) {
        super(text("title"));
        this.owner = owner;
        this.tab = tab;
        this.phone = phone;
        this.handheld = handheld;
        pointer = new PhoneHeldPointer(tab::matches, false);
    }

    @Override
    protected void init() {
        var previousAddress = address != null && address.isFocused() ? address.getValue() : null;
        boolean wide = phone.orientation() == PhoneOrientation.LANDSCAPE;
        if (handheld) {
            panelWidth = wide ? 356 : 224;
            panelHeight = wide ? 198 : 402;
            window = new Bounds(0, 0, panelWidth, panelHeight);
            scale = 1;
        } else {
            window = phone.window().viewport(width, height);
            panelWidth = wide ? 370 : 224;
            scale = (double) window.width() / panelWidth;
            panelHeight = Math.max(50, (int) (window.height() / scale));
        }

        int addressX = wide ? 74 : EDGE;
        int addressY = wide ? EDGE : BAR + EDGE;
        int addressWidth = panelWidth - addressX - 49;
        addButton("×", "close", panelWidth - EDGE - 20, EDGE, 20, this::leave);
        back = addButton("←", "back", EDGE, EDGE, 20, tab.surface::goBack);
        forward = addButton("→", "forward", EDGE + 22, EDGE, 20, tab.surface::goForward);
        addButton("↻", "reload", EDGE + 44, EDGE, 20, this::reload);
        address = addRenderableWidget(new EditBox(font, addressX + 5, addressY, addressWidth - 10, 19, text("address")));
        address.setBordered(false);
        address.setMaxLength(2048);
        address.setHint(text("address"));
        address.setTextColor(phone.theme().content().text());
        shownAddress = displayAddress(tab.surface.webState().url());
        address.setValue(previousAddress == null ? shownAddress : previousAddress);
        address.setCursorPosition(0);
        address.setHighlightPos(0);
        if (shownAddress.isEmpty()) focusAddress();
        addButton("↵", "go", addressX + addressWidth + 3, addressY, 20, this::navigate);

        int top = wide ? BAR + 2 : 2 * BAR + 2;
        page = new Bounds(0, top, panelWidth, Math.max(1, panelHeight - top - (handheld ? FOOTER : 0)));
        int pixelWidth = wide ? 740 : 448;
        tab.resize(pixelWidth, (int) Math.clamp(Math.round(pixelWidth * page.height() / (double) page.width()), 48, 1500));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        var point = point(mouseX, mouseY);
        if (handheld) {
            canvas.render(minecraft, graphics, panelWidth, panelHeight,
                    target -> renderContents(target, mark(point.x), mark(point.y), delta));
        } else {
            phone.window().draw(graphics, width, height);
            graphics.pose().pushPose();
            graphics.pose().translate(window.x(), window.y(), 0);
            graphics.pose().scale((float) scale, (float) scale, 1);
            try {
                renderContents(graphics, mark(point.x), mark(point.y), delta);
            } finally {
                graphics.pose().popPose();
            }
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // The phone chrome or the held glass already paints this screen's background.
    }

    private void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        var colours = phone.theme().content();
        var state = tab.surface.webState();
        boolean blank = "about:blank".equals(state.url());
        back.active = state.canGoBack();
        forward.active = state.canGoForward();

        graphics.fill(0, 0, panelWidth, panelHeight, colours.background());
        graphics.fill(page.x(), page.y(), page.right(), page.bottom(), colours.card());
        if (handheld) {
            graphics.fill(panelWidth / 2 - 16, panelHeight - 7, panelWidth / 2 + 16, panelHeight - 5, colours.mutedText());
        }
        if (!blank && !state.error() && !tab.surface.failed()) {
            tab.surface.draw(graphics, page.x(), page.y(), page.width(), page.height());
        }
        if (blank || state.error() || tab.surface.failed() || !tab.surface.ready()) {
            var label = tab.surface.failed() ? text("unavailable") : state.error() ? text("error")
                    : blank && !state.loading() ? text("start") : text("loading");
            graphics.drawCenteredString(font, label, panelWidth / 2, page.y() + Math.max(2, page.height() / 2 - 5), colours.text());
        }
        if (state.loading()) graphics.fill(0, page.y(), panelWidth, page.y() + 1, phone.theme().primary().focus());
        int left = address.getX() - 5;
        int right = address.getRight() + 5;
        graphics.fill(left, address.getY(), right, address.getBottom(), colours.card());
        if (address.isFocused() || invalidAddress) {
            graphics.renderOutline(left, address.getY(), right - left, address.getHeight(),
                    invalidAddress ? 0xFFE78376 : phone.theme().primary().focus());
        }
        super.render(graphics, mouseX, mouseY, delta);
        if (invalidAddress) {
            graphics.fill(0, page.y(), panelWidth, page.y() + 18, colours.background());
            graphics.drawCenteredString(font, text("invalid"), panelWidth / 2, page.y() + 5, colours.text());
        }
    }

    private Button addButton(String label, String action, int x, int y, int w, Runnable handler) {
        var name = text(action);
        var button = new Button(x, y, w, 19, Component.literal(label), ignored -> handler.run(), ignored -> name.copy()) {
            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                var colours = phone.theme().content();
                graphics.fill(getX(), getY(), getRight(), getBottom(), isHoveredOrFocused() ? colours.subdued() : colours.card());
                if (isFocused()) {
                    graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), phone.theme().primary().focus());
                }
                graphics.drawCenteredString(font, getMessage(), getX() + getWidth() / 2, getY() + 5,
                        active ? colours.text() : colours.mutedText());
            }
        };
        return addRenderableWidget(button);
    }

    private void navigate() {
        String input = address.getValue().strip();
        String url = input.contains("://") ? input : "https://" + input;
        if (input.isEmpty() || !tab.surface.navigate(url)) {
            invalidAddress = true;
            focusAddress();
            return;
        }
        invalidAddress = false;
        shownAddress = url;
        address.setValue(url);
        address.setCursorPosition(0);
        address.setHighlightPos(0);
        focusPage();
    }

    private void reload() {
        invalidAddress = false;
        tab.surface.reload();
    }

    private void focusAddress() {
        pageFocused = false;
        tab.surface.focus(false);
        setFocused(address);
    }

    private void focusPage() {
        setFocused(null);
        pageFocused = true;
        tab.surface.focus(true);
    }

    @Override
    public void tick() {
        if (minecraft.player == null || !tab.matches(minecraft.player.getItemInHand(phone.hand()))
                || handheld && !PhoneOverlayScreen.canInteractWithHeldPhone(minecraft)) {
            onClose();
            return;
        }
        var state = tab.surface.webState();
        String current = displayAddress(state.url());
        if (!address.isFocused() && !state.loading() && !current.equals(shownAddress)) {
            shownAddress = current;
            address.setValue(current);
            address.setCursorPosition(0);
            address.setHighlightPos(0);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean hidesHandsAndHud() { return !handheld; }
    @Override public PhoneHeldPointer heldPointer() { return handheld ? pointer : null; }
    @Override public boolean drawsHeldPanel() { return handheld; }
    @Override public ResourceLocation heldPanelTexture() { return canvas.texture(); }
    @Override public InteractionHand sharedHand() { return phone.hand(); }
    @Override public Bounds sharedGlass() { return null; }

    @Override
    public void onClose() {
        minecraft.setScreen(null);
    }

    private void leave() {
        owner.close(minecraft);
        minecraft.setScreen(phone.home());
    }

    @Override
    public void removed() {
        if (pagePressed) sendMouse(MouseEvent.MOUSE_RELEASED, new Point(-1, -1), MouseEvent.BUTTON1, 0);
        canvas.close(minecraft);
        pointer.reset();
        tab.surface.focus(false);
        pagePressed = false;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        var position = point(x, y);
        if (button == 0 && home(x, y, position)) {
            leave();
            return true;
        }
        if (page.contains(position.x, position.y) && tab.surface.ready()
                && !"about:blank".equals(tab.surface.webState().url()) && button == 0) {
            focusPage();
            pagePressed = true;
            invalidAddress = false;
            sendMouse(MouseEvent.MOUSE_PRESSED, position, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
            return true;
        }
        tab.surface.focus(false);
        pageFocused = false;
        boolean consumed = super.mouseClicked(position.x, position.y, button);
        if (address.isFocused()) invalidAddress = false;
        return consumed;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        var position = point(x, y);
        if (button != 0 || !pagePressed) return super.mouseReleased(position.x, position.y, button);
        pagePressed = false;
        sendMouse(MouseEvent.MOUSE_RELEASED, position, MouseEvent.BUTTON1, 0);
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        var position = point(x, y);
        if (page.contains(position.x, position.y)) sendMouse(MouseEvent.MOUSE_MOVED, position, MouseEvent.NOBUTTON, 0);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        var position = point(x, y);
        if (button != 0 || !pagePressed) return super.mouseDragged(position.x, position.y, button, dx, dy);
        sendMouse(MouseEvent.MOUSE_DRAGGED, position, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        var pos = point(x, y);
        if (!page.contains(pos.x, pos.y) || vertical == 0) return false;
        wheelRemainder -= vertical;
        int steps = (int) wheelRemainder;
        if (steps != 0) {
            wheelRemainder -= steps;
            tab.surface.wheel(webX(pos), webY(pos), steps);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (key == GLFW.GLFW_KEY_L && (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0) {
            focusAddress();
            address.setCursorPosition(address.getValue().length());
            address.setHighlightPos(0);
            return true;
        }
        if (address.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            navigate();
            return true;
        }
        if (!pageFocused) return super.keyPressed(key, scanCode, modifiers);
        BrowserInput.key(tab.surface, key, modifiers, true);
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (!pageFocused) return super.keyReleased(key, scanCode, modifiers);
        BrowserInput.key(tab.surface, key, modifiers, false);
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (!pageFocused) return super.charTyped(character, modifiers);
        tab.surface.key(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, character, BrowserInput.modifiers(modifiers));
        return true;
    }

    private boolean home(double x, double y, Point position) {
        return handheld ? position.y >= page.bottom() && position.y < panelHeight
                && Math.abs(position.x - panelWidth / 2.0) < 32 : phone.window().homeGesture(width, height, x, y);
    }

    private void sendMouse(int action, Point pos, int button, int flags) {
        tab.surface.mouse(action, webX(pos), webY(pos), button, flags);
    }

    private int webX(Point pos) { return tab.webX((pos.x - page.x()) / page.width()); }
    private int webY(Point pos) { return tab.webY((pos.y - page.y()) / page.height()); }

    private Point point(double x, double y) {
        if (!handheld) return new Point((x - window.x()) / scale, (y - window.y()) / scale);
        var projected = pointer.point(x, y, width, height);
        return projected == null ? new Point(-10000, -10000)
                : new Point(projected.x() * panelWidth, projected.y() * panelHeight);
    }

    private static String displayAddress(String value) {
        return BrowserSurface.isWebAddress(value) ? value : "";
    }

    private static int mark(double position) { return (int) Math.floor(position); }

    private record Point(double x, double y) {}
}
