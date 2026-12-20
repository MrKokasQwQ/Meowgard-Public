package dev.meowguard.core;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;


import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The mod's keybinds live in its own settings (not Minecraft's Controls). Presses are recorded as they
 * happen (see KeyboardHandlerMixin / MouseHandlerMixin), so even a tap shorter than a tick is caught,
 * and they are handed out once on the next client tick.
 */
public final class Keys {
    /** code -> GLFW modifier bits, for presses made while no screen was open. */
    private static final Map<Integer, Integer> tappedInGame = new HashMap<>();
    /** code -> GLFW modifier bits, for every press (screens included). */
    private static final Map<Integer, Integer> tappedAny = new HashMap<>();

    private Keys() {}

    /** Called by the input mixins on the render thread when a key or mouse button goes down. */
    public static void onPress(int code, int mods, boolean screenOpen) {
        if (code < 0) return;
        tappedAny.put(code, mods);
        if (!screenOpen) tappedInGame.put(code, mods);
    }

    /** Called once at the very end of each client tick. */
    public static void endTick() {
        tappedInGame.clear();
        tappedAny.clear();
    }

    /** One of the mod's own keybinds was pressed in game (no menu open) since the last tick. */
    public static boolean edge(String id, int code) {
        return code >= 0 && tappedInGame.containsKey(code);
    }

    /** Modifier bits of a press of [code] since the last tick (menus included), or -1 if it wasn't pressed. */
    public static int pressedMods(int code) {
        Integer m = code < 0 ? null : tappedAny.get(code);
        return m == null ? -1 : m;
    }

    /** Above every keyboard key code (SDL scancodes are below 512); mouse buttons are stored as KEY_LAST + 1 + button. */
    public static final int KEY_LAST = 511;

    private static boolean mouseDown(Minecraft mc, int b) {
        return b == InputConstants.MOUSE_BUTTON_LEFT ? mc.mouseHandler.isLeftPressed() : b == InputConstants.MOUSE_BUTTON_RIGHT ? mc.mouseHandler.isRightPressed()
            : b == InputConstants.MOUSE_BUTTON_MIDDLE && mc.mouseHandler.isMiddlePressed();
    }

    /** A keyboard key or mouse button is held. Mouse buttons are stored as GLFW_KEY_LAST + 1 + button. */
    public static boolean isDown(int code) {
        Minecraft mc = Minecraft.getInstance();
        if (code < 0) return false;
        if (code > dev.meowguard.core.Keys.KEY_LAST) return mouseDown(mc, code - KEY_LAST - 1);
        return InputConstants.isKeyDown(code);
    }

    public static boolean ctrl() { return isDown(InputConstants.KEY_LCONTROL) || isDown(InputConstants.KEY_RCONTROL); }
    public static boolean shift() { return isDown(InputConstants.KEY_LSHIFT) || isDown(InputConstants.KEY_RSHIFT); }
    public static boolean alt() { return isDown(InputConstants.KEY_LALT) || isDown(InputConstants.KEY_RALT); }

    /**
     * A combination written like "CTRL+RIGHT_CLICK", "SHIFT+F6", "MOUSE_5" was pressed in game since the
     * last tick: the last part went down while every listed modifier was held.
     */
    public static boolean comboPressed(String combo) {
        if (combo == null || combo.isBlank() || combo.equalsIgnoreCase("NONE")) return false;
        boolean ctrl = false, shift = false, alt = false;
        int main = -1;
        for (String part : combo.toUpperCase(Locale.ROOT).split("\\+")) {
            switch (part.trim()) {
                case "CTRL", "CONTROL" -> ctrl = true;
                case "SHIFT" -> shift = true;
                case "ALT" -> alt = true;
                default -> main = code(part.trim());
            }
        }
        Integer mods = main < 0 ? null : tappedInGame.get(main);
        if (mods == null) return false;
        return (!ctrl || (mods & InputConstants.MOD_CONTROL) != 0)
            && (!shift || (mods & InputConstants.MOD_SHIFT) != 0)
            && (!alt || (mods & InputConstants.MOD_ALT) != 0);
    }

    /** Name -> code. Accepts LEFT_CLICK, RIGHT_CLICK, MIDDLE_CLICK, MOUSE_4..8, F1..F12, letters, digits, GLFW names. */
    public static int code(String name) {
        String n = name.toUpperCase(Locale.ROOT).replace(' ', '_');
        int mouseBase = dev.meowguard.core.Keys.KEY_LAST + 1;
        switch (n) {
            case "LEFT_CLICK", "MOUSE_1": return mouseBase + InputConstants.MOUSE_BUTTON_LEFT;
            case "RIGHT_CLICK", "MOUSE_2": return mouseBase + InputConstants.MOUSE_BUTTON_RIGHT;
            case "MIDDLE_CLICK", "MOUSE_3": return mouseBase + InputConstants.MOUSE_BUTTON_MIDDLE;
            default: break;
        }
        if (n.startsWith("MOUSE_")) {
            try { return mouseBase + Integer.parseInt(n.substring(6)); } catch (NumberFormatException ignored) {}
        }
        if (n.length() == 1) {
            char c = n.charAt(0);
            if (c >= 'A' && c <= 'Z') return InputConstants.KEY_A + (c - 'A');
            if (c >= '0' && c <= '9') return c == '0' ? InputConstants.KEY_0 : InputConstants.KEY_0 - 9 + (c - '1');
        }
        if (n.matches("F([1-9]|1[0-2])")) return InputConstants.KEY_F1 + Integer.parseInt(n.substring(1)) - 1;
        try {
            return InputConstants.getKey("key.keyboard." + n.toLowerCase(Locale.ROOT).replace('_', '.')).getValue();
        } catch (Exception e) {
            return -1;
        }
    }

    /** Code -> short readable name. */
    public static String name(int code) {
        if (code < 0) return "NONE";
        if (code > dev.meowguard.core.Keys.KEY_LAST) {
            int b = code - dev.meowguard.core.Keys.KEY_LAST - 1;
            return switch (b) { case InputConstants.MOUSE_BUTTON_LEFT -> "LEFT_CLICK"; case InputConstants.MOUSE_BUTTON_RIGHT -> "RIGHT_CLICK"; case InputConstants.MOUSE_BUTTON_MIDDLE -> "MIDDLE_CLICK"; default -> "MOUSE_" + b; };
        }
        return InputConstants.Type.KEYBOARD.getOrCreate(code).getDisplayName().getString().toUpperCase(Locale.ROOT);
    }
}
