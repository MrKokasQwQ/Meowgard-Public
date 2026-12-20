package dev.meowguard.chat;

import dev.meowguard.core.Config;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Discord-style emojis in chat, only on your screen: ":sob:" (and emoji characters like 😭) are drawn as the emoji.
 * Pictures: Twemoji by Twitter / jdecked, CC-BY 4.0.
 */
public final class Emoji {
    private Emoji() {}

    private static final Pattern CODE = Pattern.compile(":([a-z0-9_+\\-]{1,32}):");
    private static final FontDescription FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("meowguard", "emoji"));

    public static Component apply(Component message) {
        if (!Config.get().chat.emojis) return message;
        String all = message.getString();
        if (!has(all)) return message;
        MutableComponent out = Component.empty();
        message.visit((style, text) -> { add(out, style, text); return Optional.empty(); }, Style.EMPTY);
        return out;
    }

    private static boolean has(String s) {
        if (s.indexOf(':') >= 0 && CODE.matcher(s).find()) return true;
        for (int i = 0; i < s.length(); i++) if (Character.isSurrogate(s.charAt(i)) || (s.charAt(i) >= 0x2000 && s.charAt(i) < 0x2c00)) return true;
        return false;
    }

    private static void add(MutableComponent out, Style style, String text) {
        StringBuilder plain = new StringBuilder();
        Matcher m = CODE.matcher(text);
        int i = 0;
        while (i < text.length()) {
            if (text.charAt(i) == ':' && m.find(i) && m.start() == i && EmojiTable.NAMES.containsKey(m.group(1))) {
                flush(out, style, plain);
                glyph(out, style, EmojiTable.NAMES.get(m.group(1)));
                i = m.end();
                continue;
            }
            int cp = text.codePointAt(i);
            String g = EmojiTable.CODES.get(Integer.toHexString(cp));
            if (g != null) {
                flush(out, style, plain);
                glyph(out, style, g);
                i += Character.charCount(cp);
                if (i < text.length() && text.charAt(i) == '️') i++;   // the "show as emoji" mark
                continue;
            }
            plain.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        flush(out, style, plain);
    }

    private static void flush(MutableComponent out, Style style, StringBuilder plain) {
        if (plain.length() == 0) return;
        out.append(Component.literal(plain.toString()).withStyle(style));
        plain.setLength(0);
    }

    private static void glyph(MutableComponent out, Style style, String g) {
        out.append(Component.literal(g).withStyle(style.withFont(FONT).withColor(0xFFFFFF).withBold(false).withObfuscated(false)));
    }
}
