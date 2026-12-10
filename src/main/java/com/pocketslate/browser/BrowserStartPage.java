package com.pocketslate.browser;

import com.retroconsolemedia.api.client.PhoneAppWindow.Bounds;
import com.retroconsolemedia.api.client.PhoneTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.pocketslate.browser.BrowserChrome.Icon;
import static com.pocketslate.browser.BrowserModule.text;

final class BrowserStartPage {
    private static final int MARGIN = 9;
    private static final int GAP = 6;
    private static final int ROW = 24;
    private static final int FIRST_ROW = 54;
    private static final int TILE = 36;
    private static final int REMOVE = 22;

    private final Bounds area;
    private final Font font;
    private final Supplier<PhoneTheme> theme;
    private final BrowserApp.Tab tab;
    private final BrowserProfile profile;
    private final Consumer<String> open;
    private final Consumer<String> remove;
    private final float secondaryScale;
    private final int contentX;
    private final List<Row> rows = new ArrayList<>();
    private final Button settings;
    private final Tile latest;
    private final Tile shortcuts;
    private final Button bookmarksTab;
    private final Button historyTab;
    private final Button previous;
    private final Button next;
    private final Tile minimal;
    private final Tile library;
    private final Button done;
    private int offset;
    private boolean visible;
    private boolean preferenceError;

    BrowserStartPage(Bounds area, Font font, Supplier<PhoneTheme> theme, BrowserApp.Tab tab, BrowserProfile profile, boolean held,
                     Consumer<Button> add, Consumer<String> open, Consumer<String> remove) {
        this.area = area;
        this.font = font;
        this.theme = theme;
        this.tab = tab;
        this.profile = profile;
        this.open = open;
        this.remove = remove;
        secondaryScale = held ? .92f : .82f;
        int contentWidth = Math.min(360, area.width() - 2 * MARGIN);
        contentX = area.x() + (area.width() - contentWidth) / 2;
        boolean wide = area.width() >= 282;
        int pairWidth = Math.min(contentWidth, wide ? 294 : 196);
        int tileWidth = wide ? (pairWidth - GAP) / 2 : pairWidth;
        int pairX = area.x() + (area.width() - (wide ? tileWidth * 2 + GAP : tileWidth)) / 2;
        int pairY = area.y() + (area.height() - (wide ? TILE : TILE * 2 + GAP)) / 2 + 11;
        int tabWidth = (contentWidth - GAP) / 2;

        settings = iconButton(area.right() - MARGIN - 23, area.y() + 4, 23, 23,
                Icon.SETTINGS, text("settings"), () -> go(View.SETTINGS));
        latest = new Tile(pairX, pairY, tileWidth, TILE, Icon.GLOBE, () -> open.accept(profile.history().getFirst().url()));
        shortcuts = new Tile(wide ? pairX + tileWidth + GAP : pairX,
                wide ? pairY : pairY + TILE + GAP, tileWidth, TILE, Icon.BOOKMARKS, () -> {
            tab.startSection = Section.BOOKMARKS;
            go(View.LIBRARY);
        });
        shortcuts.labels(text("bookmarks"), text("saved_and_history"), "");
        latest.chevron = shortcuts.chevron = !held;
        bookmarksTab = textButton(contentX, area.y() + 28, tabWidth, 21, text("bookmarks"),
                () -> tab.startSection == Section.BOOKMARKS, () -> selectSection(Section.BOOKMARKS));
        historyTab = textButton(contentX + contentWidth - tabWidth, area.y() + 28, tabWidth, 21, text("history"),
                () -> tab.startSection == Section.HISTORY, () -> selectSection(Section.HISTORY));
        previous = iconButton(contentX + contentWidth - 44, area.bottom() - 20, 20, 18,
                Icon.BACK, text("previous_pages"), () -> scroll(-rows.size()));
        next = iconButton(contentX + contentWidth - 20, area.bottom() - 20, 20, 18,
                Icon.FORWARD, text("next_pages"), () -> scroll(rows.size()));
        int optionWidth = wide ? tabWidth : contentWidth;
        minimal = new Tile(contentX, area.y() + 45, optionWidth, TILE, null,
                () -> selectLayout(BrowserProfile.StartLayout.MINIMAL));
        minimal.labels(text("minimal"), text("minimal_description"), "");
        int libraryX = wide ? contentX + contentWidth - tabWidth : contentX;
        int libraryY = wide ? minimal.getY() : minimal.getY() + TILE + GAP;
        library = new Tile(libraryX, libraryY, optionWidth, TILE, null, () -> selectLayout(BrowserProfile.StartLayout.LIBRARY));
        library.labels(text("library"), text("library_description"), "");
        done = textButton(contentX, libraryY + TILE + 9, 64, 22, text("done"),
                () -> false, () -> go(View.HOME));

        for (var widget : List.of(settings, latest, shortcuts, bookmarksTab, historyTab, minimal, library, done)) {
            add.accept(widget);
        }
        int rowCount = Math.max(1, (area.height() - FIRST_ROW - 18) / (ROW + 3));
        for (int i = 0; i < rowCount; i++) {
            var row = new Row(contentX, area.y() + FIRST_ROW + i * (ROW + 3), contentWidth);
            rows.add(row);
            add.accept(row.tile);
            add.accept(row.delete);
        }
        add.accept(previous);
        add.accept(next);
        refresh();
    }

