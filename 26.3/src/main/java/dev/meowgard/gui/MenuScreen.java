package dev.meowgard.gui;

import dev.meowgard.core.Config;
import dev.meowgard.core.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The Meowgard menu: categories down the left, each category's features as a grid of cards, and a feature's
 * settings in a panel in the middle when you click its card. Smooth font (Inter, OFL), rounded corners.
 * The toggle on a card turns the feature on or off. Typing anywhere searches every feature and setting.
 */
public class MenuScreen extends Screen {
    /** [icon]: a 16x16 picture in assets/meowgard/textures/gui/icons (from the dlooshy pack). */
    public record Feature(String name, String icon, String desc, Supplier<List<Row>> rows) {}
    public record Category(String name, String icon, List<Feature> features) {}

    /** Inter, rasterised at exactly the GUI scale (one font per scale) so every letter lands on real pixels. */
    /** Rounded (Fredoka) and Smooth (Inter), each rasterised at exactly the GUI scale so every letter lands on real pixels. */
    private static final String[] FAMILY = {"fredoka", "inter"};
    private static final FontDescription[][] REG = new FontDescription[2][5], BOLD = new FontDescription[2][5], SMALL = new FontDescription[2][5], TITLE = new FontDescription[2][5];
    static {
        for (int f = 0; f < 2; f++) for (int i = 1; i <= 4; i++) {
            REG[f][i] = res(FAMILY[f] + "_reg_" + i);
            BOLD[f][i] = res(FAMILY[f] + "_bold_" + i);
            SMALL[f][i] = res(FAMILY[f] + "_small_" + i);
            TITLE[f][i] = res(FAMILY[f] + "_title_" + i);
        }
    }
    private static FontDescription res(String n) { return new FontDescription.Resource(Identifier.fromNamespaceAndPath("meowgard", n)); }
    private static int fontScale() { return (int) Math.max(1, Math.min(4, Math.round(Minecraft.getInstance().getWindow().getGuiScale()))); }
    private static int fam() { return Math.min(1, Config.get().misc.menuFont); }
    private static boolean smooth() { return Config.get().misc.menuFont < 2; }

    // colours for the theme, set each frame from Look
    private static int WIN, SIDE, CARD, CARD_HOVER, LINE, PANEL, ON_LINE, TXT, SUB, FAINT, TRACK, KNOB, ACC, VEIL;

    private static void palette() {
        Look.palette();
        WIN = Look.WIN; SIDE = Look.SIDE; CARD = Look.CARD; CARD_HOVER = Look.CARD_HOVER; LINE = Look.LINE; PANEL = Look.PANEL; ON_LINE = Look.ON_LINE;
        TXT = Look.TXT; SUB = Look.SUB; FAINT = Look.FAINT; TRACK = Look.TRACK; KNOB = Look.KNOB; ACC = Look.ACC; VEIL = Look.VEIL;
    }
    private static final int SIDE_W = 128, CARD_H = 34, GAP = 8;
    private static int lastCat = 0;

    private final Screen parent;
    private final List<Category> cats;
    private final Map<String, List<Row>> rows = new HashMap<>();
    private int cat = lastCat, gridScroll = 0, panelScroll = 0;
    private Feature open;
    private EditBox search;
    private String query = "";
    private Row sliding, capturing, holding;
    private float slideX, slideW;
    private boolean swallowChar;
    private String tip = "";

    public MenuScreen(Screen parent, List<Category> cats) {
        super(Component.literal("Meowgard"));
        this.parent = parent;
        this.cats = cats;
        if (cat >= cats.size()) cat = 0;
    }

    /** Opens on [name]'s settings. */
    public void showPage(String name) {
        for (int i = 0; i < cats.size(); i++) for (Feature f : cats.get(i).features())
            if (f.name().equalsIgnoreCase(name)) { cat = i; openFeature(f); }
    }

    // ------------------------------------------------------------------ text and shapes

