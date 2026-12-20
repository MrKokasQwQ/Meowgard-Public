package dev.meowguard.chat;

import dev.meowguard.core.Config;
import dev.meowguard.core.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import com.mojang.blaze3d.platform.InputConstants;

/** Command keybinds (NoFrills): press a key (optionally with Shift/Ctrl/Alt) to run a command. */
public final class CommandKeybinds {
    private CommandKeybinds() {}

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        Config.ChatCfg c = Config.get().chat;
        if (!c.commandKeybinds || mc.player == null || mc.gui.screen() instanceof ChatScreen) return;
        for (Config.CommandBind b : c.binds) {
            if (b.key < 0) continue;
            int mods = Keys.pressedMods(b.key);
            if (mods < 0 || !b.enabled || b.command.isBlank()) continue;
            if (mc.gui.screen() != null && !b.allowInGui) continue;
            if (!modifierOk(b.modifier, mods)) continue;
            String cmd = b.command.trim();
            if (cmd.startsWith("/")) mc.player.connection.sendCommand(cmd.substring(1));
            else mc.player.connection.sendChat(cmd);
        }
    }

    /** [mods] are the GLFW modifier bits held when the key went down. */
    private static boolean modifierOk(String m, int mods) {
        if (m == null) return true;
        boolean shift = (mods & InputConstants.MOD_SHIFT) != 0, ctrl = (mods & InputConstants.MOD_CONTROL) != 0, alt = (mods & InputConstants.MOD_ALT) != 0;
        return switch (m.toUpperCase()) {
            case "NONE" -> !shift && !ctrl && !alt;
            case "SHIFT" -> shift;
            case "CTRL", "CONTROL" -> ctrl;
            case "ALT" -> alt;
            default -> true;
        };
    }
}
