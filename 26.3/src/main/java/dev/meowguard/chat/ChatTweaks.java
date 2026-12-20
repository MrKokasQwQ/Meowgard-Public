package dev.meowguard.chat;

import dev.meowguard.core.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat Patches-style chat (our own code): a much longer chat history that survives leaving a server, and
 * the same message twice in a row is folded into one with "(2x)" after it. Only changes what your chat
 * shows; nothing is sent.
 */
public final class ChatTweaks {
    private ChatTweaks() {}

    private static final Pattern COUNT = Pattern.compile(" \\((\\d+)x\\)$");

    /** In place of vanilla's 100 messages / lines / sent messages. */
    public static int limit(int vanilla) {
        Config.ChatCfg c = Config.get().chat;
        return c.bigChat ? Math.max(vanilla, c.chatLimit) : vanilla;
    }

    /** Leaving a server clears the chat (true); F3+D (false) still does. */
    public static boolean keep(boolean leaving) {
        return leaving && Config.get().chat.keepChat;
    }

    private static List<GuiMessage> ALL;
    private static List<GuiMessage.Line> LINES;

    /** A message was just hidden: blank lines that came in right before it (the last second) go too. */
    public static void dropRecentBlanks() {
        if (ALL == null) return;
        int now = net.minecraft.client.Minecraft.getInstance().gui.hud.getGuiTicks();
        while (!ALL.isEmpty()) {
            GuiMessage m = ALL.get(0);
            String s = ChatFormatting.stripFormatting(m.content().getString());
            if ((s != null && !s.isBlank()) || now - m.addedTime() > 20) break;
            removeLines(LINES, m);
            ALL.remove(0);
        }
    }

    /** An incoming message: if one of the last few says the same, that one goes and this one gets the count. */
    public static Component compact(Component incoming, List<GuiMessage> all, List<GuiMessage.Line> lines) {
        ALL = all;
        LINES = lines;
        Config.ChatCfg c = Config.get().chat;
        if (!c.compact || incoming == null || all.isEmpty()) return incoming;
        String text = incoming.getString();
        if (!worthCounting(text)) return incoming;   // blank lines and ▬▬▬ / ----- dividers stay as they are
        int look = Math.min(all.size(), Math.max(1, c.compactLookback));
        for (int i = 0; i < look; i++) {
            GuiMessage old = all.get(i);   // newest first
            String was = old.content().getString();
            int count = 1;
            Matcher m = COUNT.matcher(was);
            if (m.find()) {
                was = was.substring(0, m.start());
                try { count = Integer.parseInt(m.group(1)); } catch (NumberFormatException ignored) {}
            }
            if (!was.equals(text)) continue;
            removeLines(lines, old);
            all.remove(i);
            return incoming.copy().append(Component.literal(" (" + (count + 1) + "x)").withStyle(ChatFormatting.GRAY));
        }
        return incoming;
    }

    private static boolean worthCounting(String s) {
        s = ChatFormatting.stripFormatting(s);
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) if (Character.isLetterOrDigit(s.charAt(i))) return true;
        return false;
    }

    /** The old message's lines are near the start (newest first), so this stops as soon as they've passed. */
    private static void removeLines(List<GuiMessage.Line> lines, GuiMessage old) {
        int i = 0;
        while (i < lines.size() && lines.get(i).parent() != old) i++;
        while (i < lines.size() && lines.get(i).parent() == old) lines.remove(i);
    }
}
