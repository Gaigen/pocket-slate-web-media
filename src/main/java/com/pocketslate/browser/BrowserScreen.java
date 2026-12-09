package com.pocketslate.browser;

import com.retroconsolemedia.api.client.PhoneAppContext;
import com.retroconsolemedia.api.client.PhoneAppWindow.Bounds;
import com.retroconsolemedia.api.client.PhoneOrientation;
import com.retroconsolemedia.client.PhoneHeldPointer;
import com.retroconsolemedia.client.PhoneOverlayScreen;
import com.retroconsolemedia.client.PhoneSharedScreen;
import com.retroconsoleweb.BrowserSurface;
import net.minecraft.client.gui.Font;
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
import java.net.URI;
import java.util.function.Supplier;

import static com.pocketslate.browser.BrowserChrome.Icon;
import static com.pocketslate.browser.BrowserModule.text;

final class BrowserScreen extends Screen implements PhoneOverlayScreen, PhoneSharedScreen {
    private static final int TOOL = 25;
    private static final int ADDRESS_TEXT_Y = (TOOL - 10) / 2 + 2;
    private static final int FOOTER = 14;
    private static final int EDGE = 8;
    private static final int WHEEL_UNITS_PER_NOTCH = 36;
    private static final int MAX_EXPANDED_SCALE = 4;
    private static final int HELD_CANVAS_SCALE = 2;

