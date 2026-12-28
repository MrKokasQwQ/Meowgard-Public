package dev.meowgard.core;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Every on-screen overlay of the mod. Each one is a box at a saved position and scale that
 * draws itself; /meowgard gui opens the editor where they are dragged around.
 */
public final class Hud {
    public interface Drawer {
        /** Draw at 0,0 (already translated and scaled). Return the size drawn, for the editor. */
        int[] draw(GuiGraphicsExtractor g, boolean preview);
    }

    public static final class Element {
        public final String id, name;
        final int defX, defY;
        final BooleanSupplier enabled;
        final Drawer drawer;
        public int lastW = 60, lastH = 10;
        /** Shown off SkyBlock too (Spotify). */
        public boolean anywhere = false;
        /** Grows from its middle: the centre stays put when the text gets longer or shorter. */
        public boolean centered = false;
        private float cx = Float.NaN;
        private int setX = Integer.MIN_VALUE, setY = Integer.MIN_VALUE, by = -1;
        private boolean measured;
        /** It drew something last time (the editor only grabs what's on screen). */
        public boolean shown;
        Element(String id, String name, int x, int y, BooleanSupplier enabled, Drawer drawer) {
            this.id = id; this.name = name; this.defX = x; this.defY = y; this.enabled = enabled; this.drawer = drawer;
        }
        public Config.HudPos pos() {
            return Config.get().hud.computeIfAbsent(id, k -> new Config.HudPos(defX, defY));
        }
        public boolean isEnabled() { return enabled.getAsBoolean(); }
        public void draw(GuiGraphicsExtractor g, boolean preview) {
            Config.HudPos p = pos();
            g.pose().pushMatrix();
            g.pose().translate(p.x, p.y);
            g.pose().scale(p.scale, p.scale);
            dev.meowgard.gui.Look.hudText = true;   // HUD text in the menu font
            dev.meowgard.gui.Look.hudScale = p.scale;
            int[] size;
            try { size = drawer.draw(g, preview); } finally { dev.meowgard.gui.Look.hudText = false; }
            g.pose().popMatrix();
            shown = size != null;
            if (size != null) {
                int nw = Math.round(size[0] * p.scale), nh = Math.round(size[1] * p.scale);
                // in the bottom half of the screen a HUD grows upward (its bottom edge stays put)
                int sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
                if (!measured) {   // first draw since launch: its real size, nothing to move by yet
                    measured = true;
                    lastW = nw; lastH = nh; setX = p.x; setY = p.y;
                    cx = p.x + nw / 2f; by = p.y + nh;
                    return;
                }
                if (!centered && lastH > 0 && p.y + lastH / 2 > sh / 2) {   // (centred ones keep their top: new lines go under)
                    if (p.y != setY || by < 0) by = p.y + lastH;   // first time, or moved in the editor
                    if (nh != lastH) { p.y = Math.max(0, by - nh); Config.save(); }
                    setY = p.y;
                } else by = -1;
                if (centered && lastW > 0) {
                    if (p.x != setX || Float.isNaN(cx)) cx = p.x + lastW / 2f;   // first time, or moved in the editor
                    if (nw != lastW) { p.x = Math.round(cx - nw / 2f); Config.save(); }
                    setX = p.x;
                }
                lastW = nw; lastH = nh;
            }
        }
    }

    public static final List<Element> ELEMENTS = new ArrayList<>();
    public static boolean editing = false;

    private Hud() {}

    public static Element add(String id, String name, int x, int y, BooleanSupplier enabled, Drawer drawer) {
        Element e = new Element(id, name, x, y, enabled, drawer);
        ELEMENTS.add(e);
        return e;
    }

    /** A plain list of text lines with an optional dark backdrop. */
    public static Element addLines(String id, String name, int x, int y, BooleanSupplier enabled, Supplier<List<Component>> lines, Supplier<List<Component>> previewLines) {
        Element[] self = new Element[1];
        return self[0] = add(id, name, x, y, enabled, (g, preview) -> {
            List<Component> l = preview ? previewLines.get() : lines.get();
            if (l == null || l.isEmpty()) return null;
            Font font = Minecraft.getInstance().font;
            int w = 0;
            for (Component c : l) w = Math.max(w, font.width(c));
            if (id.startsWith("rg_") || id.equals("run_profit")) {   // Ravengard HUDs: one look (RgStyle), title line gold
                int h = l.size() * 10 - 1;
                dev.meowgard.ravengard.RgStyle.panel(g, 4, 4, w, h);
                for (int i = 0; i < l.size(); i++) {
                    int lx = self[0] != null && self[0].centered ? 4 + (w - font.width(l.get(i))) / 2 : 4;
                    g.text(font, l.get(i), lx, 4 + i * 10, i == 0 ? dev.meowgard.ravengard.RgStyle.GOLD : 0xFFFFFFFF, true);
                }
                return new int[]{w + 8, h + 8};
            }
            int sw = dev.meowgard.gui.Theme.starW();
            w += 13 + sw;
            int h = l.size() * 10 + 6;
            dev.meowgard.gui.Theme.panel(g, 0, 0, w, h);
            for (int i = 0; i < l.size(); i++) {
                int lw = font.width(l.get(i)) + sw;
                int lx = self[0] != null && self[0].centered ? (w - lw) / 2 : 7;   // centred HUDs centre each line
                dev.meowgard.gui.Theme.star(g, lx, 4 + i * 10, dev.meowgard.gui.Theme.HUD_EDGE);
                g.text(font, l.get(i), lx + sw, 4 + i * 10, 0xFFFFFFFF, true);
            }
            return new int[]{w, h};
        });
    }

    public static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.SLEEP, Identifier.fromNamespaceAndPath("meowgard", "hud"), (g, tick) -> {
            Minecraft mc = Minecraft.getInstance();
            if (editing || mc.player == null || mc.gui.hud.isHidden() || Access.locked) return;
            boolean sb = true;
            for (Element e : ELEMENTS) {
                if (!e.isEnabled() || (!sb && !e.anywhere)) continue;
                try { e.draw(g, false); } catch (Exception ex) { Meow.LOG.debug("hud {} failed", e.id, ex); }
            }
        });
    }
}