    boolean atHome() { return tab.startView == View.HOME; }

    boolean back() {
        if (atHome()) return false;
        goHome();
        return true;
    }

    void goHome() { go(View.HOME); }

    private void go(View view) {
        tab.startView = view;
        preferenceError = false;
        offset = 0;
        refresh();
    }

    private boolean showShelf() {
        return tab.startView == View.LIBRARY || atHome() && profile.startLayout() == BrowserProfile.StartLayout.LIBRARY;
    }

    private List<BrowserProfile.Page> entries() {
        return tab.startSection == Section.BOOKMARKS ? profile.bookmarks() : profile.history();
    }

    private void selectSection(Section section) {
        tab.startSection = section;
        offset = 0;
        refresh();
    }

    private void selectLayout(BrowserProfile.StartLayout layout) {
        preferenceError = !profile.setStartLayout(layout);
        if (!preferenceError && layout == BrowserProfile.StartLayout.LIBRARY) tab.startSection = Section.BOOKMARKS;
        refresh();
    }

    void setVisible(boolean visible) {
        this.visible = visible;
        refresh();
    }

    boolean scroll(int amount) {
        if (!visible || !showShelf()) return false;
        offset += amount;
        refresh();
        return true;
    }

    void refresh() {
        boolean home = visible && atHome();
        boolean shelf = visible && showShelf();
        boolean compact = home && !shelf;
        boolean choosing = visible && tab.startView == View.SETTINGS;
        var recent = profile.history().isEmpty() ? null : profile.history().getFirst();
        latest.labels(recent == null ? text("last_site") : Component.literal(recent.label()),
                text(recent == null ? "last_site_empty" : "last_site"), recent == null ? "" : monogram(recent.url()));
        show(settings, home);
        show(latest, compact);
        latest.active = compact && recent != null;
        show(shortcuts, compact);
        show(bookmarksTab, shelf);
        show(historyTab, shelf);
        show(minimal, choosing);
        show(library, choosing);
        show(done, choosing);
        minimal.selected = profile.startLayout() == BrowserProfile.StartLayout.MINIMAL;
        library.selected = !minimal.selected;
        var entries = entries();
        offset = Math.clamp(offset, 0, Math.max(0, entries.size() - rows.size()));
        previous.visible = next.visible = shelf && entries.size() > rows.size();
        previous.active = previous.visible && offset > 0;
        next.active = next.visible && offset + rows.size() < entries.size();
        for (int i = 0; i < rows.size(); i++) {
            int index = offset + i;
            rows.get(i).update(shelf && index < entries.size() ? entries.get(index) : null);
        }
    }

    void render(GuiGraphics graphics) {
        if (!visible) return;
        var colours = theme.get().content();
        var heading = switch (tab.startView) {
            case HOME -> text("start_heading");
            case LIBRARY -> text("library");
            case SETTINGS -> text("settings");
        };
        graphics.drawString(font, heading, area.x() + MARGIN, area.y() + 10, colours.text(), false);
        if (tab.startView == View.SETTINGS) {
            graphics.drawString(font, text("start_layout"), contentX, area.y() + 30, colours.mutedText(), false);
            if (preferenceError) graphics.drawString(font, text("settings_error"), done.getRight() + 7,
                    done.getY() + 6, colours.mutedText(), false);
        } else if (showShelf() && entries().isEmpty()) {
            graphics.drawString(font, text(tab.startSection == Section.BOOKMARKS ? "bookmark_hint" : "history_empty"),
                    contentX + 3, area.y() + FIRST_ROW + 4, colours.mutedText(), false);
        }
    }

    private static void show(Button button, boolean visible) {
        button.visible = button.active = visible;
    }

    private static String monogram(String url) {
        String host = BrowserAddress.host(url);
        if (host.startsWith("www.") && host.length() > 4) host = host.substring(4);
        return Character.toString(Character.toUpperCase(host.codePointAt(0)));
    }

    private void face(GuiGraphics graphics, Button button, boolean selected) {
        var current = theme.get();
        var colours = current.content();
        var bounds = new Bounds(button.getX(), button.getY(), button.getWidth(), button.getHeight());
        if (button.isFocused() && button.active) {
            BrowserChrome.chip(graphics, bounds, current.primary().focus());
            bounds = new Bounds(bounds.x() + 1, bounds.y() + 1, bounds.width() - 2, bounds.height() - 2);
        }
        int fill = selected || button.active && button.isHoveredOrFocused() ? colours.subdued() : colours.card();
        BrowserChrome.chip(graphics, bounds, fill);
    }

