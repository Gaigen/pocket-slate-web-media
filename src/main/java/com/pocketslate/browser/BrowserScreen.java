package com.pocketslate.browser;

import com.retroconsolemedia.api.client.PhoneAppContext;
import com.retroconsolemedia.api.client.PhoneAppView;
import com.retroconsolemedia.api.client.PhoneAppWindow.Bounds;
import com.retroconsolemedia.api.client.PhoneHandset;
import com.retroconsolemedia.api.client.PhoneOrientation;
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
import java.util.function.Supplier;

import static com.pocketslate.browser.BrowserChrome.Icon;
import static com.pocketslate.browser.BrowserModule.text;

final class BrowserScreen extends Screen implements PhoneAppView, PhoneAppView.Glass {
    private static final int TOOL = 25;
    private static final int BAR_ICON_WIDTH = 21;
    private static final int FOOTER = 14;
    private static final int EDGE = 8;
    private static final int WHEEL_UNITS_PER_NOTCH = 36;
    private static final int MAX_EXPANDED_SCALE = 4;
    private static final double FIT_WIDTH = 1280;
    private static final double FIT_HEIGHT = 720;
    private static final float HELD_CANVAS_SCALE = 1.25f;

    private final BrowserApp owner;
    private final BrowserApp.Tab tab;
    private final PhoneAppContext phone;
    private final boolean handheld;
    private final PhoneAppView.Pointer pointer;
    private Bounds window;
    private Bounds page;
    private Bounds navigation;
    private Bounds addressPill;
    private Bounds bookmarkPill;
    private Font uiFont;
    private Font expandedFont;
    private Font heldFont;
    private EditBox address;
    private Button back;
    private Button forward;
    private Button addressAction;
    private Button startButton;
    private Button bookmarkButton;
    private Button pageZoom;
    private BrowserAuthForm authForm;
    private BrowserStartPage startPage;
    private BrowserProfile profile;
    private int panelWidth;
    private int panelHeight;
    private boolean wide;
    private boolean expandedLayout;
    private boolean fullscreen;
    private String shownAddress;
    private boolean invalidAddress;
    private boolean bookmarkError;
    private boolean pageFocused;
    private boolean pagePressed;
    private double wheelRemainder;

    BrowserScreen(BrowserApp owner, BrowserApp.Tab tab, PhoneAppContext phone, boolean handheld) {
        super(text("title"));
        this.owner = owner;
        this.tab = tab;
        this.phone = phone;
        this.handheld = handheld;
        pointer = PhoneAppView.createPointer(tab::matches);
    }

    @Override
    protected void init() {
        var previousAddress = address != null && address.isFocused() ? address.getValue() : null;
        window = phone.window().glass(width, height);
        if (expandedFont == null) {
            expandedFont = BrowserChrome.font(font, false);
            heldFont = BrowserChrome.font(font, true);
        }
        configurePanel(phone.orientation() == PhoneOrientation.LANDSCAPE, !handheld, previousAddress);
        tab.view = this;
    }