    private final BrowserApp owner;
    private final BrowserApp.Tab tab;
    private final PhoneAppContext phone;
    private final boolean handheld;
    private final PhoneHeldPointer pointer;
    private Bounds window;
    private Bounds page;
    private Bounds navigation;
    private Bounds addressPill;
    private Font uiFont;
    private EditBox address;
    private Button back;
    private Button forward;
    private Button addressAction;
    private int panelWidth;
    private int panelHeight;
    private boolean wide;
    private boolean expandedLayout;
    private boolean fullscreen;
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
        window = phone.window().glass(width, height);
        if (uiFont == null) uiFont = BrowserChrome.font(font);
        configurePanel(phone.orientation() == PhoneOrientation.LANDSCAPE, !handheld, previousAddress);
        if (shownAddress.isEmpty()) focusAddress();
        tab.view = this;
    }

    private void configurePanel(boolean wide, boolean expanded, String previousAddress) {
        this.wide = wide;
        expandedLayout = expanded;
        panelHeight = wide ? 198 : 402;
        panelWidth = wide ? 356 : 224;
        if (expanded) panelWidth = Math.round((float) panelHeight * window.width() / window.height());
        int toolbarY = panelHeight - FOOTER - TOOL - 5;
        navigation = new Bounds(EDGE, toolbarY, TOOL * 2, TOOL);
        int addressX = navigation.right() + 6;
        addressPill = new Bounds(addressX, toolbarY, panelWidth - EDGE - addressX, TOOL);
        int addressRight = addressPill.right() - TOOL;
        back = addButton("back", EDGE, toolbarY, () -> navigateHistory(false));
        forward = addButton("forward", EDGE + TOOL, toolbarY, () -> navigateHistory(true));
        address = addRenderableWidget(new EditBox(uiFont, addressX + 22, toolbarY, addressRight - addressX - 25, TOOL, text("address")) {
            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                var colours = phone.theme().content();
                if (isFocused()) {
                    setTextColor(colours.text());
                    graphics.pose().pushPose();
                    graphics.pose().translate(0, ADDRESS_TEXT_Y, 0);
                    super.renderWidget(graphics, mouseX, mouseY, delta);
                    graphics.pose().popPose();
                } else {
                    drawAddress(graphics, colours.text(), colours.mutedText());
                }
            }
        });
        address.setBordered(false);
        address.setMaxLength(2048);
        setAddress(displayAddress(tab.surface.webState().url()));
        if (previousAddress != null) address.setValue(previousAddress);
        addressAction = addButton("reload", addressRight, toolbarY, this::reloadOrNavigate);
        addHomeButton();
        layoutPage(tab.surface.isFullscreen());
    }

    private void layoutPage(boolean expand) {
        fullscreen = expand;
        page = new Bounds(0, 0, panelWidth, expand ? panelHeight : addressPill.y() - 5);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        var point = point(mouseX, mouseY);
        paint(graphics, mark(point.x), mark(point.y), delta, !handheld);
        if (!handheld && phone.window().drawLauncher(graphics, width, height)) tab.canvas.draw(graphics, window);
    }

    void renderHeld(GuiGraphics graphics, boolean landscape) {
        if (expandedLayout || wide != landscape) {
            clearWidgets();
            configurePanel(landscape, false, null);
        }
        paint(graphics, -10000, -10000, 0, false);
    }

    float aspect() {
        return (float) panelWidth / panelHeight;
    }

    private void paint(GuiGraphics graphics, int mouseX, int mouseY, float delta, boolean expanded) {
        boolean expand = tab.surface.isFullscreen();
        if (fullscreen != expand) {
            if (expand) setFocused(null);
            layoutPage(expand);
        }
        int pixelWidth = panelWidth * HELD_CANVAS_SCALE;
        int pixelHeight = panelHeight * HELD_CANVAS_SCALE;
        int webWidth = wide ? 740 : 448;
        int webHeight = (int) Math.clamp(Math.round(webWidth * page.height() / (double) page.width()), 48, 1500);
        int deviceScale = 1;
        if (expanded) {
            double guiScale = minecraft.getWindow().getGuiScale();
            pixelWidth = Math.max(1, (int) Math.round(window.width() * guiScale));
            pixelHeight = Math.max(1, (int) Math.round(window.height() * guiScale));
            double pagePixels = pixelHeight * (double) page.height() / panelHeight;
            deviceScale = Math.clamp((int) Math.ceil(Math.max((double) pixelWidth / webWidth, pagePixels / webHeight)),
                    1, MAX_EXPANDED_SCALE);
        }
        tab.resize(webWidth, webHeight, deviceScale);
        syncAddress();
        tab.canvas.render(minecraft, graphics, panelWidth, panelHeight, pixelWidth, pixelHeight,
                target -> renderContents(target, mouseX, mouseY, delta));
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

        graphics.fill(0, 0, panelWidth, panelHeight, fullscreen ? 0xFF000000 : colours.background());
        boolean failed = tab.surface.failed() || state.error();
        if (!blank && !failed) {
            tab.surface.draw(graphics, page.x(), page.y(), page.width(), page.height());
        }
        if (blank || failed || !tab.surface.ready()) {
            var label = tab.surface.failed() ? text("unavailable") : state.error() ? text("error")
                    : state.loading() || !blank ? text("loading") : text("start");
            int centerY = page.height() / 2;
            BrowserChrome.chip(graphics, new Bounds(panelWidth / 2 - 21, centerY - 33, 42, 42), colours.card());
            BrowserChrome.icon(graphics, failed ? Icon.ALERT : Icon.GLOBE, panelWidth / 2 - 12, centerY - 24, 24, colours.text());
            drawCentered(graphics, label, centerY + 20, colours.text());
        }

        if (fullscreen) return;

        int divider = state.loading() ? phone.theme().primary().focus() : colours.subdued();
        graphics.fill(0, page.bottom(), panelWidth, page.bottom() + 1, divider);
        BrowserChrome.chip(graphics, navigation, colours.card());
        if (address.isFocused() || invalidAddress) {
            int outline = invalidAddress ? 0xFFE78376 : phone.theme().primary().focus();
            BrowserChrome.chip(graphics, addressPill, outline);
            BrowserChrome.chip(graphics, new Bounds(addressPill.x() + 1, addressPill.y() + 1,
                    addressPill.width() - 2, addressPill.height() - 2), colours.card());
        } else {
            BrowserChrome.chip(graphics, addressPill, colours.card());
        }
        BrowserChrome.icon(graphics, invalidAddress ? Icon.ALERT : Icon.GLOBE,
                addressPill.x() + 7, addressPill.y() + 6, 13, colours.mutedText());
        addressAction.setMessage(text(shouldNavigate() ? "go" : "reload"));
        addressAction.active = shouldNavigate() || !blank;
        super.render(graphics, mouseX, mouseY, delta);
        if (invalidAddress) {
            var label = text("invalid");
            int noticeWidth = Math.min(panelWidth - 12, uiFont.width(label) + 22);
            BrowserChrome.chip(graphics, new Bounds((panelWidth - noticeWidth) / 2, page.bottom() - 28, noticeWidth, 23), colours.card());
            drawCentered(graphics, label, page.bottom() - 22, colours.text());
        }
    }

    private Button addButton(String name, int x, int y, Runnable handler) {
        var button = new Button(x, y, TOOL, TOOL, text(name), ignored -> handler.run(), Supplier::get) {
            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                var theme = phone.theme();
                var colours = theme.content();
                boolean primary = this == addressAction && shouldNavigate();
                var bounds = new Bounds(getX() + 1, getY() + 1, TOOL - 2, TOOL - 2);
                if (isFocused()) BrowserChrome.chip(graphics, bounds, theme.primary().focus());
                if (primary || active && isHoveredOrFocused()) {
                    int fill = primary ? (isHovered() ? theme.primary().hover() : theme.primary().fill()) : colours.subdued();
                    BrowserChrome.chip(graphics, isFocused() ? new Bounds(bounds.x() + 1, bounds.y() + 1,
                            bounds.width() - 2, bounds.height() - 2) : bounds, fill);
                }
                var icon = this == back ? Icon.BACK : this == forward ? Icon.FORWARD : primary ? Icon.GO : Icon.RELOAD;
                int ink = !active ? colours.mutedText() & 0x66FFFFFF : primary ? theme.primary().text() : colours.text();
                BrowserChrome.icon(graphics, icon, getX() + 5, getY() + 5, 15, ink);
            }
        };
        return addRenderableWidget(button);
    }

    private void addHomeButton() {
        addRenderableWidget(new Button(panelWidth / 2 - 30, panelHeight - FOOTER, 60, FOOTER, text("close"),
                ignored -> leave(), Supplier::get) {
            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                var theme = phone.theme();
                int colour = isHoveredOrFocused() ? theme.primary().focus() : theme.content().mutedText();
                graphics.fill(panelWidth / 2 - 20, panelHeight - 7, panelWidth / 2 + 20, panelHeight - 5, colour);
            }
        });
    }

    private void drawAddress(GuiGraphics graphics, int foreground, int muted) {
        var value = address.getValue();
        String host = !shownAddress.isEmpty() && shownAddress.equals(value) ? URI.create(shownAddress).getHost() : null;
        String label = value.isEmpty() ? text("address").getString() : host == null ? value : host;
        int width = address.getWidth();
        if (uiFont.width(label) > width) label = uiFont.plainSubstrByWidth(label, width - uiFont.width("…")) + "…";
        graphics.drawString(uiFont, label, address.getX(), address.getY() + ADDRESS_TEXT_Y, value.isEmpty() ? muted : foreground, false);
    }

    private void drawCentered(GuiGraphics graphics, Component label, int y, int colour) {
        graphics.drawString(uiFont, label, (panelWidth - uiFont.width(label)) / 2, y, colour, false);
    }

    private boolean shouldNavigate() {
        return address.isFocused() || !address.getValue().equals(shownAddress);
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
        setAddress(url);
        focusPage();
    }

    private void reloadOrNavigate() {
        if (shouldNavigate()) {
            navigate();
        } else {
            invalidAddress = false;
            tab.surface.reload();
        }
    }

    private void navigateHistory(boolean forwards) {
        setAddress(shownAddress);
        invalidAddress = false;
        if (forwards) tab.surface.goForward();
        else tab.surface.goBack();
    }

    private void setAddress(String url) {
        shownAddress = url;
        address.setValue(url);
        address.setCursorPosition(0);
        address.setHighlightPos(0);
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
        }
    }

    private void syncAddress() {
        var state = tab.surface.webState();
        String current = displayAddress(state.url());
        if (!address.isFocused() && !state.loading() && !current.equals(shownAddress)) {
            setAddress(current);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean hidesHandsAndHud() { return !handheld; }
    @Override public PhoneHeldPointer heldPointer() { return handheld ? pointer : null; }
    @Override public boolean drawsHeldPanel() { return handheld; }
    @Override public ResourceLocation heldPanelTexture() { return tab.canvas.texture(); }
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
        setFocused(null);
        pointer.reset();
        tab.surface.focus(false);
        pagePressed = false;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        var position = point(x, y);
        if (!fullscreen && button == 0 && addressPill.contains(position.x, position.y) && position.x < addressAction.getX()
                && (!address.isFocused() || position.x < address.getX() || position.x >= address.getRight())) {
            boolean select = !address.isFocused();
            focusAddress();
            if (select) selectAddress();
            invalidAddress = false;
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
        if (fullscreen) return false;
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
        // The bundled JCEF uses wheel rotation × 3 as the signed CEF pixel delta.
        wheelRemainder += vertical * WHEEL_UNITS_PER_NOTCH;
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
            if ((modifiers & GLFW.GLFW_MOD_SHIFT) != 0 && tab.surface.isFullscreen()) {
                tab.surface.exitFullscreen();
            } else {
                onClose();
            }
            return true;
        }
        if (!fullscreen && key == GLFW.GLFW_KEY_L && (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0) {
            focusAddress();
            selectAddress();
            return true;
        }
        if (address.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            navigate();
            return true;
        }
        if (!pageFocused && !fullscreen) return super.keyPressed(key, scanCode, modifiers);
        BrowserInput.key(tab.surface, key, modifiers, true);
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (!pageFocused && !fullscreen) return super.keyReleased(key, scanCode, modifiers);
        BrowserInput.key(tab.surface, key, modifiers, false);
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (!pageFocused && !fullscreen) return super.charTyped(character, modifiers);
        tab.surface.key(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, character, BrowserInput.modifiers(modifiers));
        return true;
    }

    private void selectAddress() {
        address.setCursorPosition(address.getValue().length());
        address.setHighlightPos(0);
    }

    private void sendMouse(int action, Point pos, int button, int flags) {
        tab.surface.mouse(action, webX(pos), webY(pos), button, flags);
    }

    private int webX(Point pos) { return tab.webX((pos.x - page.x()) / page.width()); }
    private int webY(Point pos) { return tab.webY((pos.y - page.y()) / page.height()); }

    private Point point(double x, double y) {
        if (!handheld) {
            return new Point((x - window.x()) * panelWidth / window.width(), (y - window.y()) * panelHeight / window.height());
        }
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