    static Component t(String s) {
        if (!smooth()) return Component.literal(s);
        if (s.indexOf('§') < 0) return Component.literal(s).withStyle(st -> st.withFont(REG[fam()][fontScale()]));
        // § colours kept; §l text drawn in the font's own bold (Minecraft's fake bold smears a smooth font)
        var reg = REG[fam()][fontScale()]; var bold = BOLD[fam()][fontScale()];
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        StringBuilder run = new StringBuilder();
        net.minecraft.network.chat.Style[] cur = {null};
        net.minecraft.util.StringDecomposer.iterateFormatted(s, net.minecraft.network.chat.Style.EMPTY, (i, st, cp) -> {
            net.minecraft.network.chat.Style fs = st.isBold() ? st.withBold(false).withFont(bold) : st.withFont(reg);
            if (cur[0] != null && !fs.equals(cur[0])) { out.append(Component.literal(run.toString()).withStyle(cur[0])); run.setLength(0); }
            cur[0] = fs;
            run.appendCodePoint(cp);
            return true;
        });
        if (cur[0] != null && run.length() > 0) out.append(Component.literal(run.toString()).withStyle(cur[0]));
        return out;
    }
    static Component b(String s) { return smooth() ? Component.literal(s).withStyle(st -> st.withFont(BOLD[fam()][fontScale()])) : Component.literal("§l" + s); }

