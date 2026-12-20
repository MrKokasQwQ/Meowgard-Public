package dev.meowguard.chat;

import dev.meowguard.core.Chat;
import dev.meowguard.core.Config;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.regex.Pattern;

/** Hides spammy Hypixel messages. Empty for now: Kokito adds lines as he finds them. */
public final class ChatFilters {
    private ChatFilters() {}

    /** Messages hidden (matched on the plain text, colour codes removed). */
    private static final List<Pattern> HIDE = List.of();

    public static boolean allow(Component message) {
        if (!Config.get().chat.chatFilters || HIDE.isEmpty()) return true;
        String plain = Chat.strip(message.getString());
        for (Pattern p : HIDE) if (p.matcher(plain).find()) return false;
        return true;
    }
}