    private void configurePanel(boolean wide, boolean expanded, String previousAddress) {
        clearAuthForm();
        this.wide = wide;
        expandedLayout = expanded;
        uiFont = expanded ? expandedFont : heldFont;
        if (expanded) {
            panelHeight = wide ? 198 : 402;
            panelWidth = Math.round((float) panelHeight * window.width() / window.height());
        } else {
            panelHeight = wide ? 176 : 324;
            panelWidth = wide ? 316 : 180;
        }
        boolean narrow = !expanded && !wide;
        int iconWidth = narrow ? 17 : BAR_ICON_WIDTH;
        int edge = narrow ? 5 : EDGE;
        int gap = narrow ? 4 : 6;
        int starWidth = narrow ? 21 : TOOL;
        int toolbarY = panelHeight - FOOTER - TOOL - 5;
        navigation = new Bounds(edge, toolbarY, iconWidth * 2, TOOL);
        int addressX = navigation.right() + gap;
        bookmarkPill = new Bounds(panelWidth - edge - starWidth, toolbarY, starWidth, TOOL);
        addressPill = new Bounds(addressX, toolbarY, bookmarkPill.x() - gap - addressX, TOOL);
        int addressRight = addressPill.right() - iconWidth;
        back = addTool("back", Icon.BACK, edge, toolbarY, iconWidth, () -> navigateHistory(false));
        forward = addTool("forward", Icon.FORWARD, edge + iconWidth, toolbarY, iconWidth, () -> navigateHistory(true));
        startButton = addTool("start_page", Icon.GLOBE, addressX, toolbarY, iconWidth, this::openStart);
        address = addRenderableWidget(new EditBox(uiFont, addressX + iconWidth + 1, toolbarY,
                addressRight - addressX - iconWidth - 3, TOOL, text("address")) {
            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                var colours = phone.theme().content();
                if (isFocused()) {
                    setTextColor(colours.text());
                    graphics.pose().pushPose();
                    graphics.pose().translate(0, addressTextOffset(), 0);
                    super.renderWidget(graphics, mouseX, mouseY, delta);
                    graphics.pose().popPose();
                } else {
                    drawAddress(graphics, colours.text(), colours.mutedText());
                }
            }
        });
        address.setBordered(false);
        address.setMaxLength(2048);
        String current = displayAddress(tab.surface.webState().url());
        setAddress(tab.startPage ? "" : tab.requestedAddress == null ? current : tab.requestedAddress);
        if (previousAddress != null) {
            address.setValue(previousAddress);
            focusAddress();
        }
        addressAction = addTool("reload", Icon.RELOAD, addressRight, toolbarY, iconWidth, this::reloadOrNavigate);
        bookmarkButton = addTool("save_bookmark", Icon.STAR, bookmarkPill.x(), toolbarY, starWidth, this::toggleBookmark);
        addPageZoomButton();
        addHomeButton();
        profile = owner.profile(minecraft);
        startPage = new BrowserStartPage(new Bounds(0, 0, panelWidth, toolbarY - 5), uiFont, phone::theme,
                tab, profile, !expanded, this::addRenderableWidget, this::navigateTo, this::changeBookmark);
        layoutPage(tab.surface.isFullscreen());
    }

    private void layoutPage(boolean expand) {
        fullscreen = expand;
        startPage.setVisible(tab.startPage && !expand);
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
        int pixelWidth = Math.round(panelWidth * HELD_CANVAS_SCALE);
        int pixelHeight = Math.round(panelHeight * HELD_CANVAS_SCALE);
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
        double fitZoom = Math.clamp(Math.min(webWidth / FIT_WIDTH, webHeight / FIT_HEIGHT), 0.25, 1);
        tab.surface.setWebZoom(tab.fitPage && !expand ? fitZoom : 1);
        syncAddress();
        syncAuthForm();
        tab.canvas.render(minecraft, graphics, panelWidth, panelHeight, pixelWidth, pixelHeight,
                target -> {
                    renderContents(target, mouseX, mouseY, delta);
                    if (authForm != null) authForm.render(target, panelWidth, panelHeight, mouseX, mouseY, delta);
                });
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // The phone chrome or the held glass already paints this screen's background.
    }

    private void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        var colours = phone.theme().content();
        var state = tab.surface.webState();
        boolean blank = "about:blank".equals(state.url());
        boolean home = tab.startPage && !fullscreen;
        boolean subpage = home && !startPage.atHome();
        back.active = subpage || !blank || state.canGoBack();
        back.setMessage(text(home && !subpage ? "return_to_page" : "back"));
        forward.active = !home && state.canGoForward();
        startButton.active = !home || subpage;
        bookmarkButton.active = !home && !blank && tab.requestedAddress == null && !state.loading() && !state.error();
        bookmarkButton.setMessage(text(saved() ? "remove_bookmark" : "save_bookmark"));

        graphics.fill(0, 0, panelWidth, panelHeight, fullscreen ? 0xFF000000 : colours.background());
        boolean failed = tab.surface.failed() || state.error();
        if (home) {
            startPage.render(graphics);
        } else if (!blank && !failed) {
            tab.surface.draw(graphics, page.x(), page.y(), page.width(), page.height());
        }
        if (!home && (blank || failed || !tab.surface.ready())) {
            var label = tab.surface.failed() ? text("unavailable") : state.error() ? text("error") : text("loading");
            int centerY = page.height() / 2;
            BrowserChrome.chip(graphics, new Bounds(panelWidth / 2 - 21, centerY - 33, 42, 42), colours.card());
            BrowserChrome.icon(graphics, failed ? Icon.ALERT : Icon.GLOBE, panelWidth / 2 - 12, centerY - 24, 24, colours.text());
            drawCentered(graphics, label, centerY + 20, colours.text());
        }

        pageZoom.visible = !fullscreen && !home && !blank && !failed && tab.surface.ready();
        if (fullscreen) return;

        int divider = !home && state.loading() ? phone.theme().primary().focus() : colours.subdued();
        graphics.fill(0, page.bottom(), panelWidth, page.bottom() + 1, divider);
        BrowserChrome.chip(graphics, navigation, colours.card());
        BrowserChrome.chip(graphics, bookmarkPill, colours.card());
        if (address.isFocused() || invalidAddress) {
            int outline = invalidAddress ? 0xFFE78376 : phone.theme().primary().focus();
            BrowserChrome.chip(graphics, addressPill, outline);
            BrowserChrome.chip(graphics, new Bounds(addressPill.x() + 1, addressPill.y() + 1,
                    addressPill.width() - 2, addressPill.height() - 2), colours.card());
        } else {
            BrowserChrome.chip(graphics, addressPill, colours.card());
        }
        addressAction.setMessage(text(shouldNavigate() ? "go" : "reload"));
        addressAction.active = meaningfulInput() || !home && !blank && !shouldNavigate();
        super.render(graphics, mouseX, mouseY, delta);
        if (invalidAddress || bookmarkError) {
            var label = text(invalidAddress ? "invalid" : "bookmark_error");
            int noticeWidth = Math.min(panelWidth - 12, uiFont.width(label) + 22);
            BrowserChrome.chip(graphics, new Bounds((panelWidth - noticeWidth) / 2, page.bottom() - 28, noticeWidth, 23), colours.card());
            drawCentered(graphics, label, page.bottom() - 22, colours.text());
        }
    }

    private Button addTool(String name, Icon icon, int x, int y, int width, Runnable handler) {
        var button = new Button(x, y, width, TOOL, text(name), ignored -> handler.run(), Supplier::get) {
            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                var theme = phone.theme();
                var colours = theme.content();
                boolean submit = this == addressAction && shouldNavigate();
                boolean primary = submit && active;
                boolean pointerHover = active && isHovered();
                boolean keyboardFocus = active && isFocused() && minecraft.getLastInputType().isKeyboard();
                boolean historyArrow = this == back || this == forward;
                if (primary || pointerHover && !historyArrow) {
                    int fill = primary ? (pointerHover ? theme.primary().hover() : theme.primary().fill()) : colours.subdued();
                    BrowserChrome.chip(graphics, new Bounds(getX() + 2, getY() + 2, getWidth() - 4, getHeight() - 4), fill);
                }
                boolean starred = this == bookmarkButton && saved();
                var glyph = submit ? Icon.GO : starred ? Icon.SAVED : icon;
                int ink = primary ? theme.primary().text() : starred ? theme.primary().focus() : colours.text();
                if (this == startButton && !pointerHover && !keyboardFocus) ink = colours.mutedText();
                else if (!active) ink = colours.mutedText() & 0x88FFFFFF;
                else if (historyArrow && !pointerHover && !keyboardFocus) ink = colours.mutedText();
                int size = getWidth() < BAR_ICON_WIDTH ? 13 : 15;
                BrowserChrome.icon(graphics, glyph, getX() + (getWidth() - size) / 2,
                        getY() + (getHeight() - size) / 2, size, ink);
                if (keyboardFocus) {
                    int center = getX() + getWidth() / 2;
                    graphics.fill(center - 3, getBottom() - 4, center + 3, getBottom() - 3, theme.primary().focus());
                }
            }
        };
        return addRenderableWidget(button);
    }

    private void addPageZoomButton() {
        int left = wide || expandedLayout ? EDGE : 5;
        var label = text("fit_page_label");
        int buttonWidth = uiFont.width(label) + 12;
        pageZoom = addRenderableWidget(new Button(left, panelHeight - FOOTER - 2, buttonWidth, FOOTER + 1,
                text("fit_page"), ignored -> tab.fitPage = !tab.fitPage, Supplier::get) {
            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                var theme = phone.theme();
                var colours = theme.content();
                var primary = theme.primary();
                setMessage(text(tab.fitPage ? "reset_page_zoom" : "fit_page"));
                boolean focused = isFocused() && minecraft.getLastInputType().isKeyboard();
                int fill = tab.fitPage ? primary.fill() : isHovered() ? colours.subdued() : colours.card();
                BrowserChrome.chip(graphics, new Bounds(getX(), getY(), getWidth(), getHeight()), fill);
                int ink = tab.fitPage ? primary.text() : colours.text();
                graphics.drawString(uiFont, label, getX() + 6, getY() + (getHeight() - uiFont.lineHeight) / 2, ink, false);
                if (focused) {
                    int center = getX() + getWidth() / 2;
                    graphics.fill(center - 3, getBottom() - 3, center + 3, getBottom() - 2, ink);
                }
            }
        });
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
        String label = value.isEmpty() ? text(!expandedLayout && !wide ? "address_short" : "address").getString()
                : shownAddress.equals(value) ? BrowserAddress.host(value) : value;
        graphics.drawString(uiFont, BrowserChrome.fit(uiFont, label, address.getWidth()), address.getX(),
                address.getY() + addressTextOffset(), value.isEmpty() ? muted : foreground, false);
    }

    private int addressTextOffset() {
        return (TOOL - uiFont.lineHeight) / 2 + (expandedLayout ? 1 : 0);
    }

    private void drawCentered(GuiGraphics graphics, Component label, int y, int colour) {
        graphics.drawString(uiFont, label, (panelWidth - uiFont.width(label)) / 2, y, colour, false);
    }

    private boolean shouldNavigate() {
        return tab.startPage || address.isFocused() || !address.getValue().equals(shownAddress);
    }

    private boolean meaningfulInput() {
        return !address.getValue().isBlank() && shouldNavigate();
    }

    private void navigate() {
        if (!address.getValue().isBlank()) navigateTo(BrowserAddress.resolve(address.getValue()));
    }

    private void navigateTo(String url) {
        String previous = displayAddress(tab.surface.webState().url());
        if (url == null || !tab.surface.navigate(url)) {
            invalidAddress = true;
            focusAddress();
            return;
        }
        tab.startPage = false;
        tab.requestedAddress = url;
        tab.navigationSource = previous;
        startPage.setVisible(false);
        invalidAddress = bookmarkError = false;
        setAddress(url);
        focusPage();
    }

    private void openStart() {
        tab.startPage = true;
        startPage.goHome();
        startPage.setVisible(true);
        invalidAddress = bookmarkError = false;
        setAddress("");
        pageFocused = false;
        tab.surface.focus(false);
        setFocused(null);
    }

    private boolean saved() {
        String current = displayAddress(tab.surface.webState().url());
        return !tab.startPage && !current.isEmpty() && profile.bookmarked(current);
    }

    private void toggleBookmark() {
        var state = tab.surface.webState();
        String url = displayAddress(state.url());
        if (!tab.startPage && !url.isEmpty() && tab.requestedAddress == null && !state.loading() && !state.error()) {
            changeBookmark(url);
        }
    }

    private void changeBookmark(String url) {
        bookmarkError = !profile.toggleBookmark(url, tab.surface.pageTitle());
        startPage.refresh();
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
        if (tab.startPage && (forwards || startPage.back())) return;
        var state = tab.surface.webState();
        String current = displayAddress(state.url());
        boolean wasStart = tab.startPage;
        if (forwards && !state.canGoForward() || !forwards && wasStart && current.isEmpty()) return;
        if (!forwards && !wasStart && !state.canGoBack()) {
            openStart();
            return;
        }
        tab.startPage = false;
        tab.requestedAddress = null;
        startPage.setVisible(false);
        setAddress(current);
        invalidAddress = bookmarkError = false;
        if (forwards) tab.surface.goForward();
        else if (!wasStart) tab.surface.goBack();
        focusPage();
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
                || handheld && !PhoneHandset.canInteractInHand(minecraft)) {
            onClose();
        }
    }

    private void syncAuthForm() {
        var challenge = minecraft.screen == this ? tab.surface.httpAuthChallenge() : null;
        if (authForm != null && authForm.challenge == challenge) return;
        clearAuthForm();
        if (challenge == null) return;
        if (pagePressed) {
            sendMouse(MouseEvent.MOUSE_RELEASED, new Point(-1, -1), MouseEvent.BUTTON1, 0);
            pagePressed = false;
        }
        pageFocused = false;
        tab.surface.focus(false);
        setFocused(null);
        authForm = new BrowserAuthForm(challenge, panelWidth, panelHeight, uiFont, phone::theme,
                (username, password) -> tab.surface.answerHttpAuth(challenge, username, password),
                () -> tab.surface.cancelHttpAuth(challenge));
    }

    private void clearAuthForm() {
        if (authForm == null) return;
        authForm.clear();
        authForm = null;
    }

    private void syncAddress() {
        var state = tab.surface.webState();
        String current = displayAddress(state.url());
        if (tab.requestedAddress != null) {
            if (state.loading()) {
                tab.navigationSource = null;
                return;
            }
            if (current.equals(tab.navigationSource) && !current.equals(tab.requestedAddress)) return;
            tab.requestedAddress = null;
        }
        if (!tab.startPage && !address.isFocused() && !state.loading() && !current.equals(shownAddress)) {
            if (current.isEmpty()) openStart();
            else setAddress(current);
        }
        if (tab.startPage || current.isEmpty() || state.loading() || state.error() || tab.surface.failed()) return;
        String title = tab.surface.pageTitle();
        if (!current.equals(tab.lastVisit) || tab.waitingForVisitTitle && !title.isBlank()) {
            tab.lastVisit = current;
            tab.waitingForVisitTitle = title.isBlank();
            profile.visit(current, title);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean hidesHandsAndHud() { return !handheld; }
    @Override public PhoneAppView.Pointer heldPointer() { return handheld ? pointer : null; }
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
        var next = tab.returnToApp == null ? phone.home() : tab.returnToApp.apply(phone.withHandheld(false));
        minecraft.setScreen(next);
    }

    @Override
    public void removed() {
        var challenge = tab.surface.httpAuthChallenge();
        if (challenge != null) tab.surface.cancelHttpAuth(challenge);
        clearAuthForm();
        if (pagePressed) sendMouse(MouseEvent.MOUSE_RELEASED, new Point(-1, -1), MouseEvent.BUTTON1, 0);
        setFocused(null);
        pointer.reset();
        tab.surface.focus(false);
        pagePressed = false;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        var position = point(x, y);
        if (authForm != null) {
            authForm.mouseClicked(position.x, position.y, button);
            return true;
        }
        if (!fullscreen && button == 0 && addressPill.contains(position.x, position.y)
                && position.x >= startButton.getRight() && position.x < addressAction.getX()
                && (!address.isFocused() || position.x < address.getX() || position.x >= address.getRight())) {
            boolean select = !address.isFocused();
            focusAddress();
            if (select) selectAddress();
            invalidAddress = false;
            return true;
        }
        if (!tab.startPage && page.contains(position.x, position.y) && tab.surface.ready()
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
        if (authForm != null) {
            authForm.mouseReleased(position.x, position.y, button);
            return true;
        }
        if (button != 0 || !pagePressed) return super.mouseReleased(position.x, position.y, button);
        pagePressed = false;
        sendMouse(MouseEvent.MOUSE_RELEASED, position, MouseEvent.BUTTON1, 0);
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (authForm != null) return;
        var position = point(x, y);
        if (!tab.startPage && page.contains(position.x, position.y)) sendMouse(MouseEvent.MOUSE_MOVED, position, MouseEvent.NOBUTTON, 0);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        var position = point(x, y);
        if (authForm != null) {
            authForm.mouseDragged(position.x, position.y, button, dx, dy);
            return true;
        }
        if (button != 0 || !pagePressed) return super.mouseDragged(position.x, position.y, button, dx, dy);
        sendMouse(MouseEvent.MOUSE_DRAGGED, position, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (authForm != null) return true;
        var pos = point(x, y);
        if (!page.contains(pos.x, pos.y) || vertical == 0) return false;
        if (tab.startPage) return startPage.scroll(vertical > 0 ? -1 : 1);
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
        if (authForm != null) return authForm.keyPressed(key, scanCode, modifiers);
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
        if (!fullscreen && (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0) {
            if (key == GLFW.GLFW_KEY_R && !tab.startPage) {
                tab.surface.reload();
                return true;
            }
            if (key == GLFW.GLFW_KEY_D && !tab.startPage) {
                toggleBookmark();
                return true;
            }
        }
        if (!fullscreen && (modifiers & GLFW.GLFW_MOD_ALT) != 0
                && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            navigateHistory(key == GLFW.GLFW_KEY_RIGHT);
            return true;
        }
        if (tab.startPage && (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)) {
            return startPage.scroll(key == GLFW.GLFW_KEY_PAGE_UP ? -4 : 4);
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
        if (authForm != null) return true;
        if (!pageFocused && !fullscreen) return super.keyReleased(key, scanCode, modifiers);
        BrowserInput.key(tab.surface, key, modifiers, false);
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (authForm != null) {
            authForm.charTyped(character, modifiers);
            return true;
        }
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