    private static final java.util.Map<String, Boolean> HAS_ICON = new java.util.HashMap<>();
    private static void icon(GuiGraphicsExtractor g, String name, float x, float y, float size) {
        int bar = name.indexOf('|');
        if (bar > 0) {   // "⚔|FFAA55": a symbol from the game's own font (how the emoji look in Minecraft chat), tinted.
            // Exactly 2x (each font pixel = one whole GUI pixel, always 16 big) on whole-pixel spots: any other size makes
            // some pixels doubled and others single (the "rough" look)
            var font = net.minecraft.client.Minecraft.getInstance().font;
            Component c = Component.literal(name.substring(0, bar)).withStyle(st -> st.withFont(FontDescription.DEFAULT));
            int w = Math.max(1, font.width(c) - 1);
            g.pose().pushMatrix();
            g.pose().translate(Math.round(x + (size - 16) / 2f) + Math.round((16 - w * 2) / 2f), Math.round(y + (size - 16) / 2f) + 1);
            g.pose().scale(2, 2);
            g.text(font, c, 0, 0, 0xFF000000 | Integer.parseInt(name.substring(bar + 1), 16), false);
            g.pose().popMatrix();
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 16f, size / 16f);
        Identifier id = Identifier.fromNamespaceAndPath("meowgard", "textures/gui/icons/" + name + ".png");
        if (HAS_ICON.computeIfAbsent(name, k -> net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(id).isPresent()))
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, 16, 16, 16, 16, 16, 16);
        else   // no picture: the game's own item
            g.item(new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name))), 0, 0);
        g.pose().popMatrix();
    }
    private int w(Component c) { return font.width(c); }

    /** Text never gets scaled (that blurs it): bigger and smaller text use their own sizes of the font instead. */
    private void text(GuiGraphicsExtractor g, Component c, float x, float y, int color, float scale) {
        if (scale != 1f && smooth()) {
            FontDescription f = (scale > 1f ? TITLE : SMALL)[fam()][fontScale()];
            c = Component.literal(c.getString()).withStyle(st -> st.withFont(f));
        }
        g.text(font, c, Math.round(x), Math.round(y), color, false);
    }

    /** [s] cut to [maxW] with "…". */
    private String clip(String s, int maxW, boolean bold) {
        if (s == null) return "";
        if (w(bold ? b(s) : t(s)) <= maxW) return s;
        for (int n = s.length() - 1; n > 0; n--) {
            String c = s.substring(0, n).stripTrailing() + "…";
            if (w(bold ? b(c) : t(c)) <= maxW) return c;
        }
        return "…";
    }

    static void rr(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color) { Look.rr(g, x, y, w, h, r, color); }
    static void box(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int fill, int border) { Look.box(g, x, y, w, h, r, fill, border); }

    private static final java.util.Map<String, float[]> SLIDE = new java.util.HashMap<>();   // key -> {position 0..1, last frame (ms)}

    /** An on/off switch; the knob slides and the colour fades when it changes. */
    private static void pill(GuiGraphicsExtractor g, float x, float y, boolean on, String key) {
        float now = (System.nanoTime() / 1_000_000L) % 1_000_000L;
        float target = on ? 1 : 0;
        float[] st = SLIDE.computeIfAbsent(key, k -> new float[]{target, now});
        float dt = Math.max(0, Math.min(0.1f, (now - st[1]) / 1000f));
        st[1] = now;
        st[0] += Math.signum(target - st[0]) * Math.min(Math.abs(target - st[0]), dt * 7f);
        float t = st[0];
        float e = t * t * (3 - 2 * t);   // ease in-out
        rr(g, x, y, 18, 10, 5, Look.mix(TRACK, ACC, e));
        rr(g, x + 1.5f + 8f * e, y + 1.5f, 7, 7, 3.5f, KNOB);
    }

    // ------------------------------------------------------------------ features

    private List<Row> rowsOf(Feature f) {
        return rows.computeIfAbsent(f.name(), k -> { try { return f.rows().get(); } catch (Exception e) { return List.of(); } });
    }

    private static String plain(String s) { return s == null ? "" : s.replaceAll("§.", "").trim().toLowerCase(Locale.ROOT); }

    /** The feature's own on / off: its first setting, when that's a toggle named like the feature. */
    private Row master(Feature f) {
        String n = plain(f.name());
        for (Row r : rowsOf(f)) {
            if (r.kind == Row.Kind.HEADER) continue;
            if (r.kind != Row.Kind.TOGGLE) return null;
            String l = plain(r.label);
            return l.equals(n) || l.startsWith(n) || n.startsWith(l) ? r : null;
        }
        return null;
    }

    /** Its settings, without its own toggle and headings that only repeat its name. */
    private List<Row> settings(Feature f) {
        Row m = master(f);
        String n = plain(f.name());
        List<Row> out = new ArrayList<>();
        boolean first = true;
        for (Row r : rowsOf(f)) {
            if (r == m) continue;
            if (r.kind == Row.Kind.HEADER) {
                String h = plain(r.label);
                int cut = h.indexOf("  (");
                if (cut > 0) h = h.substring(0, cut);
                if (first || h.equals(n) || h.isEmpty() || (m != null && h.equals(plain(m.label)))) { first = false; continue; }
            }
            first = false;
            out.add(r);
        }
        return out;
    }

    private boolean searching() { return !query.isBlank(); }

    private List<Feature> shown() {
        if (!searching()) return cats.get(cat).features();
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<Feature> out = new ArrayList<>();
        for (Category c : cats) for (Feature f : c.features()) {
            boolean hit = plain(f.name()).contains(q) || plain(f.desc()).contains(q);
            if (!hit) for (Row r : rowsOf(f)) if (plain(r.label).contains(q) || plain(r.tip).contains(q)) { hit = true; break; }
            if (hit) out.add(f);
        }
        return out;
    }

    /** Features whose card opens a screen of its own instead of a settings page (e.g. Pet Leveling -> the pet calc). */
    public static final java.util.Map<String, java.util.function.Consumer<Screen>> DIRECT = new java.util.HashMap<>();

    private void openFeature(Feature f) {
        var direct = DIRECT.get(f.name());
        if (direct != null) { direct.accept(this); return; }
        rows.remove(f.name());   // fresh (lists may have changed)
        open = f;
        panelScroll = 0;
        if (search != null) search.setFocused(false);
        setFocused(null);
    }

    // ------------------------------------------------------------------ layout

    private int ww() { return Math.min(620, width - 24); }
    private int wh() { return Math.min(370, height - 24); }
    private int wx() { return (width - ww()) / 2; }
    private int wy() { return (height - wh()) / 2; }
    private int mainX() { return wx() + SIDE_W + 16; }
    private int mainW() { return ww() - SIDE_W - 32; }
    private int gridY() { return wy() + 54; }
    private int gridH() { return wy() + wh() - 12 - gridY(); }
    private int cols() { return mainW() >= 380 ? 3 : 2; }
    private float cardW() { return (mainW() - GAP * (cols() - 1)) / (float) cols(); }

    // a feature's page is a smaller window over the menu
    private int pw() { return Math.min(ww() - 40, 380); }
    private int ph() { return wh() - 24; }
    private int px() { return (width - pw()) / 2; }
    private int py() { return (height - ph()) / 2; }
    private int rowsTop() { return py() + headH(); }
    private int rowsBottom() { return py() + ph() - 26; }

    private int headH() {
        if (open == null) return 0;
        List<FormattedCharSequence> d = font.split(t(open.desc()), pw() - 32);
        return 34 + Math.min(2, d.size()) * 10 + 8;
    }

    private int rowH(Row r) {
        return switch (r.kind) {
            case HEADER -> 20;
            case INT -> 28;
            case CUSTOM -> r.custom.height();
            case CYCLE -> segmented(r) ? 32 : 20;
            default -> 20;
        };
    }

    /** Few short choices: shown as a segmented control. */
    private boolean segmented(Row r) {
        if (r.names.length < 2 || r.names.length > 4) return false;
        int total = 0;
        for (String n : r.names) total += w(t(n)) + 12;
        return total <= pw() - 32;
    }

    private int panelContentH() {
        int h = 0;
        for (Row r : settings(open)) h += rowH(r);
        return h + 4;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void init() {
        super.init();
        int sw = 130;
        search = new EditBox(font, wx() + ww() - 16 - sw + 16, wy() + 19, sw - 22, 10, Component.literal("Search"));
        search.setBordered(false);
        search.setMaxLength(64);
        palette();
        search.setTextColor(TXT);
        search.setValue(query);
        search.setResponder(s -> { if (!s.equals(query)) { query = s; gridScroll = 0; } });
        addRenderableWidget(search);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        int x = wx(), y = wy(), ww = ww(), wh = wh();
        tip = "";
        palette();
        Look.window(g, x, y, ww, wh);
        // sidebar
        g.enableScissor(x, y, x + SIDE_W, y + wh);   // rounded only on the window's side, no divider line
        rr(g, x + 1, y + 1, SIDE_W + 8, wh - 2, 7, SIDE);
        g.disableScissor();
        text(g, b("Meowgard"), x + 16, y + 16, TXT, 1.45f);
        Component titleC = smooth() ? Component.literal("Meowgard").withStyle(st -> st.withFont(TITLE[fam()][fontScale()])) : b("Meowgard");
        SpaceBackground.image(g, Identifier.fromNamespaceAndPath("meowgard", "textures/gui/cat_badge.png"), x + 16 + w(titleC) + 6, y + 12, 18, 18);
        boolean modal = open != null;
        for (int i = 0; i < cats.size(); i++) {
            Category c = cats.get(i);
            int cy = y + 44 + i * 22;
            boolean sel = i == cat && !searching(), over = !modal && mx >= x + 8 && mx < x + SIDE_W - 8 && my >= cy && my < cy + 20;
            if (sel || over) rr(g, x + 8, cy, SIDE_W - 16, 20, 5, sel ? CARD_HOVER : CARD);
            if (sel) rr(g, x + 4, cy + 4, 2, 12, 1, ACC);
            icon(g, c.icon(), x + 16, cy + 3, 14);
            text(g, t(c.name()), x + 36, cy + 6, sel ? TXT : SUB, 1f);
        }

        // header and search
        int mx0 = mainX(), mw = mainW();
        String title = searching() ? "Search" : cats.get(cat).name();
        text(g, b(title), mx0, y + 16, TXT, 1.35f);
        List<Feature> fs = shown();
        int on = 0, can = 0;
        for (Feature f : fs) { Row m = master(f); if (m != null) { can++; if (m.getBool.getAsBoolean()) on++; } }
        String sub = fs.size() + (fs.size() == 1 ? " feature" : " features") + (can > 0 ? "  ·  " + on + " on" : "");
        text(g, t(sub), mx0, y + 33, SUB, 0.9f);
        int sx = search.getX() - 18, sw = search.getWidth() + 24;
        box(g, sx, y + 14, sw, 18, 5, CARD, search.isFocused() ? ACC : LINE);
        Look.tex(g, "search", sx + 5, y + 18, 10, 10, 11, 11);
        if (query.isEmpty() && !search.isFocused()) text(g, t("Search…"), search.getX(), y + 19, FAINT, 1f);

        // the cards
        int top = gridY(), gh = gridH(), cols = cols();
        float cw = cardW();
        clampGrid(fs);
        g.enableScissor(mx0 - 2, top, mx0 + mw + 2, top + gh);
        for (int i = 0; i < fs.size(); i++) {
            Feature f = fs.get(i);
            float cx = mx0 + (i % cols) * (cw + GAP);
            int cy = top + (i / cols) * (CARD_H + GAP) - gridScroll;
            if (cy + CARD_H < top || cy > top + gh) continue;
            boolean over = !modal && mx >= cx && mx < cx + cw && my >= Math.max(cy, top) && my < Math.min(cy + CARD_H, top + gh);
            Row m = master(f);
            boolean isOn = m != null && m.getBool.getAsBoolean();
            box(g, cx, cy, cw, CARD_H, 6, over ? CARD_HOVER : CARD, isOn ? ON_LINE : LINE);
            icon(g, f.icon(), cx + 9, cy + 9, 16);
            int right = (int) (cx + cw - 10);
            if (m != null) pill(g, right - 18, cy + 12, isOn, "card:" + f.name());
            else text(g, t("›"), right - 4, cy + 12, FAINT, 1f);
            int textW = (int) cw - 32 - 30;
            text(g, b(clip(f.name(), textW, true)), cx + 32, cy + 7, TXT, 1f);
            text(g, t(clip(f.desc(), (int) (textW / 0.85f), false)), cx + 32, cy + 20, SUB, 0.85f);
            if (over) tip = m != null && mx >= right - 22 ? "Turn " + f.name() + (isOn ? " off." : " on.") : "Open " + f.name() + "'s settings.";
        }
        g.disableScissor();
        if (fs.isEmpty()) text(g, t("Nothing matches \"" + query.trim() + "\""), mx0, top + 4, SUB, 1f);

        if (modal) {
            g.nextStratum();
            rr(g, x, y, ww, wh, 8, VEIL);
            drawPanel(g, mx, my);
        }
        super.extractRenderState(g, mx, my, pt);
    }

    private void clampGrid(List<Feature> fs) {
        int rowsN = (fs.size() + cols() - 1) / cols();
        int content = rowsN * (CARD_H + GAP);
        gridScroll = Math.max(0, Math.min(gridScroll, Math.max(0, content - gridH())));
    }

    private void drawPanel(GuiGraphicsExtractor g, int mx, int my) {
        int px = px(), py = py(), pw = pw(), ph = ph();
        box(g, px, py, pw, ph, 8, PANEL, LINE);
        Row m = master(open);
        icon(g, open.icon(), px + 16, py + 13, 16);
        text(g, b(open.name()), px + 38, py + 14, TXT, 1.3f);
        boolean overClose = mx >= px + pw - 24 && mx < px + pw - 6 && my >= py + 8 && my < py + 26;
        text(g, t("×"), px + pw - 19, py + 12, overClose ? TXT : FAINT, 1.4f);
        if (m != null) {
            pill(g, px + pw - 48, py + 15, m.getBool.getAsBoolean(), "card:" + open.name());
            if (mx >= px + pw - 50 && mx < px + pw - 28 && my >= py + 12 && my < py + 28) tip = m.tip.isEmpty() ? "Turn it on or off." : m.tip;
        }
        List<FormattedCharSequence> d = font.split(t(open.desc()), pw - 32);
        for (int i = 0; i < Math.min(2, d.size()); i++) g.text(font, d.get(i), px + 16, py + 33 + i * 10, SUB, false);
        int top = rowsTop(), bottom = rowsBottom();
        g.fill(px + 16, top - 6, px + pw - 16, top - 5, LINE);

        int content = panelContentH();
        panelScroll = Math.max(0, Math.min(panelScroll, Math.max(0, content - (bottom - top))));
        g.enableScissor(px, top - 4, px + pw, bottom);
        int y = top - panelScroll;
        List<Row> list = settings(open);
        if (list.isEmpty()) text(g, t("Nothing else to set here."), px + 16, y + 4, FAINT, 1f);
        for (Row r : list) {
            int h = rowH(r);
            if (y + h >= top - 4 && y <= bottom) drawRow(g, r, px + 16, y, pw - 32, h, mx, my, top, bottom);
            y += h;
        }
        g.disableScissor();
        if (content > bottom - top) {
            int vh = bottom - top, barH = Math.max(14, vh * vh / content), barY = top + (vh - barH) * panelScroll / Math.max(1, content - vh);
            rr(g, px + pw - 7, barY, 3, barH, 1.5f, TRACK);
        }
        // help for whatever the mouse is on
        if (capturing != null) tip = capturing.kind == Row.Kind.COMBO ? "Hold Ctrl / Shift / Alt if you want, then press a key or mouse button. Esc clears."
            : "Press a key or mouse button. Esc clears it.";
        if (!tip.isEmpty()) {
            List<FormattedCharSequence> ls = font.split(t(tip), pw - 32);
            g.fill(px + 16, bottom + 2, px + pw - 16, bottom + 3, LINE);
            for (int i = 0; i < Math.min(2, ls.size()); i++) g.text(font, ls.get(i), px + 16, bottom + 6 + i * 9, FAINT, false);
        }
    }

    private void drawRow(GuiGraphicsExtractor g, Row r, int x, int y, int w, int h, int mx, int my, int top, int bottom) {
        if (r.kind == Row.Kind.CUSTOM) { r.custom.draw(g, x, y, w, h, mx, my); return; }
        boolean over = mx >= x - 6 && mx < x + w + 6 && my >= Math.max(y, top) && my < Math.min(y + h, bottom) && r.kind != Row.Kind.HEADER;
        if (over) { rr(g, x - 6, y, w + 12, h, 5, 0x14FFFFFF); tip = hint(r); }
        int ty = y + (h - 8) / 2;
        if (r.kind == Row.Kind.HEADER) {
            String label = r.label.replaceAll("§.", "").replaceAll("  \\(.*$", "");
            text(g, t(clip(label.toUpperCase(Locale.ROOT), (int) (w / 0.8f), false)), x, y + 9, FAINT, 0.8f);
            return;
        }
        int labelX = x;
        if (r.swatch != null) {
            int c = r.swatch.getAsInt();
            if (c >= 0) { rr(g, x, ty, 8, 8, 2, 0xFF000000 | c); labelX += 12; }
        }
        int right = x + w;
        if (r.deleteAction != null) {
            boolean overX = over && mx >= right - 10;
            text(g, t("×"), right - 7, ty - 1, overX ? RowScreen.OFF : FAINT, 1.2f);
            right -= 14;
        }
        switch (r.kind) {
            case TOGGLE -> {
                text(g, t(clip(r.label, right - labelX - 26, false)), labelX, ty, TXT, 1f);
                pill(g, right - 18, ty - 1, r.getBool.getAsBoolean(), "row:" + open.name() + ":" + r.label);
            }
            case INT -> {
                String v = r.value();
                text(g, t(v), right - w(t(v)), y + 4, SUB, 1f);
                text(g, t(clip(r.label, right - labelX - w(t(v)) - 8, false)), labelX, y + 4, TXT, 1f);
                float span = Math.max(1, r.max - r.min), f = Math.max(0, Math.min(1, (r.getInt.getAsInt() - r.min) / span));
                float ty2 = y + 18;
                rr(g, x, ty2, w, 3, 1.5f, TRACK);
                rr(g, x, ty2, Math.max(3, w * f), 3, 1.5f, ACC);
                box(g, x + w * f - 3.5f, ty2 - 2, 7, 7, 3.5f, KNOB, ACC);
            }
            case CYCLE -> {
                if (segmented(r)) {
                    text(g, t(clip(r.label, w, false)), labelX, y + 3, TXT, 1f);
                    float sy = y + 14, sw = w / (float) r.names.length;
                    box(g, x, sy, w, 14, 4, SIDE, LINE);
                    int sel = r.getInt.getAsInt();
                    for (int i = 0; i < r.names.length; i++) {
                        float sx = x + i * sw;
                        if (i == sel) box(g, sx + 1.5f, sy + 1.5f, sw - 3, 11, 3, CARD_HOVER, 0xFF4A4A56);
                        String n = clip(r.names[i], (int) sw - 6, false);
                        text(g, t(n), sx + (sw - w(t(n))) / 2, sy + 3, i == sel ? TXT : FAINT, 1f);
                    }
                } else {
                    String v = "‹  " + r.value() + "  ›";
                    text(g, t(v), right - w(t(v)), ty, ACC, 1f);
                    text(g, t(clip(r.label, right - labelX - w(t(v)) - 8, false)), labelX, ty, TXT, 1f);
                }
            }
            case KEY, COMBO -> {
                boolean cap = r == capturing;
                String v = cap ? "press a key…" : r.value();
                int kw = w(t(v)) + 12;
                box(g, right - kw, y + 3, kw, h - 6, 4, cap ? 0xFF2A2036 : SIDE, cap ? ACC : LINE);
                text(g, t(v), right - kw + 6, ty, cap ? ACC : v.equals("NONE") ? FAINT : TXT, 1f);
                text(g, t(clip(r.label, right - kw - labelX - 8, false)), labelX, ty, TXT, 1f);
            }
            case TEXT -> {
                String s = r.getText.get();
                String v = s == null || s.isEmpty() ? "(empty)" : s.replaceAll("§.", "");
                v = clip(v, w / 2, false);
                text(g, t(v), right - w(t(v)), ty, s == null || s.isEmpty() ? FAINT : ACC, 1f);
                text(g, t(clip(r.label, right - labelX - w(t(v)) - 8, false)), labelX, ty, TXT, 1f);
            }
            case BUTTON -> {
                String v = r.value();
                v = (v == null || v.isEmpty()) ? "›" : clip(v.replaceAll("§.", ""), w / 2, false) + "  ›";
                text(g, t(v), right - w(t(v)), ty, over ? TXT : SUB, 1f);
                text(g, t(clip(r.label.replaceAll("§.", ""), right - labelX - w(t(v)) - 8, false)), labelX, ty, TXT, 1f);
            }
            default -> {}
        }
    }

    private static String hint(Row r) {
        String how = switch (r.kind) {
            case INT -> "Drag the slider, or left / right click for more / less (Shift: 5x).";
            case CYCLE -> "Click to change (right click goes back).";
            case KEY -> "Click, then press a key or mouse button.";
            case COMBO -> "Click, then press a key or mouse button (with Ctrl / Shift / Alt if you want).";
            case TEXT -> "Click to edit.";
            default -> "";
        };
        String t = r.tip == null ? "" : r.tip;
        return t.isEmpty() ? how : how.isEmpty() ? t : t + "  " + how;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        int button = event.button();
        if (capturing != null) { finishCapture(dev.meowgard.core.Keys.KEY_LAST + 1 + button); return true; }
        if (open != null) return clickPanel(mx, my, button);
        int x = wx(), y = wy();
        if (mx >= search.getX() - 16 && mx < search.getX() + search.getWidth() + 6 && my >= y + 14 && my < y + 32) {
            setFocused(search);
            search.setFocused(true);
            return super.mouseClicked(event, doubled);
        }
        for (int i = 0; i < cats.size(); i++) {
            int cy = y + 44 + i * 22;
            if (mx >= x + 8 && mx < x + SIDE_W - 8 && my >= cy && my < cy + 20) {
                cat = lastCat = i;
                gridScroll = 0;
                if (searching()) search.setValue("");
                return true;
            }
        }
        List<Feature> fs = shown();
        int top = gridY(), cols = cols();
        float cw = cardW();
        if (my >= top && my < top + gridH()) for (int i = 0; i < fs.size(); i++) {
            float cx = mainX() + (i % cols) * (cw + GAP);
            int cy = top + (i / cols) * (CARD_H + GAP) - gridScroll;
            if (mx < cx || mx >= cx + cw || my < cy || my >= cy + CARD_H) continue;
            Feature f = fs.get(i);
            Row m = master(f);
            if (m != null && (mx >= cx + cw - 32 || button == InputConstants.MOUSE_BUTTON_RIGHT) && button != InputConstants.MOUSE_BUTTON_MIDDLE) {
                m.setBool.accept(!m.getBool.getAsBoolean());
                Config.save();
                rows.remove(f.name());
            } else openFeature(f);
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    private boolean clickPanel(double mx, double my, int button) {
        int px = px(), py = py(), pw = pw(), ph = ph();
        if (mx < px || mx >= px + pw || my < py || my >= py + ph) { open = null; return true; }   // outside: close
        if (mx >= px + pw - 24 && my >= py + 8 && my < py + 26) { open = null; return true; }
        Row m = master(open);
        if (m != null && mx >= px + pw - 50 && mx < px + pw - 28 && my >= py + 12 && my < py + 28) {
            m.setBool.accept(!m.getBool.getAsBoolean());
            Config.save();
            return true;
        }
        int top = rowsTop(), bottom = rowsBottom();
        if (my < top || my >= bottom) return true;
        int y = top - panelScroll, x = px + 16, w = pw - 32;
        for (Row r : settings(open)) {
            int h = rowH(r);
            if (my >= y && my < y + h) {
                if (r.kind == Row.Kind.CUSTOM) { if (r.custom.click(mx, my, x, y, w, h, button)) done(); else holding = r; return true; }
                clickRow(r, x, y, w, mx, button);
                return true;
            }
            y += h;
        }
        return true;
    }

    /** The setting row under the mouse in the open feature, or null. */
    private Row rowAt(double my) {
        int top = rowsTop(), bottom = rowsBottom();
        if (open == null || my < top || my >= bottom) return null;
        int y = top - panelScroll;
        for (Row r : settings(open)) {
            int h = rowH(r);
            if (my >= y && my < y + h) return r;
            y += h;
        }
        return null;
    }

    private void clickRow(Row r, int x, int y, int w, double mx, int button) {
        boolean right = button == InputConstants.MOUSE_BUTTON_RIGHT, big = Keys.shift();
        if (r.deleteAction != null && button == InputConstants.MOUSE_BUTTON_LEFT && mx >= x + w - 12) { r.deleteAction.run(); done(); return; }
        switch (r.kind) {
            case TOGGLE -> r.setBool.accept(!r.getBool.getAsBoolean());
            case INT -> {
                if (button == InputConstants.MOUSE_BUTTON_LEFT && mx >= x - 4 && mx <= x + w + 4 && !big) { sliding = r; slideX = x; slideW = w; setFromX(r, mx); return; }
                r.setInt.accept(Math.max(r.min, Math.min(r.max, r.getInt.getAsInt() + r.step * (big ? 5 : 1) * (right ? -1 : 1))));
            }
            case CYCLE -> {
                int n = r.names.length;
                if (segmented(r) && !right) {
                    int i = (int) ((mx - x) / (w / (float) n));
                    r.setInt.accept(Math.max(0, Math.min(n - 1, i)));
                } else r.setInt.accept(((r.getInt.getAsInt() + (right ? -1 : 1)) % n + n) % n);
            }
            case TEXT -> {
                Feature f = open;
                Minecraft.getInstance().gui.setScreen(new TextScreen(this, r.label, r.getText.get(), s -> { r.setText.accept(s); Config.save(); rows.remove(f.name()); }));
                return;
            }
            case KEY, COMBO -> { capturing = r; return; }
            case BUTTON -> { if (right && r.rightAction != null) r.rightAction.run(); else if (!right && r.action != null) r.action.run(); }
            default -> { return; }
        }
        done();
    }

    private void done() {
        Config.save();
        if (open != null && Minecraft.getInstance().gui.screen() == this) rows.remove(open.name());   // settings that depend on this one appear or go
    }

    private void setFromX(Row r, double mx) {
        double f = Math.max(0, Math.min(1, (mx - slideX) / slideW));
        int v = r.min + (int) Math.round(f * (r.max - r.min) / r.step) * r.step;
        r.setInt.accept(Math.max(r.min, Math.min(r.max, v)));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (sliding != null) { setFromX(sliding, event.x()); return true; }
        if (holding != null) { holding.custom.drag(dx, dy); return true; }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (sliding != null) { sliding = null; done(); return true; }
        if (holding != null) { holding = null; Config.save(); return true; }
        return super.mouseReleased(event);
    }

    private void finishCapture(int code) {
        Row r = capturing;
        capturing = null;
        if (r.kind == Row.Kind.KEY) r.setInt.accept(code);
        else {
            boolean mod = code == InputConstants.KEY_LCONTROL || code == InputConstants.KEY_RCONTROL || code == InputConstants.KEY_LSHIFT
                || code == InputConstants.KEY_RSHIFT || code == InputConstants.KEY_LALT || code == InputConstants.KEY_RALT;
            if (mod) { capturing = r; return; }
            StringBuilder sb = new StringBuilder();
            if (Keys.ctrl()) sb.append("CTRL+");
            if (Keys.shift()) sb.append("SHIFT+");
            if (Keys.alt()) sb.append("ALT+");
            sb.append(Keys.name(code).replace(' ', '_'));
            r.setText.accept(sb.toString());
        }
        Config.save();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        swallowChar = false;
        if (capturing != null) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                Row r = capturing;
                capturing = null;
                if (r.kind == Row.Kind.KEY) r.setInt.accept(-1); else r.setText.accept("NONE");
                Config.save();
            } else finishCapture(event.key());
            swallowChar = true;
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE && open != null) { open = null; return true; }
        if (event.key() == InputConstants.KEY_ESCAPE && !query.isEmpty()) { search.setValue(""); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (swallowChar) { swallowChar = false; return true; }
        if (open != null) return true;
        if (!search.isFocused()) { setFocused(search); search.setFocused(true); }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (open != null) {
            Row r = rowAt(my);
            if (r != null && r.kind == Row.Kind.CUSTOM && r.custom.scroll(sy, Keys.shift())) { Config.save(); return true; }
            panelScroll -= (int) (sy * 20);
        }
        else { gridScroll -= (int) (sy * (CARD_H + GAP)); clampGrid(shown()); }
        return true;
    }

    @Override
    public void onClose() {
        Config.saveNow();
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
