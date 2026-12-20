package dev.meowguard.core;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Turns colour-coded text into a styled Component. Understands everything Birdflop's RGB
 * generator outputs, plus the classic codes:
 * <ul>
 *   <li>&amp;a, &amp;l, §6 ... (vanilla colours and formats, &amp;r resets)</li>
 *   <li>&amp;#RRGGBB and #RRGGBB right after &amp; (Birdflop "&amp;#")</li>
 *   <li>&lt;#RRGGBB&gt; (Birdflop MiniMessage-ish)</li>
 *   <li>{#RRGGBB} and [#RRGGBB]</li>
 *   <li>&amp;x&amp;R&amp;R&amp;G&amp;G&amp;B&amp;B (Spigot/Bukkit style)</li>
 * </ul>
 */
public final class Hex {
    private Hex() {}

    public static MutableComponent parse(String text) {
        MutableComponent out = Component.empty();
        if (text == null || text.isEmpty()) return out;
        Style style = Style.EMPTY;
        StringBuilder run = new StringBuilder();
        int i = 0, n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            Integer rgb = null;
            int skip = 0;
            // &x&R&R&G&G&B&B
            if ((c == '&' || c == '§') && i + 14 <= n && (text.charAt(i + 1) == 'x' || text.charAt(i + 1) == 'X')) {
                StringBuilder hx = new StringBuilder();
                boolean ok = true;
                for (int k = 0; ok && k < 6; k++) {
                    char amp = text.charAt(i + 2 + k * 2), d = text.charAt(i + 3 + k * 2);
                    if ((amp != '&' && amp != '§') || Character.digit(d, 16) < 0) ok = false; else hx.append(d);
                }
                if (ok) { rgb = Integer.parseInt(hx.toString(), 16); skip = 14; }
            }
            // &#RRGGBB
            if (rgb == null && c == '&' && i + 8 <= n && text.charAt(i + 1) == '#' && isHex(text, i + 2)) { rgb = Integer.parseInt(text.substring(i + 2, i + 8), 16); skip = 8; }
            // <#RRGGBB>  {#RRGGBB}  [#RRGGBB]
            if (rgb == null && (c == '<' || c == '{' || c == '[') && i + 9 <= n && text.charAt(i + 1) == '#' && isHex(text, i + 2)) {
                char close = c == '<' ? '>' : c == '{' ? '}' : ']';
                if (text.charAt(i + 8) == close) { rgb = Integer.parseInt(text.substring(i + 2, i + 8), 16); skip = 9; }
            }
            if (rgb != null) {
                flush(out, run, style);
                style = Style.EMPTY.withColor(TextColor.fromRgb(rgb));
                i += skip;
                continue;
            }
            // &a / §a
            if ((c == '&' || c == '§') && i + 1 < n) {
                ChatFormatting f = ChatFormatting.getByCode(Character.toLowerCase(text.charAt(i + 1)));
                if (f != null) {
                    flush(out, run, style);
                    if (f == ChatFormatting.RESET) style = Style.EMPTY;
                    else if (net.minecraft.network.chat.TextColor.fromLegacyFormat(f) != null) style = Style.EMPTY.withColor(f);
                    else style = style.applyFormat(f);
                    i += 2;
                    continue;
                }
            }
            run.append(c);
            i++;
        }
        flush(out, run, style);
        return out;
    }

    private static boolean isHex(String s, int from) {
        if (from + 6 > s.length()) return false;
        for (int k = 0; k < 6; k++) if (Character.digit(s.charAt(from + k), 16) < 0) return false;
        return true;
    }

    private static void flush(MutableComponent out, StringBuilder run, Style style) {
        if (run.length() == 0) return;
        out.append(Component.literal(run.toString()).setStyle(style));
        run.setLength(0);
    }

    /** True if the text uses any colour code at all (so it is worth parsing). */
    public static boolean hasCodes(String s) {
        return s != null && (s.indexOf('&') >= 0 || s.indexOf('§') >= 0 || s.contains("<#") || s.contains("{#") || s.contains("[#"));
    }
}
