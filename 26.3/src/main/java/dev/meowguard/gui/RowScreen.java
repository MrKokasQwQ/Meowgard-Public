package dev.meowguard.gui;

import dev.meowguard.core.Config;
import dev.meowguard.core.Hex;
import dev.meowguard.core.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The Meowguard menu: a box over a space background. With several pages it has a sidebar
 * (pages grouped under categories that fold) and a search bar that looks through every setting.
 * Click a row to change it (left/right click on numbers and choices, Shift for bigger steps). Esc goes back.
 */
public class RowScreen extends Screen {
    /** One page; [group] is the sidebar category it sits under, [sub] a folder inside it (null = none). */
    public record Tab(String name, String group, String sub, Supplier<List<Row>> rows) {
        public Tab(String name, Supplier<List<Row>> rows) { this(name, null, null, rows); }
        public Tab(String name, String group, Supplier<List<Row>> rows) { this(name, group, null, rows); }
        /** "Mining  ›  Coal" */
        String path() { return group == null ? "" : sub == null ? group : group + "  ›  " + sub; }
    }

    /** A sidebar line: a category (tab -1), a folder (tab -2) or a page; [fold] is what folds it; [depth] its indent. */
    private record Side(String label, String fold, int tab, int y, int h, int depth) {}

    // shared with the other Meowguard screens
    static int BG = 0xD0101216, PANEL = 0xA0101222, ROW = 0xA01A1D2C, ROW_HOVER = 0xD02E3450,
        ACCENT = 0xFFE58CFF, TEXT = 0xFFE8E8EC, DIM = 0xFF9AA0B8, ON = 0xFF3DDC84, OFF = 0xFFE05555, HEAD = 0xFFFFC857;
    // the boxed menu
    static final int BOX = 0x8C07080F;
    static int BORDER = 0xFF3A2E5E, BAR = 0x50000000, SIDE_BG = 0x70000000,
        B_ROW = 0xA01A1D2C, B_HOVER = 0xD02E3450, SEL = 0xB0302A50, FAINT = 0xFF5F6580, SWITCH_OFF = 0xFF4A4F66;
    private static final int BAR_H = 26, FOOT_H = 24, SIDE_W = 122, SIDE_ROW = 15, ROW_H = 20, GAP = 2;

    /** Remembered between openings: which page each menu was on, and which categories are folded. */
    private static final Map<String, Integer> LAST_TAB = new HashMap<>();
    private static final Set<String> FOLDED = new HashSet<>();

    protected final Screen parent;
    protected final List<Tab> tabs;
    protected int tab = 0;
    private List<Row> rows = new ArrayList<>();
    private int scroll = 0, sideScroll = 0;
    private Row capturing = null;
    private boolean swallowChar = false;
    private EditBox search;
    private String query = "";

    public RowScreen(String title, Screen parent, List<Tab> tabs) {
        super(Component.literal(title));
        this.parent = parent;
        this.tabs = tabs;
        if (multi()) tab = Math.max(0, Math.min(tabs.size() - 1, LAST_TAB.getOrDefault(title, 0)));
    }

    // ------------------------------------------------------------------ layout

