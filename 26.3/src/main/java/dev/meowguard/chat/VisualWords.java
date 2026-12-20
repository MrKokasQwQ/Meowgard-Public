package dev.meowguard.chat;

import dev.meowguard.core.Config;
import dev.meowguard.core.Hex;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Visual words (SkyHanni's "Modify Visual Words", with Birdflop hex colours): every piece of
 * text drawn on your screen has your phrases swapped for the replacement, e.g. your name for
 * "&#ff66cc:3c". Only changes what your client draws. Fast path: text without any of the
 * phrases is passed through untouched.
 */
public final class VisualWords {
    private record Glyph(int cp, Style style) {}
    private static List<Config.WordRule> cachedRules = null;
    private static List<List<Glyph>> cachedReplacements = List.of();
    private static List<int[]> cachedPhrases = List.of();
    private static int cachedHash = 0;

    /** True while the words menu is open, so you see what you typed there. */
    public static volatile boolean paused = false;

    private VisualWords() {}

    private static List<Config.WordRule> rules() {
        Config.ChatCfg c = Config.get().chat;
        if (paused || !c.visualWords || c.words.isEmpty() || dev.meowguard.gui.Theme.ownScreen()) return List.of();   // not inside Meowguard' own menus (the word list would edit itself)
        int h = 0;
        for (Config.WordRule w : c.words) h = 31 * h + (w.enabled ? 1 : 0) + w.phrase.hashCode() * 7 + w.replacement.hashCode() * 13 + (w.caseSensitive ? 2 : 0);
        if (cachedRules == null || h != cachedHash) {
            List<Config.WordRule> on = new ArrayList<>();
            List<List<Glyph>> reps = new ArrayList<>();
            List<int[]> phr = new ArrayList<>();
            for (Config.WordRule w : c.words) {
                if (!w.enabled || w.phrase.isEmpty()) continue;
                on.add(w);
                phr.add(w.phrase.codePoints().toArray());
                List<Glyph> g = new ArrayList<>();
                Hex.parse(w.replacement).getVisualOrderText().accept((i, style, cp) -> { g.add(new Glyph(cp, style)); return true; });
                reps.add(g);
            }
            cachedRules = on; cachedReplacements = reps; cachedPhrases = phr; cachedHash = h;
        }
        return cachedRules;
    }

    /** Reused per thread: the code points of the text being checked, so text without any phrase costs no allocation. */
    private static final class Points implements net.minecraft.util.FormattedCharSink {
        int[] cps = new int[256];
        int n;
        @Override public boolean accept(int index, Style style, int cp) {
            if (n == cps.length) cps = java.util.Arrays.copyOf(cps, n * 2);
            cps[n++] = cp;
            return true;
        }
    }
    private static final ThreadLocal<Points> POINTS = ThreadLocal.withInitial(Points::new);
    /** Texts that did contain a phrase, already rewritten (chat lines etc. are drawn every frame). */
    private static final java.util.Map<FormattedCharSequence, FormattedCharSequence> DONE = new java.util.WeakHashMap<>();
    private static int doneHash = 0;

    public static FormattedCharSequence transform(FormattedCharSequence text) {
        if (text == null) return null;
        List<Config.WordRule> rules = rules();
        if (rules.isEmpty()) return text;
        boolean render = com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
        if (render) {
            if (doneHash != cachedHash) { DONE.clear(); doneHash = cachedHash; }
            FormattedCharSequence hit = DONE.get(text);
            if (hit != null) return hit;
        }

        // Pass 1: just the code points, into a reused buffer
        Points pts = POINTS.get();
        pts.n = 0;
        text.accept(pts);
        int n = pts.n;
        int[] cps = pts.cps;
        boolean any = false;
        search:
        for (int i = 0; i < n; i++) {
            for (int r = 0; r < rules.size(); r++) {
                int[] p = cachedPhrases.get(r);
                if (i + p.length <= n && regionMatches(cps, i, p, rules.get(r).caseSensitive)) { any = true; break search; }
            }
        }
        if (!any) return text;

        // Pass 2 (only when something matches): the styled glyphs, with the phrases swapped
        int[] copy = java.util.Arrays.copyOf(cps, n);
        List<Glyph> glyphs = new ArrayList<>(n);
        text.accept((idx, style, cp) -> { glyphs.add(new Glyph(cp, style)); return true; });
        List<Glyph> out = new ArrayList<>(n + 16);
        int i = 0;
        outer:
        while (i < glyphs.size()) {
            for (int r = 0; r < rules.size(); r++) {
                int[] p = cachedPhrases.get(r);
                if (i + p.length <= copy.length && regionMatches(copy, i, p, rules.get(r).caseSensitive)) {
                    Style base = glyphs.get(i).style();
                    for (Glyph g : cachedReplacements.get(r)) out.add(new Glyph(g.cp(), g.style().applyTo(base)));
                    i += p.length;
                    continue outer;
                }
            }
            out.add(glyphs.get(i));
            i++;
        }
        final List<Glyph> result = out;
        FormattedCharSequence done = sink -> {
            for (int k = 0; k < result.size(); k++) {
                Glyph g = result.get(k);
                if (!sink.accept(k, g.style(), g.cp())) return false;
            }
            return true;
        };
        if (render) DONE.put(text, done);
        return done;
    }

    /** Plain strings (rare in modern text drawing): straight replacement, colour codes turned into §. */
    public static String transformString(String text) {
        if (text == null) return null;
        List<Config.WordRule> rules = rules();
        if (rules.isEmpty()) return text;
        String out = text;
        for (Config.WordRule w : rules) {
            if (find(out, w, 0) < 0) continue;
            String rep = w.replacement.replaceAll("&(?=[0-9a-fk-orA-FK-OR])", "§")
                .replaceAll("&#[0-9a-fA-F]{6}|<#[0-9a-fA-F]{6}>|\\{#[0-9a-fA-F]{6}}|&x(&[0-9a-fA-F]){6}", "");
            out = w.caseSensitive ? out.replace(w.phrase, rep)
                : out.replaceAll("(?i)" + java.util.regex.Pattern.quote(w.phrase), java.util.regex.Matcher.quoteReplacement(rep));
        }
        return out;
    }

    private static int find(String s, Config.WordRule w, int from) {
        return w.caseSensitive ? s.indexOf(w.phrase, from) : s.toLowerCase(Locale.ROOT).indexOf(w.phrase.toLowerCase(Locale.ROOT), from);
    }

    private static boolean regionMatches(int[] cps, int at, int[] p, boolean caseSensitive) {
        for (int k = 0; k < p.length; k++) {
            int a = cps[at + k], b = p[k];
            if (a == b) continue;
            if (!caseSensitive && Character.toLowerCase(a) == Character.toLowerCase(b)) continue;
            return false;
        }
        return true;
    }
}