    private Button iconButton(int x, int y, int width, int height, Icon icon, Component label, Runnable action) {
        return new Button(x, y, width, height, label, ignored -> action.run(), Supplier::get) {
            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                face(graphics, this, false);
                int ink = theme.get().content().text();
                if (!active) ink &= 0x66FFFFFF;
                BrowserChrome.icon(graphics, icon, getX() + (getWidth() - 14) / 2,
                        getY() + (getHeight() - 14) / 2, 14, ink);
            }
        };
    }

    private Button textButton(int x, int y, int width, int height, Component label, Supplier<Boolean> selected, Runnable action) {
        return new Button(x, y, width, height, label, ignored -> action.run(), Supplier::get) {
            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                boolean chosen = selected.get();
                face(graphics, this, chosen);
                var colours = theme.get().content();
                graphics.drawString(font, label, getX() + (getWidth() - font.width(label)) / 2,
                        getY() + (getHeight() - font.lineHeight) / 2, chosen ? colours.text() : colours.mutedText(), false);
            }
        };
    }

    private final class Tile extends Button {
        private final Icon leading;
        private Component subtitle = Component.empty();
        private String badge = "";
        private boolean selected;
        private boolean chevron;

        Tile(int x, int y, int width, int height, Icon leading, Runnable action) {
            super(x, y, width, height, Component.empty(), ignored -> action.run(), Supplier::get);
            this.leading = leading;
            chevron = leading != null;
        }

        void labels(Component title, Component subtitle, String badge) {
            setMessage(title);
            this.subtitle = subtitle;
            this.badge = badge;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            face(graphics, this, selected);
            var current = theme.get();
            var colours = current.content();
            int middleY = getY() + getHeight() / 2;
            int labelX = getX() + 8;
            if (leading != null) {
                int size = getHeight() >= TILE ? 23 : 16;
                int badgeX = labelX;
                var badgeBounds = new Bounds(badgeX, middleY - size / 2, size, size);
                BrowserChrome.chip(graphics, badgeBounds, active ? current.primary().fill() : colours.subdued());
                int ink = active ? current.primary().text() : colours.mutedText();
                if (badge.isEmpty()) {
                    int iconSize = size >= 23 ? 15 : 12;
                    BrowserChrome.icon(graphics, leading, badgeX + (size - iconSize) / 2,
                            middleY - iconSize / 2, iconSize, ink);
                } else {
                    BrowserChrome.monogram(graphics, font, badge, badgeBounds, ink);
                }
                labelX += size + 6;
            }
            int labelWidth = getRight() - labelX - (chevron && active || selected ? 19 : 6);
            int labelY = middleY - font.lineHeight - 1;
            graphics.drawString(font, BrowserChrome.fit(font, getMessage().getString(), labelWidth),
                    labelX, labelY, active ? colours.text() : colours.mutedText(), false);
            graphics.pose().pushPose();
            graphics.pose().translate(labelX, labelY + font.lineHeight + 3, 0);
            graphics.pose().scale(secondaryScale, secondaryScale, 1);
            graphics.drawString(font, BrowserChrome.fit(font, subtitle.getString(), (int) (labelWidth / secondaryScale)),
                    0, 0, colours.mutedText(), false);
            graphics.pose().popPose();
            if (selected) BrowserChrome.icon(graphics, Icon.CHECK, getRight() - 17, middleY - 6, 12, current.primary().focus());
            else if (chevron && active) BrowserChrome.icon(graphics, Icon.FORWARD,
                    getRight() - 17, middleY - 6, 12, colours.mutedText());
        }
    }

    private final class Row {
        private final int width;
        private final Tile tile;
        private final Button delete;
        private BrowserProfile.Page entry;

        Row(int x, int y, int width) {
            this.width = width;
            tile = new Tile(x, y, width, ROW, Icon.GLOBE, () -> open.accept(entry.url()));
            delete = iconButton(x + width - REMOVE, y, REMOVE, ROW,
                    Icon.REMOVE, text("remove_bookmark"), () -> remove.accept(entry.url()));
        }

        void update(BrowserProfile.Page value) {
            entry = value;
            boolean showDelete = value != null && tab.startSection == Section.BOOKMARKS;
            show(tile, value != null);
            show(delete, showDelete);
            tile.setWidth(showDelete ? width - REMOVE - 3 : width);
            tile.chevron = !showDelete;
            if (value != null) {
                tile.labels(Component.literal(value.label()), Component.literal(BrowserAddress.host(value.url())), monogram(value.url()));
                delete.setMessage(text("remove_named_bookmark", tile.getMessage()));
            }
        }
    }

    enum View { HOME, LIBRARY, SETTINGS }
    enum Section { BOOKMARKS, HISTORY }
}