    private boolean multi() { return tabs.size() > 1; }
    private int boxW() { return multi() ? Math.min(600, width - 20) : Math.min(420, width - 20); }
    private int boxH() { return Math.min(multi() ? 380 : 330, height - 20); }
    private int bx() { return (width - boxW()) / 2; }
    private int by() { return (height - boxH()) / 2; }
    private int sideX() { return bx() + 6; }
    private int sideY() { return by() + BAR_H + 6; }
    private int sideH() { return by() + boxH() - 6 - sideY(); }
    private int listX() { return multi() ? sideX() + SIDE_W + 8 : bx() + 10; }
    private int listW() { return bx() + boxW() - 14 - listX(); }
    private int pageTitleY() { return by() + BAR_H + 8; }
    private int listY() { return multi() ? pageTitleY() + 16 : by() + BAR_H + 6; }
    private int listH() { return by() + boxH() - FOOT_H - listY(); }
    private int contentH() { return rows.size() * (ROW_H + GAP); }
    private void clampScroll() { scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH() - listH()))); }
    private boolean searching() { return multi() && !query.isBlank(); }

    /** Back link in the title bar of single-page screens. */
    private int backX() { return bx() + boxW() - 10 - font.width("‹ Back"); }

    private List<Side> side() {
        List<Side> out = new ArrayList<>();
        String cur = null, curSub = null;
        int y = 0;
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            if (t.group() != null && !t.group().equals(cur)) {
                cur = t.group();
                curSub = null;
                if (!out.isEmpty()) y += 4;
                out.add(new Side(cur, cur, -1, y, SIDE_ROW + 2, 0));
                y += SIDE_ROW + 2;
            }
            if (t.group() != null && FOLDED.contains(t.group())) continue;
            if (t.sub() == null) curSub = null;
            else {
                String key = t.group() + "/" + t.sub();
                if (!t.sub().equals(curSub)) {
                    curSub = t.sub();
                    out.add(new Side(curSub, key, -2, y, SIDE_ROW, 1));
                    y += SIDE_ROW;
                }
                if (FOLDED.contains(key)) continue;
            }
            out.add(new Side(t.name(), t.group(), i, y, SIDE_ROW, t.group() == null ? 0 : t.sub() == null ? 1 : 2));
            y += SIDE_ROW;
        }
        return out;
    }

    private int sideContentH() {
        List<Side> s = side();
        return s.isEmpty() ? 0 : s.get(s.size() - 1).y() + s.get(s.size() - 1).h();
    }

    private void clampSideScroll() { sideScroll = Math.max(0, Math.min(sideScroll, Math.max(0, sideContentH() - sideH()))); }

    // ------------------------------------------------------------------ setup

    @Override
    protected void init() {
        super.init();
        if (multi()) {
            int sw = Math.min(150, boxW() / 3);
            search = new EditBox(font, bx() + boxW() - 12 - sw + 14, by() + 9, sw - 16, 10, Component.literal("Search"));
            search.setBordered(false);
            search.setMaxLength(64);
            search.setTextColor(TEXT);
            search.setValue(query);
            search.setResponder(s -> { if (!s.equals(query)) { query = s; scroll = 0; rebuild(); } });
            addRenderableWidget(search);
            setInitialFocus(search);
        }
        rebuild();
        showSelected();
    }

    /** Scroll the sidebar so the open page is in view. */
    private void showSelected() {
        if (multi()) for (Side s : side()) if (s.tab() == tab) {
            if (s.y() < sideScroll) sideScroll = s.y();
            else if (s.y() + s.h() > sideScroll + sideH()) sideScroll = s.y() + s.h() - sideH();
        }
        clampSideScroll();
    }

    protected void rebuild() {
        if (tabs.isEmpty()) rows = new ArrayList<>();
        else if (searching()) rows = searchRows(query.trim().toLowerCase(Locale.ROOT));
        else rows = folded(tabs.get(tab).rows().get());
        clampScroll();
    }

    private String sectionKey(Row header) { return tabs.get(tab).name() + "|" + plain(header.label); }

    /** A page's sections start folded: just the headers, with an arrow; opened ones show their settings. */
    private List<Row> folded(List<Row> page) {
        if (!multi()) return new ArrayList<>(page);
        java.util.Set<String> open = Config.get().misc.openSections;
        List<Row> out = new ArrayList<>();
        boolean show = true;
        for (Row r : page) {
            if (r.kind == Row.Kind.HEADER) {
                show = open.contains(sectionKey(r));
                r.fold = show ? 1 : 2;
                out.add(r);
            } else if (show) out.add(r);
        }
        return out;
    }

    /** Opens the page called [name] (for /meow words and the like). */
    public void showPage(String name) {
        for (int i = 0; i < tabs.size(); i++) if (tabs.get(i).name().equalsIgnoreCase(name)) { tab = i; LAST_TAB.put(title.getString(), i); scroll = 0; return; }
    }

    private static String plain(String s) { return s == null ? "" : s.replaceAll("§.", "").toLowerCase(Locale.ROOT); }

    /** Every setting whose name, help text, section or page matches, grouped by page. */
    /** Every word of [q] is in [text] (so "royal glossy" finds "Royal Skin - goes on Glossy Mineral Helmet"). */
    private static boolean words(String text, String q) {
        for (String w : q.split("\\s+")) if (!w.isEmpty() && !text.contains(w)) return false;
        return true;
    }

    private List<Row> searchRows(String q) {
        List<Row> out = new ArrayList<>();
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            boolean pageHit = plain(t.name()).contains(q);
            boolean sectionHit = false;
            List<Row> hits = new ArrayList<>();
            for (Row r : t.rows().get()) {
                if (r.kind == Row.Kind.HEADER) { sectionHit = plain(r.label).contains(q); continue; }
                if (pageHit || sectionHit || words(plain(r.label) + " " + plain(r.tip), q)) hits.add(r);
            }
            if (hits.isEmpty()) continue;
            out.add(Row.header((t.group() != null ? t.path() + "  ›  " : "") + t.name()).jump(i));
            out.addAll(hits);
        }
        if (out.isEmpty()) out.add(Row.header("§7Nothing matches \"" + query.trim() + "\""));
        return out;
    }

    private void openPage(int i) {
        tab = i;
        LAST_TAB.put(title.getString(), i);
        scroll = 0;
        if (search != null && !query.isEmpty()) { query = ""; search.setValue(""); }
        rebuild();
        showSelected();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        int bx = bx(), by = by(), bw = boxW(), bh = boxH();
        // the box, with space inside it
        Theme.box(g, bx, by, bw, bh);
        g.fill(bx, by, bx + bw, by + BAR_H, BAR);
        g.fill(bx, by + BAR_H, bx + bw, by + BAR_H + 1, BORDER);
        g.text(font, "§l" + title.getString(), bx + 12, by + 9, ACCENT, true);

        if (multi()) {
            // search field
            int sx = search.getX() - 14, sy = by + 5, sw = search.getWidth() + 18;
            boolean focused = search.isFocused();
            g.fill(sx, sy, sx + sw, sy + 16, 0x90000000);
            g.outline(sx, sy, sw, 16, focused ? ACCENT : BORDER);
            Look.tex(g, "search", sx + 3, sy + 3, 10, 10, 11, 11);
            if (query.isEmpty()) g.text(font, title.getString().equals("Meowguard") ? "Search settings…" : "Search…", search.getX() + (focused ? 6 : 0), search.getY(), FAINT, false);
            drawSidebar(g, mx, my);
            String pageTitle = searching() ? "Search results" : tabs.get(tab).name();
            g.text(font, "§l" + pageTitle, listX() + 2, pageTitleY(), TEXT, true);
            if (!searching() && tabs.get(tab).group() != null) {
                String grp = tabs.get(tab).path();
                g.text(font, grp, listX() + listW() - font.width(grp), pageTitleY(), FAINT, false);
            }
        } else {
            boolean over = mx >= backX() - 4 && mx < bx + bw - 6 && my >= by && my < by + BAR_H;
            g.text(font, "‹ Back", backX(), by + 9, over ? ACCENT : DIM, false);
        }

        Row hover = drawRows(g, mx, my);
        drawFooter(g, hover);
        super.extractRenderState(g, mx, my, pt);   // the search field's text
    }

    private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
        int x = sideX(), y0 = sideY(), h = sideH();
        g.fill(x, y0, x + SIDE_W, y0 + h, SIDE_BG);
        g.enableScissor(x, y0, x + SIDE_W, y0 + h);
        for (Side s : side()) {
            int y = y0 + s.y() - sideScroll;
            if (y + s.h() < y0 || y > y0 + h) continue;
            boolean over = mx >= x && mx < x + SIDE_W && my >= Math.max(y, y0) && my < Math.min(y + s.h(), y0 + h);
            if (s.tab() == -2) {   // a folder inside a category
                boolean folded = FOLDED.contains(s.fold());
                int c = over ? TEXT : DIM, ax = x + 16, ay = y + 6;
                if (folded) for (int i = 0; i < 3; i++) g.fill(ax + i, ay + i, ax + i + 1, ay + 5 - i, c);
                else for (int i = 0; i < 3; i++) g.fill(ax + i, ay + 1 + i, ax + 5 - i, ay + 2 + i, c);
                g.text(font, s.label(), x + 24, y + 4, c, false);
            } else if (s.tab() < 0) {
                boolean folded = FOLDED.contains(s.fold());
                int c = over ? TEXT : HEAD, ax = x + 7, ay = y + 7;
                if (folded) for (int i = 0; i < 4; i++) g.fill(ax + i, ay + i, ax + i + 1, ay + 7 - i, c);    // ▶
                else for (int i = 0; i < 4; i++) g.fill(ax + i, ay + 1 + i, ax + 7 - i, ay + 2 + i, c);      // ▼
                g.text(font, "§l" + s.label().toUpperCase(Locale.ROOT), x + 17, y + 6, c, false);
            } else {
                boolean sel = !searching() && s.tab() == tab;
                if (sel) { g.fill(x + 2, y, x + SIDE_W - 2, y + s.h(), SEL); g.fill(x + 2, y, x + 4, y + s.h(), ACCENT); }
                else if (over) g.fill(x + 2, y, x + SIDE_W - 2, y + s.h(), B_ROW);
                int indent = s.depth() == 2 ? 28 : s.depth() == 1 ? 16 : 8;
                String label = font.width(s.label()) > SIDE_W - indent - 4 ? font.plainSubstrByWidth(s.label(), SIDE_W - indent - 10) + "…" : s.label();
                g.text(font, label, x + indent, y + 4, sel ? TEXT : over ? TEXT : DIM, false);
            }
        }
        g.disableScissor();
        int content = sideContentH();
        if (content > h) {
            int barH = Math.max(16, h * h / content);
            int barY = y0 + (h - barH) * sideScroll / Math.max(1, content - h);
            g.fill(x + SIDE_W - 2, barY, x + SIDE_W, barY + barH, FAINT);
        }
    }

    private Row drawRows(GuiGraphicsExtractor g, int mx, int my) {
        int x = listX(), w = listW(), top = listY(), bottom = top + listH();
        g.enableScissor(x, top, x + w, bottom);
        Row hover = null;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int y = top + i * (ROW_H + GAP) - scroll;
            if (y + ROW_H < top || y > bottom) continue;
            boolean over = my >= Math.max(y, top) && my < Math.min(y + ROW_H, bottom) && mx >= x && mx < x + w;
            if (r.kind == Row.Kind.HEADER) {
                boolean link = r.jumpTo >= 0;
                int tx = x + 2;
                if (r.fold != 0) {   // a section: arrow, and the whole line is clickable
                    if (over) g.fill(x, y + 2, x + w, y + ROW_H, B_ROW);
                    int c = over ? TEXT : HEAD, ax = x + 6, ay = y + 8;
                    if (r.fold == 2) for (int k = 0; k < 4; k++) g.fill(ax + k, ay + k, ax + k + 1, ay + 7 - k, c);
                    else for (int k = 0; k < 4; k++) g.fill(ax + k, ay + 1 + k, ax + 7 - k, ay + 2 + k, c);
                    tx = x + 18;
                    if (over) hover = r;
                }
                String head = "§l" + r.label;
                if (font.width(head) > w - 4 - (tx - x)) head = font.plainSubstrByWidth(head, w - 12 - (tx - x)) + "…";
                else if (link && font.width(head + "  open ›") <= w - 4) head += "  §r§8open ›";
                g.text(font, head, tx, y + 8, (link || r.fold != 0) && over ? (r.fold != 0 ? TEXT : ACCENT) : HEAD, false);
                if (link && over) hover = r;
                continue;
            }
            if (over) hover = r;
            g.fill(x, y, x + w, y + ROW_H, over ? B_HOVER : B_ROW);
            if (over) g.fill(x, y, x + 1, y + ROW_H, ACCENT);
            int lx = x + 7;
            if (r.icon != null) {
                var st = r.icon.get();
                if (st != null && !st.isEmpty()) { g.item(st, x + 4, y + 2); lx = x + 24; }
            } else if (r.swatch != null) {
                int c = r.swatch.getAsInt();
                if (c >= 0) {
                    g.fill(x + 6, y + 5, x + 16, y + 15, 0xFF000000);
                    g.fill(x + 7, y + 6, x + 15, y + 14, 0xFF000000 | c);
                    lx = x + 21;
                }
            }
            int maxLabel = w - 20 - (lx - x - 7) - Math.min(w / 2, valueWidth(r));
            String label = font.width(r.label) > maxLabel ? font.plainSubstrByWidth(r.label, Math.max(10, maxLabel - 6)) + "…" : r.label;
            g.text(font, label, lx, y + 6, TEXT, false);
            int right = x + w - 6;
            if (r.deleteAction != null) {
                boolean onX = over && mx >= right - 10;
                g.text(font, "✕", right - font.width("✕"), y + 6, onX ? OFF : FAINT, false);
                right -= 16;
            }
            drawValue(g, r, right, y, w / 2);
        }
        g.disableScissor();
        if (contentH() > listH()) {
            int barH = Math.max(20, listH() * listH() / contentH());
            int barY = top + (listH() - barH) * scroll / Math.max(1, contentH() - listH());
            g.fill(x + w + 4, barY, x + w + 6, barY + barH, FAINT);
        }
        return hover;
    }

    private int valueWidth(Row r) {
        return switch (r.kind) {
            case TOGGLE -> 22;
            case INT, CYCLE -> font.width("‹  ›") + font.width(r.value());
            case KEY, COMBO -> font.width(r == capturing ? "press a key…" : r.value()) + 8;
            default -> font.width(r.value()) + 8;
        };
    }

    /** Draws the value right-aligned so that it ends at [right]. */
    private void drawValue(GuiGraphicsExtractor g, Row r, int right, int y, int maxW) {
        int ty = y + 6;
        switch (r.kind) {
            case TOGGLE -> {
                boolean on = r.getBool.getAsBoolean();
                int sw = 20, sh = 10, sx = right - sw, sy = y + 5;
                g.fill(sx, sy, sx + sw, sy + sh, on ? 0xFF2E9E64 : SWITCH_OFF);
                g.outline(sx, sy, sw, sh, on ? ON : 0xFF6A7090);
                int kx = on ? sx + sw - 9 : sx + 1;
                g.fill(kx, sy + 1, kx + 8, sy + sh - 1, 0xFFF2F2F6);
            }
            case INT, CYCLE -> {
                String v = clip(r.value(), maxW - 20);
                int vw = font.width(v), arrow = font.width("› ");
                g.text(font, "›", right - font.width("›"), ty, FAINT, false);
                g.text(font, v, right - arrow - vw, ty, ACCENT, false);
                g.text(font, "‹", right - arrow - vw - font.width("‹ "), ty, FAINT, false);
            }
            case KEY, COMBO -> {
                boolean cap = r == capturing;
                String v = cap ? "press a key…" : clip(r.value(), maxW - 10);
                int vw = font.width(v), kx = right - vw - 8;
                g.fill(kx, y + 3, right, y + ROW_H - 3, cap ? 0xFF3A2E5E : 0xFF1A1D2B);
                g.outline(kx, y + 3, vw + 8, ROW_H - 6, cap ? ACCENT : 0xFF4A5070);
                boolean none = !cap && v.equals("NONE");
                g.text(font, v, kx + 4, ty, cap ? ACCENT : none ? FAINT : TEXT, false);
            }
            case TEXT -> {
                String s = r.getText.get();
                if (s == null || s.isEmpty()) { String e = "(empty)"; g.text(font, e, right - font.width(e), ty, FAINT, false); }
                else if (Hex.hasCodes(s)) {
                    FormattedCharSequence seq = clipComponent(Hex.parse(s), maxW);
                    g.text(font, seq, right - font.width(seq), ty, 0xFFFFFFFF, false);
                } else { String v = clip(s, maxW); g.text(font, v, right - font.width(v), ty, ACCENT, false); }
            }
            case BUTTON -> {
                String v = r.value();
                v = (v == null || v.isEmpty()) ? "›" : clip(v, maxW - 10) + "  ›";
                g.text(font, v, right - font.width(v), ty, DIM, false);
            }
            default -> {}
        }
    }

    private String clip(String v, int maxW) {
        if (v == null) return "";
        return font.width(v) > maxW ? font.plainSubstrByWidth(v, Math.max(10, maxW - 6)) + "…" : v;
    }

    private FormattedCharSequence clipComponent(Component c, int maxW) {
        if (font.width(c) <= maxW) return c.getVisualOrderText();
        List<FormattedCharSequence> lines = font.split(c, Math.max(10, maxW - 6));
        return lines.isEmpty() ? FormattedCharSequence.EMPTY : lines.get(0);
    }

    private void drawFooter(GuiGraphicsExtractor g, Row hover) {
        int x = listX(), w = listW(), y = by() + boxH() - FOOT_H;
        g.fill(x, y + 1, x + w, y + 2, 0x30FFFFFF);
        String tip;
        if (capturing != null) tip = capturing.kind == Row.Kind.COMBO
            ? "Hold Ctrl / Shift / Alt if you want, then press a key or mouse button. Esc clears."
            : "Press a key or mouse button. Esc clears it.";
        else if (hover == null) tip = searching() || !multi() ? "" : "Type anywhere to search.";
        else if (hover.kind == Row.Kind.HEADER) tip = hover.fold == 2 ? "Click to show these settings." : hover.fold == 1 ? "Click to hide these settings." : "Open this page.";
        else tip = hint(hover);
        if (tip.isEmpty()) return;
        List<FormattedCharSequence> lines = font.split(Component.literal(tip), w);
        for (int i = 0; i < Math.min(2, lines.size()); i++) g.text(font, lines.get(i), x, y + 5 + i * 9, DIM, false);
    }

    private static String hint(Row r) {
        String t = r.tip == null ? "" : r.tip;
        String how = switch (r.kind) {
            case INT -> "Click › or left click for more, ‹ or right click for less. Shift: 5x.";
            case CYCLE -> "Click › / ‹ (or left / right click) to change.";
            case KEY -> "Click, then press a key or mouse button. Works with no menu or chat open.";
            case COMBO -> "Click, then press a key or mouse button (with Ctrl / Shift / Alt if you want).";
            case TEXT -> "Click to edit.";
            default -> "";
        };
        if (t.isEmpty()) return how;
        return how.isEmpty() ? t : t + "  " + how;
    }

    // ------------------------------------------------------------------ input

    private Row rowAt(double mx, double my) {
        int x = listX(), w = listW(), top = listY();
        if (mx < x || mx >= x + w || my < top || my >= top + listH()) return null;
        int i = (int) ((my - top + scroll) / (ROW_H + GAP));
        if (i < 0 || i >= rows.size()) return null;
        int y = top + i * (ROW_H + GAP) - scroll;
        return my < y + ROW_H ? rows.get(i) : null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        int button = event.button();
        if (capturing != null) {
            finishCapture(dev.meowguard.core.Keys.KEY_LAST + 1 + button);
            return true;
        }
        if (search != null && mx >= search.getX() - 14 && mx < search.getX() + search.getWidth() + 4 && my >= by() + 5 && my < by() + 21) {
            setFocused(search);
            search.setFocused(true);
            return super.mouseClicked(event, doubled);
        }
        if (!multi() && my >= by() && my < by() + BAR_H && mx >= backX() - 4 && mx < bx() + boxW()) { onClose(); return true; }
        if (multi() && mx >= sideX() && mx < sideX() + SIDE_W && my >= sideY() && my < sideY() + sideH()) {
            double rel = my - sideY() + sideScroll;
            for (Side s : side()) {
                if (rel < s.y() || rel >= s.y() + s.h()) continue;
                if (s.tab() < 0) {
                    if (!FOLDED.remove(s.fold())) FOLDED.add(s.fold());
                    clampSideScroll();
                } else openPage(s.tab());
                return true;
            }
            return true;
        }
        Row r = rowAt(mx, my);
        if (r == null) return super.mouseClicked(event, doubled);
        if (r.kind == Row.Kind.HEADER) {
            if (r.jumpTo >= 0) openPage(r.jumpTo);
            else if (r.fold != 0) {
                java.util.Set<String> open = Config.get().misc.openSections;
                String k = sectionKey(r);
                if (!open.remove(k)) open.add(k);
                Config.save();
                rebuild();
            }
            return true;
        }
        boolean right = button == InputConstants.MOUSE_BUTTON_RIGHT;
        int valueRight = listX() + listW() - 6;
        if (r.deleteAction != null && mx >= valueRight - 10 && button == InputConstants.MOUSE_BUTTON_LEFT) {
            r.deleteAction.run();
            Config.save();
            rebuild();
            return true;
        }
        if (r.kind == Row.Kind.INT || r.kind == Row.Kind.CYCLE) {
            // the ‹ and › beside the value work too
            int vw = font.width(clip(r.value(), listW() / 2 - 20)), arrow = font.width("› ");
            int leftArrow = valueRight - arrow - vw - font.width("‹ ");
            if (mx >= valueRight - font.width("›") - 3) right = false;
            else if (mx >= leftArrow - 3 && mx < leftArrow + font.width("‹") + 3) right = true;
        }
        boolean big = Keys.shift();
        switch (r.kind) {
            case TOGGLE -> r.setBool.accept(!r.getBool.getAsBoolean());
            case INT -> {
                int step = r.step * (big ? 5 : 1) * (right ? -1 : 1);
                r.setInt.accept(Math.max(r.min, Math.min(r.max, r.getInt.getAsInt() + step)));
            }
            case CYCLE -> {
                int n = r.names.length;
                r.setInt.accept(((r.getInt.getAsInt() + (right ? -1 : 1)) % n + n) % n);
                rebuild();   // rows that depend on this choice (e.g. a custom text box) appear or go
            }
            case TEXT -> Minecraft.getInstance().gui.setScreen(new TextScreen(this, r.label, r.getText.get(), s -> { r.setText.accept(s); Config.save(); }));
            case KEY, COMBO -> { capturing = r; if (search != null) { search.setFocused(false); setFocused(null); } }
            case BUTTON -> { if (right && r.rightAction != null) r.rightAction.run(); else if (!right && r.action != null) r.action.run(); }
            default -> {}
        }
        Config.save();
        if (r.kind == Row.Kind.BUTTON && Minecraft.getInstance().gui.screen() == this) rebuild();
        return true;
    }

    private void finishCapture(int code) {
        Row r = capturing;
        capturing = null;
        if (r.kind == Row.Kind.KEY) {
            r.setInt.accept(code);
        } else {
            boolean isMod = code == InputConstants.KEY_LCONTROL || code == InputConstants.KEY_RCONTROL || code == InputConstants.KEY_LSHIFT
                || code == InputConstants.KEY_RSHIFT || code == InputConstants.KEY_LALT || code == InputConstants.KEY_RALT;
            if (isMod) { capturing = r; return; }   // wait for the real key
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
            } else {
                finishCapture(event.key());
            }
            swallowChar = true;   // the letter of the key just bound must not land in the search field
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE && search != null && !query.isEmpty()) {
            search.setValue("");
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (swallowChar) { swallowChar = false; return true; }
        if (search != null && !search.isFocused()) {   // typing anywhere searches
            setFocused(search);
            search.setFocused(true);
        }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (multi() && mouseX >= sideX() && mouseX < sideX() + SIDE_W) {
            sideScroll -= (int) (scrollY * SIDE_ROW * 2);
            clampSideScroll();
        } else {
            scroll -= (int) (scrollY * (ROW_H + GAP) * 2);
            clampScroll();
        }
        return true;
    }

    @Override
    public void onClose() {
        Config.saveNow();
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
