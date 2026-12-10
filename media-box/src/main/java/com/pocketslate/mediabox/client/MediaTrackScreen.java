package com.pocketslate.mediabox.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Supplier;

final class MediaTrackScreen extends Screen {
    record Option(Component label, boolean selected, Runnable choose) {}

    private final Screen parent;
    private final List<Option> options;
    private TrackList list;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;

    MediaTrackScreen(Screen parent, Component title, List<Option> options) {
        super(title);
        this.parent = parent;
        this.options = options;
    }

    @Override protected void init() {
        panelWidth = Math.min(256, width - 18);
        panelHeight = Math.min(height - 24, options.size() * 22 + 49);
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        list = addRenderableWidget(new TrackList());
        setInitialFocus(list);
        addRenderableWidget(new Button(panelX + panelWidth - 57, panelY + 7, 48, 20,
                Component.translatable("gui.back"), button -> onClose(), Supplier::get) {
            @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                graphics.fill(getX(), getY(), getRight(), getBottom(), isHoveredOrFocused() ? 0xFF3B4D45 : 0xFF263530);
                if (isFocused()) graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), 0xFFEDEEE3);
                graphics.drawString(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2,
                        getY() + 6, 0xFFEDEEE3, false);
            }
        });
    }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)
                && getFocused() == list && list.getSelected() != null) {
            select(list.getSelected().option);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x66000000);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xFF1C2823);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 2, 0xFFE8B674);
        graphics.drawString(font, title, panelX + 12, panelY + 13, 0xFFEDEEE3, false);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }

    private void select(Option option) {
        option.choose().run();
        onClose();
    }

    private final class TrackList extends ObjectSelectionList<TrackList.Row> {
        TrackList() {
            super(MediaTrackScreen.this.minecraft, panelWidth - 16, panelHeight - 42, panelY + 33, 22);
            setX(panelX + 8);
            for (var option : options) {
                var row = new Row(option);
                addEntry(row);
                if (option.selected()) setSelected(row);
            }
            if (getSelected() != null) ensureVisible(getSelected());
        }

        @Override public int getRowWidth() { return getWidth() - 13; }
        @Override protected int getScrollbarPosition() { return getRight() - 6; }
        @Override protected void renderListSeparators(GuiGraphics graphics) {}
        @Override protected void renderListBackground(GuiGraphics graphics) {}
        @Override protected void renderSelection(GuiGraphics graphics, int top, int width, int height,
                                                 int outlineColor, int backgroundColor) {}

        private final class Row extends ObjectSelectionList.Entry<Row> {
            private final Option option;

            Row(Option option) { this.option = option; }

            @Override public Component getNarration() { return option.label(); }

            @Override public boolean mouseClicked(double x, double y, int button) {
                if (button != 0) return false;
                select(option);
                return true;
            }

            @Override public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                                         int mouseX, int mouseY, boolean hovered, float delta) {
                graphics.fill(left, top, left + width, top + height, hovered ? 0xFF3B4D45 : 0xFF263530);
                if (TrackList.this.isFocused() && getSelected() == this) {
                    graphics.renderOutline(left, top, width, height, 0xFFEDEEE3);
                }
                int color = option.selected() ? 0xFFE8B674 : 0xFFEDEEE3;
                graphics.drawString(font, font.plainSubstrByWidth(option.label().getString(), width - 18),
                        left + 8, top + 5, color, false);
            }
        }
    }
}
