package dev.meowgard.ravengard;

import dev.meowgard.core.Config;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Mob health bars (Health Bars page): Ravengard shows a mob's health as 10 coloured squares in a floating text; while it
 * is drawn we swap that text for one smooth bar (green to red by health) with a white "just lost" part that drains after
 * a hit. Only what is drawn changes, on your screen. How the squares encode health (colour = 100/75/50/25/0% of a square)
 * is from mooncake39's Ravenguard (MIT, MobBars).
 */
public final class MobBars {
    private MobBars() {}

    private static final Map<Integer, Float> SQUARE = Map.of(0x5FEC7B, 1f, 0xF0F05C, 0.75f, 0xF0AB5C, 0.5f, 0xEC7B5F, 0.25f, 0x5C5C5C, 0f);
    private static final FontDescription BAR = new FontDescription.Resource(Identifier.fromNamespaceAndPath("meowgard", "bar"));

    private static final class Mob { float shown = -1, ghost = -1; long lastDrop, last; }
    private static final Map<Integer, Mob> MOBS = new HashMap<>();

    /** Called from TextDisplayRendererMixin with the display's current lines; returns what to draw instead. */
    public static Display.TextDisplay.CachedInfo replace(Display.TextDisplay d, Display.TextDisplay.CachedInfo original, Font font) {
        if (!Config.get().ravengard.mobBars || !RunTracker.inRun() || d.textRenderState() == null) return original;
        Component text = d.textRenderState().text();
        String plain = text.getString().strip();
        if (plain.length() != 10 || plain.chars().anyMatch(c -> c != '■')) return original;
        float[] total = {0};
        text.visit((style, s) -> {
            int col = style.getColor() == null ? 0 : style.getColor().getValue();
            total[0] += SQUARE.getOrDefault(col, 0f) * s.chars().filter(c -> c == '■').count();
            return Optional.empty();
        }, Style.EMPTY);
        float hp = total[0] / 10f;
        long now = System.currentTimeMillis();
        Mob m = MOBS.computeIfAbsent(d.getId(), k -> new Mob());
        if (MOBS.size() > 300) MOBS.entrySet().removeIf(e -> now - e.getValue().last > 10_000);
        m.last = now;
        if (m.shown < 0) m.shown = m.ghost = hp;
        if (hp < m.shown - 0.001f) m.lastDrop = now;
        m.shown = RgStyle.glide(m.shown, hp);
        if (m.ghost < m.shown) m.ghost = m.shown;
        else if (now - m.lastDrop > 400) m.ghost = Math.max(m.shown, m.ghost - 0.02f);   // white part waits, then drains

        int w = font.width(text) + 6;
        int fill = hp > 0 ? Math.max(1, Math.round(w * m.shown)) : 0;
        int ghost = Math.max(0, Math.round(w * m.ghost) - fill);
        MutableComponent bar = Component.empty();
        bar.append(px(fill, mix(0xEC5F5F, 0x5FEC7B, m.shown)));
        bar.append(px(ghost, 0xFFFFFF));
        bar.append(px(w - fill - ghost, 0x3A3A44));
        Display.TextDisplay.CachedLine line = new Display.TextDisplay.CachedLine(bar.getVisualOrderText(), font.width(bar));
        return new Display.TextDisplay.CachedInfo(List.of(line), line.width());
    }

    /** n pixels of one colour: each 1-px glyph is followed by a -1 space (bitmap glyphs leave a 1 px gap). */
    private static Component px(int n, int rgb) {
        if (n <= 0) return Component.empty();
        return Component.literal("\ue000\ue001".repeat(n)).withStyle(s -> s.withFont(BAR).withColor(rgb));
    }

    private static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t), g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t), bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }
}
