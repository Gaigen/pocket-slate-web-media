package com.pocketslate.browser;

import com.retroconsoleweb.BrowserSurface;
import org.lwjgl.glfw.GLFW;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

final class BrowserInput {
    private BrowserInput() {}

    static void key(BrowserSurface surface, int key, int mods, boolean down) {
        var navigation = switch (key) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> "Enter";
            case GLFW.GLFW_KEY_TAB -> "Tab";
            case GLFW.GLFW_KEY_BACKSPACE -> "Backspace";
            case GLFW.GLFW_KEY_DELETE -> "Delete";
            case GLFW.GLFW_KEY_HOME -> "Home";
            case GLFW.GLFW_KEY_END -> "End";
            case GLFW.GLFW_KEY_PAGE_UP -> "PageUp";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PageDown";
            case GLFW.GLFW_KEY_LEFT -> "ArrowLeft";
            case GLFW.GLFW_KEY_UP -> "ArrowUp";
            case GLFW.GLFW_KEY_RIGHT -> "ArrowRight";
            case GLFW.GLFW_KEY_DOWN -> "ArrowDown";
            default -> null;
        };

        if (navigation != null) {
            int code = switch (key) {
                case GLFW.GLFW_KEY_DELETE -> 0x2e;
                case GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_ENTER -> 0x0d;
                case GLFW.GLFW_KEY_TAB -> KeyEvent.VK_TAB;
                case GLFW.GLFW_KEY_BACKSPACE -> KeyEvent.VK_BACK_SPACE;
                case GLFW.GLFW_KEY_HOME -> KeyEvent.VK_HOME;
                case GLFW.GLFW_KEY_END -> KeyEvent.VK_END;
                case GLFW.GLFW_KEY_PAGE_UP -> KeyEvent.VK_PAGE_UP;
                case GLFW.GLFW_KEY_PAGE_DOWN -> KeyEvent.VK_PAGE_DOWN;
                case GLFW.GLFW_KEY_LEFT -> KeyEvent.VK_LEFT;
                case GLFW.GLFW_KEY_UP -> KeyEvent.VK_UP;
                case GLFW.GLFW_KEY_RIGHT -> KeyEvent.VK_RIGHT;
                default -> KeyEvent.VK_DOWN;
            };
            surface.navigationKey(navigation, code, modifiers(mods), down);
            return;
        }

        int code = switch (key) {
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> KeyEvent.VK_SHIFT;
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> KeyEvent.VK_CONTROL;
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> KeyEvent.VK_ALT;
            default -> key >= 32 && key <= 96 ? key : KeyEvent.VK_UNDEFINED;
        };
        surface.key(down ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, modifiers(mods));
    }

    static int modifiers(int mods) {
        int value = 0;
        if ((mods & GLFW.GLFW_MOD_SHIFT) != 0) value |= InputEvent.SHIFT_DOWN_MASK;
        if ((mods & GLFW.GLFW_MOD_CONTROL) != 0) value |= InputEvent.CTRL_DOWN_MASK;
        if ((mods & GLFW.GLFW_MOD_ALT) != 0) value |= InputEvent.ALT_DOWN_MASK;
        if ((mods & GLFW.GLFW_MOD_SUPER) != 0) value |= InputEvent.META_DOWN_MASK;
        return value;
    }
}
