package dev.meowguard.gui;

import dev.meowguard.core.Config;
import dev.meowguard.cosmetics.Cosmetics;
import dev.meowguard.mixin.InventoryScreenAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * A box in the menu showing you wearing the option shown. ‹ › flip through them; drag to turn,
 * scroll to zoom, Shift+scroll to resize the ears / lengthen the tail. Turns slowly on its own when left alone.
 */
public final class PreviewBox implements Row.Custom {
    /** Per cosmetic, so turning and zoom survive the page being rebuilt. */
    private static final class View { float yaw, pitch = 8, zoom = 1; long touched; long last = System.currentTimeMillis(); }
    private static final Map<Cosmetics.Kind, View> VIEWS = new EnumMap<>(Cosmetics.Kind.class);

    private final Cosmetics.Kind kind;
    private final String[] names;
    private final IntSupplier get;
    private final IntConsumer set;
    private final View v;
    private int bx, by, bw, bh, offset;

    /** Where this list starts in the cosmetic's full list (the slimes come after the cats). */
    public PreviewBox offset(int o) { offset = o; return this; }

    public PreviewBox(Cosmetics.Kind kind, String[] names, IntSupplier get, IntConsumer set) {
        this.kind = kind;
        this.names = names;
        this.get = get;
        this.set = set;
        this.v = VIEWS.computeIfAbsent(kind, k -> {
            View n = new View();
            if (k == Cosmetics.Kind.CAPE || k == Cosmetics.Kind.TAIL) n.yaw = 180;
            return n;
        });
    }

    @Override public int height() { return 132; }

    private int index() { return Math.floorMod(get.getAsInt(), names.length); }

    @Override
    public void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        bx = x; by = y; bw = w; bh = h - 8;
        long now = System.currentTimeMillis();
        if (now - v.touched > 3000) v.yaw += (now - v.last) * 0.025f;   // turn slowly when left alone
        v.last = now;
        Look.rr(g, x, y, w, bh, 8, Look.alpha(0xFF000000, 0x30));
        if (mc.player == null) {
            String s = "Join a world to see the preview";
            g.text(mc.font, MenuScreen.t(s), x + (w - mc.font.width(s)) / 2, y + bh / 2 - 4, Look.SUB, false);
        } else {
            Cosmetics.preview(kind, index() + offset);
            EntityRenderState st;
            try { st = InventoryScreenAccess.meowguard$extract(mc.player); } finally { Cosmetics.preview(null, 0); }
            if (st instanceof LivingEntityRenderState ls) {
                ls.bodyRot = 180 + v.yaw;
                ls.yRot = 0;
                ls.xRot = 0;
                ls.boundingBoxWidth /= ls.scale;
                ls.boundingBoxHeight /= ls.scale;
                ls.scale = 1;
            }
            int area = bh - 18;
            float focus, size;
            switch (kind) {
                case EARS -> { focus = 1.8f; size = area / 1.15f; }
                case TAIL -> { focus = 0.85f; size = area / 1.6f; }
                case PET -> { focus = 1.45f; size = area / 1.9f; }
                case AURA -> { focus = 1.0f; size = area / 2.6f; }
                default -> { focus = 0.95f; size = area / 2.1f; }
            }
            Quaternionf cam = new Quaternionf().rotateX((float) Math.toRadians(v.pitch));
            Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(cam);
            g.entity(st, size * v.zoom, new Vector3f(0, focus, 0), pose, cam, x + 2, y + 16, x + w - 2, y + bh - 2);
        }
        String name = names[index()] + (kind == Cosmetics.Kind.CAPE && index() == 3 && Config.get().cosmetics.capeFile.isEmpty() ? " (pick one below)" : "");
        g.text(mc.font, MenuScreen.b(name), x + (w - mc.font.width(MenuScreen.b(name))) / 2, y + 6, Look.TXT, false);
        String count = (index() + 1) + " / " + names.length;
        g.text(mc.font, MenuScreen.t(count), x + w - 10 - mc.font.width(count), y + 6, Look.SUB, false);
        String help = "Drag: turn · Scroll: zoom" + (kind == Cosmetics.Kind.EARS ? " · Shift+scroll: size" : kind == Cosmetics.Kind.TAIL ? " · Shift+scroll: length" : "");
        g.text(mc.font, MenuScreen.t(help), x + 8, y + bh - 11, Look.alpha(Look.SUB, 0x90), false);
        arrow(g, x + 8, y + bh / 2 - 9, in(mx, my, x + 8, y + bh / 2 - 9, 18, 18), false);
        arrow(g, x + w - 26, y + bh / 2 - 9, in(mx, my, x + w - 26, y + bh / 2 - 9, 18, 18), true);
    }

    /** A round button with a drawn chevron, so it sits exactly in the middle. */
    private static void arrow(GuiGraphicsExtractor g, int x, int y, boolean over, boolean right) {
        Look.rr(g, x, y, 18, 18, 9, over ? Look.ACC : Look.alpha(0xFF000000, 0x50));
        int cx = x + 9, cy = y + 9;
        for (int i = -3; i <= 3; i++) {
            int dx = (3 - Math.abs(i)) - 1;
            int px = right ? cx - 1 + dx : cx - dx;
            g.fill(px - 1, cy + i, px + 1, cy + i + 1, 0xFFFFFFFF);
        }
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    @Override
    public boolean click(double mx, double my, int x, int y, int w, int h, int button) {
        int b = h - 8;
        boolean prev = in(mx, my, x + 8, y + b / 2 - 9, 18, 18), next = in(mx, my, x + w - 26, y + b / 2 - 9, 18, 18);
        if (!prev && !next) { v.touched = System.currentTimeMillis(); return false; }   // anywhere else: grab to turn
        set.accept(Math.floorMod(index() + (prev ? -1 : 1), names.length));
        return true;
    }

    @Override
    public void drag(double dx, double dy) {
        v.touched = System.currentTimeMillis();
        v.yaw += (float) dx * 1.5f;
        v.pitch = Math.max(-40, Math.min(60, v.pitch + (float) dy * 0.8f));
    }

    @Override
    public boolean scroll(double amount, boolean shift) {
        v.touched = System.currentTimeMillis();
        Config.Cosmetics c = Config.get().cosmetics;
        if (shift && kind == Cosmetics.Kind.EARS) { c.earSize = Math.max(40, Math.min(250, c.earSize + (amount > 0 ? 10 : -10))); return true; }
        if (shift && kind == Cosmetics.Kind.TAIL) { c.tailLength = Math.max(3, Math.min(20, c.tailLength + (amount > 0 ? 1 : -1))); return true; }
        v.zoom = Math.max(0.5f, Math.min(4f, v.zoom * (amount > 0 ? 1.12f : 1 / 1.12f)));
        return true;
    }
}
