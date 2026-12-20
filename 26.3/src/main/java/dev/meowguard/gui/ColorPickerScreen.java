package dev.meowguard.gui;

import dev.meowguard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * Pick a colour: a saturation / brightness square, a hue bar, a hex box and some presets. It changes live (the menu
 * behind shows it); Cancel puts the old colour back.
 */
public class ColorPickerScreen extends Screen {
    private static final int[] PRESETS = {0xE58CFF, 0xFF7FA2, 0xFF5A5F, 0xFF9F43, 0xFECA57, 0x1DD1A1,
        0x48DBFB, 0x54A0FF, 0x7C5CFF, 0x1E1B2E, 0x2F3640, 0xF5F6FA};
    private static final int W = 270, H = 178, SQ = 110;

    private final Screen parent;
    private final int old;
    private final IntConsumer set;
    private float hue, sat, val;
    private EditBox hex;
    private int dragging = 0;   // 1 square, 2 hue bar

    public ColorPickerScreen(Screen parent, String what, int rgb, IntConsumer set) {
        super(Component.literal(what));
        this.parent = parent;
        this.old = rgb & 0xFFFFFF;
        this.set = set;
        fromRgb(old);
    }

    private int x() { return (width - W) / 2; }
    private int y() { return (height - H) / 2; }
    private int sqX() { return x() + 14; }
    private int sqY() { return y() + 34; }
    private int hueX() { return sqX() + SQ + 8; }

    private void fromRgb(int rgb) {
        float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        val = max;
        sat = max == 0 ? 0 : d / max;
        if (d == 0) hue = 0;
        else if (max == r) hue = (((g - b) / d) % 6 + 6) % 6 / 6f;
        else if (max == g) hue = ((b - r) / d + 2) / 6f;
        else hue = ((r - g) / d + 4) / 6f;
    }

    /** Hue, saturation, brightness (0-1) to RGB. */
    static int hsb(float h, float s, float v) {
        float c = v * s, x = c * (1 - Math.abs((h * 6) % 2 - 1)), m = v - c;
        float r, g, b;
        int seg = (int) (h * 6) % 6;
        switch (seg) {
            case 0 -> { r = c; g = x; b = 0; }
            case 1 -> { r = x; g = c; b = 0; }
            case 2 -> { r = 0; g = c; b = x; }
            case 3 -> { r = 0; g = x; b = c; }
            case 4 -> { r = x; g = 0; b = c; }
            default -> { r = c; g = 0; b = x; }
        }
        return (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8) | Math.round((b + m) * 255);
    }

    private int rgb() { return hsb(hue, sat, val) & 0xFFFFFF; }

    private void changed(boolean fromBox) {
        int c = rgb();
        set.accept(c);
        if (!fromBox && hex != null) hex.setValue(String.format(Locale.ROOT, "#%06X", c));
    }

    @Override
    protected void init() {
        int rx = hueX() + 22, rw = x() + W - 14 - rx;
        hex = new EditBox(font, rx, sqY() + 44, rw, 16, Component.literal("Hex"));
        hex.setMaxLength(7);
        hex.setValue(String.format(Locale.ROOT, "#%06X", rgb()));
        hex.setResponder(s -> {
            String v = s.trim().replace("#", "");
            if (v.matches("[0-9a-fA-F]{6}")) { fromRgb(Integer.parseInt(v, 16)); changed(true); }
        });
        addRenderableWidget(hex);
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> close(true)).bounds(x() + W - 14 - 60, y() + H - 26, 60, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> close(false)).bounds(x() + W - 14 - 126, y() + H - 26, 60, 18).build());
    }

    private void close(boolean keep) {
        if (!keep) set.accept(old);
        Config.save();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void onClose() { close(true); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        Look.window(g, x(), y(), W, H);
        g.text(font, MenuScreen.b(title.getString()), x() + 14, y() + 12, Look.TXT, false);
        int sx = sqX(), sy = sqY();
        // saturation (left to right) and brightness (top to bottom) for this hue
        for (int i = 0; i < SQ; i++) {
            int top = 0xFF000000 | hsb(hue, i / (float) (SQ - 1), 1f);
            g.fillGradient(sx + i, sy, sx + i + 1, sy + SQ, top, 0xFF000000);
        }
        g.outline(sx - 1, sy - 1, SQ + 2, SQ + 2, Look.LINE);
        int kx = sx + Math.round(sat * (SQ - 1)), ky = sy + Math.round((1 - val) * (SQ - 1));
        Look.rr(g, kx - 3, ky - 3, 7, 7, 3.5f, 0xFFFFFFFF);
        Look.rr(g, kx - 2, ky - 2, 5, 5, 2.5f, 0xFF000000 | rgb());
        // hue bar
        int hx = hueX();
        for (int i = 0; i < SQ; i++) g.fill(hx, sy + i, hx + 12, sy + i + 1, 0xFF000000 | hsb(i / (float) SQ, 1f, 1f));
        g.outline(hx - 1, sy - 1, 14, SQ + 2, Look.LINE);
        int hy = sy + Math.round(hue * (SQ - 1));
        g.fill(hx - 2, hy - 1, hx + 14, hy + 2, 0xFFFFFFFF);
        // preview, hex and presets
        int rx = hx + 22, rw = x() + W - 14 - rx;
        Look.box(g, rx, sy, rw, 36, 6, 0xFF000000 | rgb(), Look.LINE);
        g.text(font, MenuScreen.t("Hex"), rx, sy + 66, Look.SUB, false);
        int pw = (rw - 5 * 4) / 6;
        for (int i = 0; i < PRESETS.length; i++) {
            int px = rx + (i % 6) * (pw + 4), py = sy + 78 + (i / 6) * (pw + 4);
            boolean over = mx >= px && mx < px + pw && my >= py && my < py + pw;
            Look.box(g, px, py, pw, pw, 3, 0xFF000000 | PRESETS[i], over ? 0xFFFFFFFF : Look.LINE);
        }
        super.extractRenderState(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        double mx = e.x(), my = e.y();
        int sx = sqX(), sy = sqY(), hx = hueX();
        if (mx >= sx && mx < sx + SQ && my >= sy && my < sy + SQ) { dragging = 1; pick(mx, my); return true; }
        if (mx >= hx - 2 && mx < hx + 14 && my >= sy && my < sy + SQ) { dragging = 2; pick(mx, my); return true; }
        int rx = hx + 22, rw = x() + W - 14 - rx, pw = (rw - 5 * 4) / 6;
        for (int i = 0; i < PRESETS.length; i++) {
            int px = rx + (i % 6) * (pw + 4), py = sy + 78 + (i / 6) * (pw + 4);
            if (mx >= px && mx < px + pw && my >= py && my < py + pw) { fromRgb(PRESETS[i]); changed(false); return true; }
        }
        return super.mouseClicked(e, doubled);
    }

    private void pick(double mx, double my) {
        int sx = sqX(), sy = sqY();
        if (dragging == 1) {
            sat = (float) Math.max(0, Math.min(1, (mx - sx) / (SQ - 1)));
            val = (float) Math.max(0, Math.min(1, 1 - (my - sy) / (SQ - 1)));
        } else if (dragging == 2) hue = (float) Math.max(0, Math.min(0.999, (my - sy) / (SQ - 1)));
        changed(false);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging != 0) { pick(e.x(), e.y()); return true; }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (dragging != 0) { dragging = 0; Config.save(); return true; }
        return super.mouseReleased(e);
    }
}
