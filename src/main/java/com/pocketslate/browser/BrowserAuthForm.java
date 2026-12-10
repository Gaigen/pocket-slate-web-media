package com.pocketslate.browser;

import com.retroconsolemedia.api.client.PhoneAppWindow.Bounds;
import com.retroconsolemedia.api.client.PhoneTheme;
import com.retroconsoleweb.BrowserSurface.HttpAuthChallenge;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import static com.pocketslate.browser.BrowserModule.text;

final class BrowserAuthForm extends AbstractContainerEventHandler {
    private static final int HEIGHT = 136;

    final HttpAuthChallenge challenge;
    private final Bounds dialog;
    private final Font font;
    private final Supplier<PhoneTheme> theme;
    private final EditBox username;
    private final EditBox password;
    private final List<AbstractWidget> controls;
    private final Runnable cancel;
    private final BiConsumer<String, String> submit;

    BrowserAuthForm(HttpAuthChallenge challenge, int width, int height, Font font, Supplier<PhoneTheme> theme,
                    BiConsumer<String, String> submit, Runnable cancel) {
        this.challenge = challenge;
        this.font = font;
        this.theme = theme;
        this.submit = submit;
        this.cancel = cancel;
        int dialogWidth = Math.min(244, width - 16);
        dialog = new Bounds((width - dialogWidth) / 2, (height - HEIGHT) / 2, dialogWidth, HEIGHT);
        int x = dialog.x() + 10, y = dialog.y(), fieldWidth = dialog.width() - 20;
        username = new AuthEditBox(font, x + 5, y + 50, fieldWidth - 10, text("auth_username"));
        password = new AuthEditBox(font, x + 5, y + 85, fieldWidth - 10, text("auth_password")) {
            @Override
            public boolean keyPressed(int key, int scanCode, int modifiers) {
                if ((modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0
                        && (key == GLFW.GLFW_KEY_C || key == GLFW.GLFW_KEY_X)) return true;
                return super.keyPressed(key, scanCode, modifiers);
            }

            @Override
            public String getHighlighted() {
                return "";
            }

            @Override
            protected MutableComponent createNarrationMessage() {
                return text("auth_password").copy();
            }
        };
        password.setFormatter((value, offset) -> FormattedCharSequence.forward("•".repeat(value.length()), Style.EMPTY));
        int actionWidth = (fieldWidth - 6) / 2;
        controls = List.of(username, password, action("auth_cancel", x, y + 109, actionWidth, false, this::cancel),
                action("auth_sign_in", x + fieldWidth - actionWidth, y + 109, actionWidth, true, this::submit));
        setFocused(username);
    }

    private Button action(String name, int x, int y, int width, boolean primary, Runnable handler) {
        return new Button(x, y, width, 19, text(name), ignored -> handler.run(), Supplier::get) {
            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
                var palette = theme.get();
                var colors = palette.content();
                var accent = palette.primary();
                int fill = primary ? (isHovered() ? accent.hover() : accent.fill())
                        : (isHovered() ? colors.background() : colors.subdued());
                Bounds bounds = new Bounds(getX(), getY(), getWidth(), getHeight());
                BrowserChrome.chip(graphics, bounds, isFocused() ? accent.focus() : fill);
                if (isFocused()) {
                    BrowserChrome.chip(graphics, new Bounds(getX() + 1, getY() + 1, getWidth() - 2, getHeight() - 2), fill);
                }
                graphics.drawString(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2,
                        getY() + 5, primary ? accent.text() : colors.text(), false);
            }
        };
    }

    void render(GuiGraphics graphics, int width, int height, int mouseX, int mouseY, float delta) {
        var palette = theme.get();
        var colors = palette.content();
        int x = dialog.x() + 10, y = dialog.y();
        graphics.fill(0, 0, width, height, 0xA0000000);
        BrowserChrome.chip(graphics, dialog, colors.card());
        graphics.drawString(font, text("auth_title"), x, y + 8, colors.text(), false);
        graphics.drawString(font, BrowserChrome.fit(font, challenge.origin(), dialog.width() - 20),
                x, y + 22, colors.mutedText(), false);
        drawField(graphics, username, x, y + 38, palette);
        drawField(graphics, password, x, y + 73, palette);
        for (var widget : controls) widget.render(graphics, mouseX, mouseY, delta);
    }

    private void drawField(GuiGraphics graphics, EditBox field, int x, int labelY, PhoneTheme palette) {
        var colors = palette.content();
        graphics.drawString(font, field.getMessage(), x, labelY, colors.text(), false);
        field.setTextColor(colors.text());
        var bounds = new Bounds(x, field.getY(), dialog.width() - 20, field.getHeight());
        BrowserChrome.chip(graphics, bounds, field.isFocused() ? palette.primary().focus() : colors.subdued());
        if (field.isFocused()) {
            BrowserChrome.chip(graphics, new Bounds(x + 1, bounds.y() + 1, bounds.width() - 2, bounds.height() - 2), colors.subdued());
        }
    }

    private static class AuthEditBox extends EditBox {
        private final int textOffset;

        AuthEditBox(Font font, int x, int y, int width, Component label) {
            super(font, x, y, width, 18, label);
            textOffset = (getHeight() - font.lineHeight) / 2 + 1;
            setBordered(false);
            setMaxLength(1024);
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, textOffset, 0);
            super.renderWidget(graphics, mouseX, mouseY, delta);
            graphics.pose().popPose();
        }
    }

    @Override public List<AbstractWidget> children() { return controls; }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            cancel();
        } else if (key == GLFW.GLFW_KEY_TAB) {
            int direction = (modifiers & GLFW.GLFW_MOD_SHIFT) == 0 ? 1 : -1;
            setFocused(controls.get(Math.floorMod(controls.indexOf(getFocused()) + direction, controls.size())));
        } else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && getFocused() instanceof EditBox) {
            submit();
        } else {
            super.keyPressed(key, scanCode, modifiers);
        }
        return true;
    }

    void clear() {
        username.setValue("");
        password.setValue("");
        setFocused(null);
    }

    private void submit() {
        submit.accept(username.getValue(), password.getValue());
        clear();
    }

    private void cancel() {
        cancel.run();
        clear();
    }
}
