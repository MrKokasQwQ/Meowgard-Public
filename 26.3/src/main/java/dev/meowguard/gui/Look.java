package dev.meowguard.gui;

import dev.meowguard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * The menu themes (Galaxy, Gray, See-through, Cat): colours for the menu and every other Meowguard screen, the
 * themed window, and the shape helpers. {@link #palette()} sets the colours for the theme picked now.
 */
public final class Look {
    private Look() {}

    /** A Meowguard HUD is drawing right now: its text uses the menu font (FontMixin). */
    public static boolean hudText;
    /** Text shadows kept on the restyled font (tab list and scoreboard with "Text shadow" on). */
    public static boolean keepShadow;
    /** Shadow forced on: Meowguard HUDs and menus with "Text shadow" on. */
    public static boolean forceShadow() {
        if (!Config.get().misc.textShadow) return false;
        if (hudText) return true;
        var sc = net.minecraft.client.Minecraft.getInstance().gui.screen();
        return sc != null && sc.getClass().getName().startsWith("dev.meowguard.");
    }
    private static final net.minecraft.network.chat.FontDescription[][] HUD_FONT = new net.minecraft.network.chat.FontDescription[2][25], HUD_BOLD = new net.minecraft.network.chat.FontDescription[2][25];

    /** HUD panels are light (Cat, a light Custom): their text gets darkened to read (FontMixin), and no shadow. */
    public static boolean lightHud;

    public static boolean restyleHud() { return hudText && (Config.get().misc.menuFont < 2 || lightHud); }

    /** On a light HUD panel, colours made for dark panels (white, grey, yellow, aqua...) darkened so they read; dark ones stay. */
    public static int hudInk(int c) {
        int r = (c >> 16) & 255, gr = (c >> 8) & 255, bl = c & 255;
        double l = 0.2126 * r + 0.7152 * gr + 0.0722 * bl;
        if (l <= 125) return c;
        int max = Math.max(r, Math.max(gr, bl)), min = Math.min(r, Math.min(gr, bl));
        if (max - min < 40) return (c & 0xFF000000) | ((l > 200 ? Theme.TEXT : Theme.DIM) & 0xFFFFFF);
        double k = 105 / l;
        return (c & 0xFF000000) | (int) (r * k) << 16 | (int) (gr * k) << 8 | (int) (bl * k);
    }

    /** The HUD being drawn's own scale (set by Hud while it draws). */
    public static float hudScale = 1f;

    /** Text in the menu font (where it has no font of its own). */
    public static net.minecraft.util.FormattedCharSequence restyle(net.minecraft.util.FormattedCharSequence seq) {
        int fam = Math.min(1, Config.get().misc.menuFont);
        // (sharp at the size it's drawn: the GUI scale times a HUD's own scale)
        // (the font copy made for that exact size, in quarter steps, so its letters aren't shrunk or stretched)
        int sc = (int) Math.max(4, Math.min(24, Math.round(Minecraft.getInstance().getWindow().getGuiScale() * (hudText ? hudScale : 1f) * 4)));
        if (HUD_FONT[fam][sc] == null)
            HUD_FONT[fam][sc] = new net.minecraft.network.chat.FontDescription.Resource(Identifier.fromNamespaceAndPath("meowguard", (fam == 0 ? "fredoka" : "inter") + "_hud_o" + sc * 25));
        if (HUD_BOLD[fam][sc] == null)
            HUD_BOLD[fam][sc] = new net.minecraft.network.chat.FontDescription.Resource(Identifier.fromNamespaceAndPath("meowguard", (fam == 0 ? "fredoka" : "inter") + "_hudbold_o" + sc * 25));
        var f = HUD_FONT[fam][sc];
        var fb = HUD_BOLD[fam][sc];
        boolean font = Config.get().misc.menuFont < 2, ink = lightHud;
        // bold text gets the font's own bold weight (Minecraft's fake bold smears a smooth font)
        return sink -> seq.accept((i, st, cp) -> {
            net.minecraft.network.chat.Style s = st;
            if (font && s.getFont().equals(net.minecraft.network.chat.FontDescription.DEFAULT)) s = s.isBold() ? s.withBold(false).withFont(fb) : s.withFont(f);
            if (ink && s.getColor() != null) s = s.withColor(net.minecraft.network.chat.TextColor.fromRgb(hudInk(s.getColor().getValue()) & 0xFFFFFF));
            return sink.accept(i, s, cp);
        });
    }

    // the menu
    static int WIN, SIDE, CARD, CARD_HOVER, LINE, PANEL, ON_LINE, TXT, SUB, FAINT, TRACK, KNOB, ACC, VEIL;

    /** 0 Galaxy, 1 Gray, 3 Cat, 4 Custom (2 was See-through: now Gray with the opacity turned down). */
    public static int theme() {
        Config.Misc m = Config.get().misc;
        if (m.theme == 2) { m.theme = 1; m.opacity = 60; Config.save(); }
        return m.theme;
    }
    public static boolean cat() { return theme() == 3; }
    /** How solid the menu windows are, 0-1. */
    static float brightness() { return Math.max(0.3f, Math.min(1f, Config.get().misc.brightness / 100f)); }
    /** Black over a picture to dim it to the Brightness setting (0 = none). */
    static int dimOverlay() { float b = brightness(); return b >= 1 ? 0 : Math.round((1 - b) * 255) << 24 | dimBase(); }
    /** What things dim towards: a dark rose for Cat (so it stays pink), black otherwise. */
    private static int dimBase() { return theme() == 3 ? 0x3A1620 : 0; }
    static int dim(int c) {
        float b = brightness();
        if (b >= 1) return c;
        return (c & 0xFF000000) | (mix(c, 0xFF000000 | dimBase(), 1 - b) & 0xFFFFFF);
    }

    static float opacity() { return Math.max(0.2f, Math.min(1f, Config.get().misc.opacity / 100f)); }

    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
    static int alpha(int c, int a) { return (Math.max(0, Math.min(255, a)) << 24) | (c & 0xFFFFFF); }
    static int fade(int c) { return alpha(c, Math.round((c >>> 24) * opacity())); }
    static boolean light(int rgb) {
        double l = 0.2126 * ((rgb >> 16) & 255) + 0.7152 * ((rgb >> 8) & 255) + 0.0722 * (rgb & 255);
        return l > 150;
    }

    public static void palette() {
        Config.Misc m = Config.get().misc;
        TXT = 0xFFE9E9EE; SUB = 0xFF9A9AA6; FAINT = 0xFF6A6A78; TRACK = 0xFF34343F; KNOB = 0xFFF4F4F7; ACC = 0xFFE58CFF; VEIL = 0xA0000000;
        int hudBg = 0xB80B0C16, hudEdge = 0xFFE58CFF, hudText = 0xFFE8E8EC, hudDim = 0xFF9AA0B8, hudAcc = 0xFFE58CFF, hudTitle = 0xFFF3C6FF;
        switch (theme()) {
            case 1 -> { WIN = 0xFF141418; SIDE = 0xFF101013; CARD = 0xFF1C1C22; CARD_HOVER = 0xFF25252D; LINE = 0xFF2B2B34; PANEL = 0xFF18181D; ON_LINE = 0xFF4A3656; hudBg = 0xC0141418; }
            case 3 -> {
                WIN = 0x00000000; SIDE = 0x66FFFFFF; CARD = 0xFFFFF4F6; CARD_HOVER = 0xFFFFE6EB; LINE = 0xFFF2B0BD; PANEL = 0xFFFFF6F8; ON_LINE = 0xFFFF8FAB;
                TXT = 0xFF6B3B46; SUB = 0xFF9E6B76; FAINT = 0xFFC58F9B; TRACK = 0xFFF3C3CD; KNOB = 0xFFFFFFFF; ACC = 0xFFFF7FA2; VEIL = 0x90FFE2E8;
                hudBg = 0xC8FFEEF2; hudEdge = 0xFFFF8FAB; hudText = 0xFF6B3B46; hudDim = 0xFF9E6B76; hudAcc = 0xFFE8668A; hudTitle = 0xFF6B3B46;
            }
            case 4 -> {   // Custom: everything worked out from the background and accent you pick
                int bg = 0xFF000000 | m.customBg, acc = 0xFF000000 | m.customAccent;
                boolean light = light(m.customBg);
                int ink = light ? 0xFF000000 : 0xFFFFFFFF;
                WIN = bg; SIDE = alpha(mix(bg, ink, 0.05f), 0xC0); CARD = mix(bg, ink, 0.07f); CARD_HOVER = mix(bg, ink, 0.12f); LINE = mix(bg, ink, 0.16f);
                PANEL = mix(bg, ink, 0.03f); ON_LINE = mix(acc, bg, 0.45f);
                TXT = light ? 0xFF24242A : 0xFFEDEDF2; SUB = mix(TXT, bg, 0.38f); FAINT = mix(TXT, bg, 0.58f); TRACK = mix(bg, ink, 0.2f); ACC = acc;
                VEIL = light ? 0x80FFFFFF : 0xA0000000;
                hudBg = alpha(bg, 0xC8); hudEdge = acc; hudAcc = acc; hudTitle = light ? 0xFF24242A : 0xFFFFFFFF;
                hudText = light ? 0xFF24242A : 0xFFE8E8EC; hudDim = mix(hudText, bg, 0.35f);
            }
            default -> { WIN = 0x8C07080F; SIDE = 0x50000000; CARD = 0x80141228; CARD_HOVER = 0xA0201C3C; LINE = 0xFF3A2E5E; PANEL = 0xFF0E0C1A; ON_LINE = 0xFF6A4A8A; }
        }
        // Brightness: every surface dimmed; light themes switch to light text once their cards get dark
        boolean lightTheme = theme() == 3 || (theme() == 4 && light(m.customBg));
        if (brightness() < 1) {
            WIN = dim(WIN); SIDE = dim(SIDE); CARD = dim(CARD); CARD_HOVER = dim(CARD_HOVER); LINE = dim(LINE); PANEL = dim(PANEL); TRACK = dim(TRACK); VEIL = dim(VEIL);
            hudBg = dim(hudBg);
            if (lightTheme && !light(CARD)) {
                TXT = theme() == 3 ? 0xFFFFF3F6 : 0xFFEDEDF2; SUB = mix(TXT, CARD, 0.3f); FAINT = mix(TXT, CARD, 0.5f);
            }
        }
        lightHud = lightTheme && light(hudBg);
        if (lightTheme && !lightHud) {   // a light theme turned dark: the HUD text goes light
            hudText = 0xFFF6EEF0; hudTitle = 0xFFFFFFFF; hudDim = mix(hudText, hudBg | 0xFF000000, 0.3f);
            if (theme() == 3) { hudAcc = 0xFFFFC2D0; hudEdge = 0xFFFFC2D0; }
        }
        Theme.FAINT = lightTheme ? mix(hudText, hudBg | 0xFF000000, 0.45f) : 0xFF5F6580;
        Theme.TRACK = lightHud ? 0x30000000 : 0x40FFFFFF;
        Theme.HUD_BG = hudBg; Theme.HUD_EDGE = hudEdge; Theme.TEXT = hudText; Theme.DIM = hudDim; Theme.ACCENT = hudAcc; Theme.TITLE = hudTitle;
        // the older screens (sub-pages, text boxes, Empty Stash, HUD editor) follow the theme too
        if (theme() >= 3) {
            boolean light = light(CARD);
            RowScreen.ACCENT = ACC; RowScreen.TEXT = TXT; RowScreen.DIM = SUB; RowScreen.FAINT = FAINT; RowScreen.HEAD = ACC;
            RowScreen.ROW = RowScreen.B_ROW = alpha(CARD, 0xD0); RowScreen.ROW_HOVER = RowScreen.B_HOVER = CARD_HOVER; RowScreen.SEL = mix(CARD_HOVER, ACC, 0.2f);
            RowScreen.SIDE_BG = light ? 0x50FFFFFF : 0x50000000; RowScreen.BAR = light ? 0x40FFFFFF : 0x40000000; RowScreen.BORDER = LINE; RowScreen.SWITCH_OFF = TRACK;
            RowScreen.ON = 0xFF4CBF7E; RowScreen.OFF = 0xFFE0506E; RowScreen.PANEL = alpha(PANEL, 0xF0); RowScreen.BG = alpha(PANEL, 0xF0);
        } else {
            RowScreen.ACCENT = 0xFFE58CFF; RowScreen.TEXT = 0xFFE8E8EC; RowScreen.DIM = 0xFF9AA0B8; RowScreen.FAINT = 0xFF5F6580; RowScreen.HEAD = 0xFFFFC857;
            RowScreen.ROW = RowScreen.B_ROW = 0xA01A1D2C; RowScreen.ROW_HOVER = RowScreen.B_HOVER = 0xD02E3450; RowScreen.SEL = 0xB0302A50;
            RowScreen.SIDE_BG = 0x70000000; RowScreen.BAR = 0x50000000; RowScreen.BORDER = 0xFF3A2E5E; RowScreen.SWITCH_OFF = 0xFF4A4F66;
            RowScreen.ON = 0xFF3DDC84; RowScreen.OFF = 0xFFE05555; RowScreen.PANEL = 0xA0101222; RowScreen.BG = 0xD0101216;
        }
    }

    /** A Meowguard window in the current theme, with round corners, as solid as the Opacity setting says. */
    public static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        palette();
        int a = Math.round(255 * opacity());
        switch (theme()) {
            case 0 -> {   // Galaxy: space inside (a cross, so the round corners stay clean)
                rr(g, x, y, w, h, 8, fade(0xFF07060D));
                Identifier space = Identifier.fromNamespaceAndPath("meowguard", "textures/gui/space.png");
                SpaceBackground.cover(g, space, 1280, 720, x, y, w, h, x + 8, y, w - 16, h, a);
                SpaceBackground.cover(g, space, 1280, 720, x, y, w, h, x, y + 8, w, h - 16, a);
                if (dimOverlay() != 0) rr(g, x, y, w, h, 8, fade(dimOverlay()));
                rr(g, x, y, w, h, 8, fade(WIN));
            }
            case 3 -> {   // Cat: the kawaii cats picture
                rr(g, x, y, w, h, 8, fade(LINE));
                rr(g, x + 1, y + 1, w - 2, h - 2, 7, fade(0xFFF9C9D1));
                Identifier pic = Identifier.fromNamespaceAndPath("meowguard", "textures/gui/cat_theme.png");
                SpaceBackground.cover(g, pic, 1920, 1133, x, y, w, h, x + 8, y + 1, w - 16, h - 2, a);
                SpaceBackground.cover(g, pic, 1920, 1133, x, y, w, h, x + 1, y + 8, w - 2, h - 16, a);
                rr(g, x, y, w, h, 8, fade(0x38FFFFFF));
                if (dimOverlay() != 0) rr(g, x, y, w, h, 8, fade(dimOverlay()));
            }
            default -> {
                if (a >= 255) box(g, x, y, w, h, 8, WIN, LINE);
                else rr(g, x, y, w, h, 8, fade(WIN));
            }
        }
    }

    /** A picture from assets/meowguard/textures/gui, [tw]x[th] big, drawn [w]x[h]. */
    public static void tex(GuiGraphicsExtractor g, String name, float x, float y, float w, float h, int tw, int th) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w / tw, h / th);
        g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("meowguard", "textures/gui/" + name + ".png"), 0, 0, 0f, 0f, tw, th, tw, th, tw, th);
        g.pose().popMatrix();
    }

    /** A rounded rectangle, drawn at the screen's real pixels so the corners are smooth. */
    public static void rr(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color) {
        double s = Minecraft.getInstance().getWindow().getGuiScale();
        int X = (int) Math.round(x * s), Y = (int) Math.round(y * s), W = (int) Math.round(w * s), H = (int) Math.round(h * s);
        int R = (int) Math.min(Math.round(r * s), Math.min(W, H) / 2);
        g.pose().pushMatrix();
        g.pose().scale((float) (1 / s), (float) (1 / s));
        if (H - 2 * R > 0) g.fill(X, Y + R, X + W, Y + H - R, color);
        // corners, anti-aliased: each row is solid where the circle fully covers it, with a see-through pixel at the edge
        int a0 = color >>> 24, rgb = color & 0xFFFFFF;
        for (int i = 0; i < R; i++) {
            double dy = R - i - 0.5;
            double e = R - Math.sqrt(Math.max(0, R * R - dy * dy));   // where the curve crosses this row
            int full = (int) Math.ceil(e);
            if (2 * full >= W) continue;
            g.fill(X + full, Y + i, X + W - full, Y + i + 1, color);
            if (H - 1 - i != i) g.fill(X + full, Y + H - 1 - i, X + W - full, Y + H - i, color);
            double cover = full - e;
            if (full > 0 && cover > 0.02) {
                int c = (int) Math.round(a0 * cover) << 24 | rgb;
                g.fill(X + full - 1, Y + i, X + full, Y + i + 1, c);
                g.fill(X + W - full, Y + i, X + W - full + 1, Y + i + 1, c);
                if (H - 1 - i != i) {
                    g.fill(X + full - 1, Y + H - 1 - i, X + full, Y + H - i, c);
                    g.fill(X + W - full, Y + H - 1 - i, X + W - full + 1, Y + H - i, c);
                }
            }
        }
        g.pose().popMatrix();
    }

    /** Rounded box with a one-pixel border (see-through fills get none: it would show through). */
    public static void box(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int fill, int border) {
        if ((fill >>> 24) < 0xFF) { rr(g, x, y, w, h, r, fill); return; }
        float px = (float) (1 / Minecraft.getInstance().getWindow().getGuiScale());
        rr(g, x, y, w, h, r, border);
        rr(g, x + px, y + px, w - 2 * px, h - 2 * px, Math.max(0, r - px), fill);
    }
}
