package dev.meowguard.core;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** All mod chat output. log() = status chatter (can be muted), reply() = answers to commands. */
public final class Chat {
    public static final String PREFIX = "§d[Meowguard] §7";
    private Chat() {}

    public static void log(Component message) { if (Config.get().misc.modMessages) send(message); }
    public static void log(String message) { log(Component.literal(message)); }
    public static void reply(Component message) { send(message); }
    public static void reply(String message) { send(Component.literal(message)); }
    public static void info(String message) { send(Component.literal(PREFIX + message)); }

    private static void send(Component message) {
        Minecraft client = Minecraft.getInstance();
        if (client.isSameThread()) {
            if (client.player != null) client.player.sendSystemMessage(message);
        } else {
            client.execute(() -> { if (client.player != null) client.player.sendSystemMessage(message); });
        }
    }

    /** Strips § colour codes. */
    public static String strip(String s) { return s == null ? "" : s.replaceAll("§.", ""); }
}
