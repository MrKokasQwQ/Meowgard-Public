package dev.meowguard.gui;

import dev.meowguard.core.Config;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The one Meowguard look: menus are a bordered box with space inside, HUD panels are dark with a pink edge. */
public final class Theme {
    /** HUD colours: set for the theme by Look.palette(). */
    public static int ACCENT = 0xFFE58CFF, TITLE = 0xFFF3C6FF, TEXT = 0xFFE8E8EC, DIM = 0xFF9AA0B8, FAINT = 0xFF5F6580, HUD_EDGE = 0xFFE58CFF,
        HUD_BG = 0xB80B0C16, BOX = 0x8C07080F, BORDER = 0xFF3A2E5E, TRACK = 0x40FFFFFF;

    private Theme() {}

    /** A HUD panel. */
    /** HUD panels' own opacity (Theme page: "HUD opacity"), 0..1. */
    /** Set (0..100) while a HUD with its own opacity draws its panel (the scoreboard); -1: the HUD opacity. */
    public static int opacity = -1;
    private static float hudO() { return Math.max(0f, Math.min(1f, (opacity >= 0 ? opacity : Config.get().misc.hudOpacity) / 100f)); }
    private static int ho(int c) { return Look.alpha(c, Math.round((c >>> 24) * hudO())); }

    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int r = 4;
        int pa = Math.round(255 * hudO());
        switch (Look.theme()) {
            case 0 -> {   // Galaxy: a bit of space
                Look.rr(g, x, y, w, h, r, ho(0xFF07060D));
                SpaceBackground.draw(g, x, y, w, h, x + r, y, w - 2 * r, h, pa);
                SpaceBackground.draw(g, x, y, w, h, x, y + r, w, h - 2 * r, pa);
                Look.rr(g, x, y, w, h, r, ho(0x8C07080F));
            }
            case 1 -> Look.rr(g, x, y, w, h, r, ho(0xE81B1B21));
            case 2 -> Look.rr(g, x, y, w, h, r, ho(0x70141418));
            case 3 -> {   // Cat: the cats picture under a rose veil, so white text still reads
                net.minecraft.resources.Identifier pic = net.minecraft.resources.Identifier.fromNamespaceAndPath("meowguard", "textures/gui/cat_theme.png");
                Look.rr(g, x, y, w, h, r, ho(0xFFFFE4EA));
                SpaceBackground.cover(g, pic, 388, 252, x, y, w, h, x + r, y, w - 2 * r, h, pa);
                SpaceBackground.cover(g, pic, 388, 252, x, y, w, h, x, y + r, w, h - 2 * r, pa);
                Look.rr(g, x, y, w, h, r, ho(0xC8FFF0F3));   // a light veil, like the menu's cards
                if (Look.dimOverlay() != 0) Look.rr(g, x, y, w, h, r, ho(Look.dimOverlay()));
            }
            default -> Look.rr(g, x, y, w, h, r, ho(HUD_BG));
        }
        if (Look.theme() <= 2 && Look.dimOverlay() != 0) Look.rr(g, x, y, w, h, r, ho(Look.dimOverlay()));
        int mark = dev.meowguard.core.Config.get().misc.hudMarker;
        if (mark == 0) Look.rr(g, x, y + 3, 2, h - 6, 1, HUD_EDGE);
    }

    /** HUD marker ✦: a star in front of each line (the lines' HUDs draw it with [star]). */
    private static final int[] STAR_SIZES = {14, 21, 28, 42, 56};
    public static boolean stars() { return dev.meowguard.core.Config.get().misc.hudMarker == 1; }
    public static int starW() { return stars() ? net.minecraft.client.Minecraft.getInstance().font.width("✦ ") : 0; }
    public static void star(GuiGraphicsExtractor g, int x, int y, int color) {
        // a smooth picture (the font's ✦ is a pixel glyph): a soft shadow, then the star
        if (!stars()) return;
        // the picture drawn at its own size on screen (each size made smooth beforehand), so it stays a star
        double px = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale() * Look.hudScale * 7;
        int best = STAR_SIZES[STAR_SIZES.length - 1];
        for (int sz : STAR_SIZES) if (sz >= px - 0.5) { best = sz; break; }
        net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.fromNamespaceAndPath("meowguard", "textures/gui/star_" + best + ".png");
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, id, x, y + 1, 0f, 0f, 7, 7, best, best, best, best, 0x50000000);
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, 7, 7, best, best, best, best, color | 0xFF000000);
    }

    /** A Meowguard screen is open (its buttons and text fields get this look). */
    public static boolean ownScreen() {
        var s = net.minecraft.client.Minecraft.getInstance().gui.screen();
        return s != null && s.getClass().getName().startsWith("dev.meowguard.");
    }

    public static void widget(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hover, boolean active) {
        if (Look.cat()) {   // rose, so the button's white text still reads
            g.fill(x, y, x + w, y + h, !active ? 0xA0C98A97 : hover ? 0xFFE7798F : 0xFFD9708A);
            g.outline(x, y, w, h, hover ? 0xFFFFFFFF : 0xFFF2B0BD);
            return;
        }
        g.fill(x, y, x + w, y + h, !active ? 0x80101018 : hover ? 0xD02E3450 : 0xA01A1D2C);
        g.outline(x, y, w, h, !active ? 0xFF2A2440 : hover ? ACCENT : BORDER);
    }

    public static void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
        g.fill(x, y, x + w, y + h, Look.cat() ? 0xFFB9617A : 0xC0050508);
        g.outline(x, y, w, h, focused ? (Look.cat() ? 0xFFFFFFFF : ACCENT) : Look.cat() ? 0xFFF2B0BD : BORDER);
    }

    /** A menu box: the themed window (round corners). */
    public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Look.window(g, x, y, w, h);
    }
}
