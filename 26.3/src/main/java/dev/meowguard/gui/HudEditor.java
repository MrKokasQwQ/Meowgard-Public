package dev.meowguard.gui;

import dev.meowguard.core.Config;
import dev.meowguard.core.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * /meowguard gui: drag overlays around, scroll over one to resize it, right-click resets its size. While dragging, an
 * overlay snaps to the middle of the screen and to the edges and middles of the other overlays (a guide line shows
 * what it lined up with); hold Alt to place it freely.
 */
public class HudEditor extends Screen {
    private final Screen parent;
    private Hud.Element held = null;
    private int grabX, grabY;
    private static final int SNAP = 4;
    /** What the held overlay lines up with: a vertical or horizontal line at [at], along [other] (null = the screen). */
    private record Guide(boolean vertical, int at, Hud.Element other) {}
    private final java.util.List<Guide> guides = new java.util.ArrayList<>();

    public HudEditor(Screen parent) { super(Component.literal("Move HUD")); this.parent = parent; }

    @Override
    protected void init() { Hud.editing = true; }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        super.extractRenderState(g, mx, my, pt);
        g.fill(0, 0, width, height, 0x80000000);
        if (held != null) {
            place(held, mx - grabX, my - grabY);
            g.fill(width / 2, 0, width / 2 + 1, height, 0x24FFFFFF);   // the middle of the screen, faintly
            g.fill(0, height / 2, width, height / 2 + 1, 0x24FFFFFF);
        }
        for (Hud.Element e : Hud.ELEMENTS) {
            if (!e.isEnabled()) continue;
            Config.HudPos p = e.pos();
            e.draw(g, true);
            if (!e.shown) {   // on, but nothing to show right now (no song playing...): a box with its name to move it by
                int w = font.width(e.name) + 12;
                g.pose().pushMatrix();
                g.pose().translate(p.x, p.y);
                g.pose().scale(p.scale, p.scale);
                Theme.panel(g, 0, 0, w, 18);
                g.text(font, e.name, 6, 5, 0xFFB8B8C0, true);
                g.pose().popMatrix();
                e.lastW = Math.round(w * p.scale);
                e.lastH = Math.round(18 * p.scale);
                e.shown = true;
            }
            boolean over = inside(e, mx, my);
            int c = e == held || over ? RowScreen.ACCENT : 0x80FFFFFF;
            g.fill(p.x - 2, p.y - 2, p.x + e.lastW + 2, p.y - 1, c);
            g.fill(p.x - 2, p.y + e.lastH + 1, p.x + e.lastW + 2, p.y + e.lastH + 2, c);
            g.fill(p.x - 2, p.y - 2, p.x - 1, p.y + e.lastH + 2, c);
            g.fill(p.x + e.lastW + 1, p.y - 2, p.x + e.lastW + 2, p.y + e.lastH + 2, c);
            if (over || e == held) g.text(font, e.name + " §7(" + Math.round(p.scale * 100) + "%)", p.x, Math.max(0, p.y - 12), RowScreen.ACCENT, true);
        }
        if (held != null) for (Guide gd : guides) drawGuide(g, gd);
        else {   // at the top, on a backing, so it doesn't sit on the overlays down by the hotbar
            String hint = "Drag to move · Snaps to lines (hold Alt to place freely) · Scroll to resize · Right-click resets size · Esc when done";
            int hw = font.width(hint), hx = (width - hw) / 2;
            g.fill(hx - 4, 4, hx + hw + 4, 17, 0xA0000000);
            g.text(font, hint, hx, 7, RowScreen.DIM, false);
        }
    }

    private void drawGuide(GuiGraphicsExtractor g, Guide gd) {
        int c = RowScreen.ACCENT;
        Config.HudPos p = held.pos();
        if (gd.vertical()) {
            int top = 0, bottom = height;
            if (gd.other() != null) {
                Config.HudPos o = gd.other().pos();
                top = Math.min(p.y, o.y) - 4;
                bottom = Math.max(p.y + held.lastH, o.y + gd.other().lastH) + 4;
            }
            g.fill(gd.at(), top, gd.at() + 1, bottom, c);
        } else {
            int left = 0, right = width;
            if (gd.other() != null) {
                Config.HudPos o = gd.other().pos();
                left = Math.min(p.x, o.x) - 4;
                right = Math.max(p.x + held.lastW, o.x + gd.other().lastW) + 4;
            }
            g.fill(left, gd.at(), right, gd.at() + 1, c);
        }
    }

    /** Move the held overlay to x/y, pulled onto the nearest line within a few pixels on each axis. */
    private void place(Hud.Element e, int x, int y) {
        Config.HudPos p = e.pos();
        int w = e.lastW, h = e.lastH;
        x = Math.max(0, Math.min(width - w, x));
        y = Math.max(0, Math.min(height - h, y));
        guides.clear();
        boolean free = Minecraft.getInstance().hasAltDown();
        if (!free) {
            x += pull(e, x, w, true);
            y += pull(e, y, h, false);
            x = Math.max(0, Math.min(width - w, x));
            y = Math.max(0, Math.min(height - h, y));
        }
        p.x = x;
        p.y = y;
        if (free) return;
        // every line it now sits exactly on
        if (x + w / 2 == width / 2) guides.add(new Guide(true, width / 2, null));
        if (y + h / 2 == height / 2) guides.add(new Guide(false, height / 2, null));
        for (Hud.Element o : Hud.ELEMENTS) {
            if (o == e || !o.isEnabled()) continue;
            Config.HudPos q = o.pos();
            for (int at : new int[]{q.x, q.x + o.lastW}) if (at == x || at == x + w) guides.add(new Guide(true, at, o));
            if (q.x + o.lastW / 2 == x + w / 2) guides.add(new Guide(true, q.x + o.lastW / 2, o));
            for (int at : new int[]{q.y, q.y + o.lastH}) if (at == y || at == y + h) guides.add(new Guide(false, at, o));
            if (q.y + o.lastH / 2 == y + h / 2) guides.add(new Guide(false, q.y + o.lastH / 2, o));
        }
    }

    /** How far to move along one axis to land on the closest line (0 if none is within SNAP): edges to edges, middles to middles. */
    private int pull(Hud.Element e, int pos, int size, boolean xAxis) {
        int best = SNAP + 1;
        int screenMid = (xAxis ? width : height) / 2;
        best = closer(best, screenMid - (pos + size / 2));
        for (Hud.Element o : Hud.ELEMENTS) {
            if (o == e || !o.isEnabled()) continue;
            int start = xAxis ? o.pos().x : o.pos().y, len = xAxis ? o.lastW : o.lastH;
            for (int at : new int[]{start, start + len}) {
                best = closer(best, at - pos);
                best = closer(best, at - (pos + size));
            }
            best = closer(best, start + len / 2 - (pos + size / 2));
        }
        return Math.abs(best) <= SNAP ? best : 0;
    }

    private static int closer(int best, int d) { return Math.abs(d) < Math.abs(best) ? d : best; }

    private boolean inside(Hud.Element e, double mx, double my) {
        Config.HudPos p = e.pos();
        return mx >= p.x - 2 && mx <= p.x + e.lastW + 2 && my >= p.y - 2 && my <= p.y + e.lastH + 2;
    }

    private Hud.Element at(double mx, double my) {
        Hud.Element found = null;
        for (Hud.Element e : Hud.ELEMENTS) if (e.isEnabled() && e.shown && inside(e, mx, my)) found = e;
        return found;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        Hud.Element e = at(event.x(), event.y());
        if (e == null) return super.mouseClicked(event, doubled);
        if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) { e.pos().scale = 1f; Config.save(); return true; }
        held = e;
        grabX = (int) event.x() - e.pos().x;
        grabY = (int) event.y() - e.pos().y;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (held != null) { held = null; guides.clear(); Config.save(); return true; }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        Hud.Element e = at(mx, my);
        if (e == null) return false;
        Config.HudPos p = e.pos();
        p.scale = Math.max(0.3f, Math.min(4f, p.scale + (float) sy * 0.1f));
        Config.save();
        return true;
    }

    @Override
    public void onClose() {
        Hud.editing = false;
        Config.saveNow();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void removed() { Hud.editing = false; }
}
