package dev.meowgard.gui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.meowgard.core.Config;
import dev.meowgard.ravengard.Salvage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** /mg materials, drawn with Ravengard's own Cosmetics menu art from the server pack (his wish: "literally look like it"):
 *  background ui/menu/background/cosmetics.png, tiles = their locked ability diamond with the lock painted over (made at
 *  runtime, nothing of theirs is shipped), hover/wanted = their selection_diamond outline. Grid follows the background's
 *  dotted lattice: rows of 5 and 4 tiles, 36 px apart, rows 18 px apart. Hover = name + what salvages into it; click =
 *  want it (gold). Falls back to plain boxes when the pack isn't loaded. */
public class MaterialsScreen extends Screen {
    private static final String NS = "hypixel_ravengard";
    private static final Identifier BG = Identifier.fromNamespaceAndPath(NS, "textures/ui/menu/background/cosmetics.png");
    private static final Identifier SEL = Identifier.fromNamespaceAndPath(NS, "textures/ui/menu/overlay/selection_diamond.png");
    private static final Identifier BACK = Identifier.fromNamespaceAndPath(NS, "textures/ui/menu/button/back.png");
    private static final String[] BTN = {"back", "left", "right", "filter"};
    private static final java.util.Map<String, Identifier> PIC = new java.util.HashMap<>();   // our marker-free copies
    private static final Identifier TILE = Identifier.fromNamespaceAndPath("meowgard", "materials_tile");
    private static final Identifier BG_C = Identifier.fromNamespaceAndPath("meowgard", "materials_bg");
    private static final Identifier SEL_C = Identifier.fromNamespaceAndPath("meowgard", "materials_sel");
    private static final Identifier BACK_C = Identifier.fromNamespaceAndPath("meowgard", "materials_back");
    private static boolean tileMade, tileOk, bgOk, selOk, backOk;

    private List<String> mats = List.of();
    private final Set<String> craftShort = new HashSet<>();
    private List<String> shown = List.of();
    private int page, filter;   // filter 0 = all, 1..5 = Salvage.RARITIES
    private String query = "";
    private net.minecraft.client.gui.components.EditBox search;
    private boolean hasPack;

    public MaterialsScreen() { super(Component.literal("Materials")); }

    @Override
    protected void init() {
        mats = Salvage.materials();
        craftShort.clear();
        for (String m : mats) if (Salvage.wanted(m)) craftShort.add(m);
        var rm = Minecraft.getInstance().getResourceManager();
        hasPack = rm.getResource(BG).isPresent();
        if (!tileMade) {
            tileMade = true; tileOk = makeTile(); bgOk = copy(BG, BG_C); selOk = copy(SEL, SEL_C); backOk = copy(BACK, BACK_C);
            for (String b : BTN) for (String st : new String[]{"button", "hover"}) {
                Identifier to = Identifier.fromNamespaceAndPath("meowgard", "materials_" + st + "_" + b);
                if (copy(Identifier.fromNamespaceAndPath(NS, "textures/ui/menu/" + st + "/" + b + ".png"), to)) PIC.put(st + "/" + b, to);
            }
            for (String r : Salvage.RARITIES) {
                Identifier to = Identifier.fromNamespaceAndPath("meowgard", "materials_rarity_" + r.toLowerCase());
                if (copy(Identifier.fromNamespaceAndPath(NS, "textures/item/rarity/" + r.toLowerCase() + ".png"), to)) PIC.put("rarity/" + r, to);
            }
        }
        search = new net.minecraft.client.gui.components.EditBox(font, left() + 52, top() + 193, 74, 10, Component.literal("Search"));
        search.setBordered(false);
        search.setMaxLength(32);
        search.setTextColor(0xFFE6DCCB);
        search.setValue(query);
        search.setResponder(t -> { query = t; page = 0; refilter(); });
        addRenderableWidget(search);
        refilter();
    }

    /** Hypixel's pack shader hides GUI pictures that carry its yellow corner marks (0xFEFDxx / 0xFEFExx), so every
     *  picture is copied into our own texture with those pixels cleared (same as DungeonMap's frame). */
    private static boolean marker(int abgr) {
        int r = (abgr >> 16) & 0xFF, gg = (abgr >> 8) & 0xFF, b = abgr & 0xFF;   // NativeImage pixels are ARGB
        return r == 0xFE && (gg == 0xFD || gg == 0xFE) && b < 0x20;
    }

    private static boolean copy(Identifier from, Identifier to) {
        Minecraft mc = Minecraft.getInstance();
        var res = mc.getResourceManager().getResource(from);
        if (res.isEmpty()) return false;
        try (InputStream in = res.get().open()) {
            NativeImage t = NativeImage.read(in);
            for (int y = 0; y < t.getHeight(); y++) for (int x = 0; x < t.getWidth(); x++) if (marker(t.getPixel(x, y))) t.setPixel(x, y, 0);
            mc.getTextureManager().register(to, new DynamicTexture(() -> "meowgard " + to.getPath(), t));
            return true;
        } catch (Exception e) { return false; }
    }

    /** Their ability_locked diamond with the lock replaced by the plain face colour, and the size corner dots cleared. */
    private static boolean makeTile() {
        Minecraft mc = Minecraft.getInstance();
        var res = mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath(NS, "textures/ui/menu/button/ability_locked.png"));
        if (res.isEmpty()) return false;
        try (InputStream in = res.get().open()) {
            NativeImage t = NativeImage.read(in);
            int face = t.getPixel(16, 9);   // flat face pixel above the lock
            for (int y = 0; y < Math.min(36, t.getHeight()); y++)
                for (int x = 0; x < Math.min(34, t.getWidth()); x++) {
                    if (Math.abs(x - 16.5) + Math.abs(y - 17.5) < 11) t.setPixel(x, y, face);
                    else if (marker(t.getPixel(x, y))) t.setPixel(x, y, 0);   // yellow size marks
                }
            mc.getTextureManager().register(TILE, new DynamicTexture(() -> "meowgard materials tile", t));
            return true;
        } catch (Exception e) { return false; }
    }

    private void refilter() {
        String q = query.trim().toLowerCase();
        List<String> out = new ArrayList<>();
        for (String m : mats) {
            if (!q.isEmpty() && !m.toLowerCase().contains(q)) continue;
            if (filter > 0 && !Salvage.RARITIES.get(filter - 1).equals(Salvage.rarity(m))) continue;
            out.add(m);
        }
        shown = out;
        page = Math.max(0, Math.min(page, pages() - 1));
    }

    private int pages() { return Math.max(1, (shown.size() + PAGE - 1) / PAGE); }

    private int left() { return (width - 256) / 2; }
    /** Same spot as Hypixel's menus (his screenshot): their background sits 40 px above a 6-row chest screen. */
    private int top() { return (height - 222) / 2 - 40; }

    private static final int PAGE = 23;   // rows of 5, 4, 5, 4, 5
    private static final int ROWS = 5;
    private static final int[] ROW_START = {0, 5, 9, 14, 18};

    /** Index in the shown list of the material at screen row r, slot c, or -1. */
    private int index(int r, int c) {
        int i = page * PAGE + ROW_START[r] + c;
        return i < shown.size() ? i : -1;
    }

    private boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private boolean onPrev(double mx, double my) { return in(mx, my, left() + 150, top() + 160, 16, 18); }
    private boolean onNext(double mx, double my) { return in(mx, my, left() + 198, top() + 160, 16, 18); }
    private boolean onFilter(double mx, double my) { return in(mx, my, left() + 130, top() + 188, 88, 18); }

    private void button(GuiGraphicsExtractor g, String b, int x, int y, boolean hover) {
        Identifier id = PIC.get((hover && PIC.containsKey("hover/" + b) ? "hover/" : "button/") + b);
        if (id == null) return;
        boolean hv = hover && PIC.containsKey("hover/" + b);
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, 16, 18, hv ? 16 : 32, hv ? 18 : 32);
    }

    private int cx(int r, int c) { return left() + (r % 2 == 0 ? 56 : 74) + c * 36; }
    private int cy(int r) { return top() + 74 + r * 18; }

    private int[] at(double mx, double my) {
        for (int r = 0; r < ROWS; r++)
            for (int c = 0; c < (r % 2 == 0 ? 5 : 4); c++)
                if (index(r, c) >= 0 && Math.abs(mx - cx(r, c)) + Math.abs(my - cy(r) - 0.5) <= 15) return new int[]{r, c};
        return null;
    }

    private boolean onBack(double mx, double my) { int x = left(), y = top(); return mx >= x + 39 && mx < x + 73 && my >= y + 162 && my < y + 176; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        int L = left(), T = top();
        if (bgOk) g.blit(RenderPipelines.GUI_TEXTURED, BG_C, L, T, 0f, 0f, 256, 256, 256, 256);
        else { g.fill(L + 32, T + 36, L + 224, T + 182, 0xFF2B2D3D); g.fill(L + 93, T + 33, L + 163, T + 51, 0xFF5B4334); }
        g.centeredText(font, Component.literal("Materials"), L + 128, T + 38, 0xFFE6DCCB);
        // bottom bar: back arrow (left box), page + hint (right box)
        button(g, "back", L + 48, T + 160, onBack(mx, my));
        button(g, "left", L + 150, T + 160, onPrev(mx, my) && page > 0);
        button(g, "right", L + 198, T + 160, onNext(mx, my) && page < pages() - 1);
        g.centeredText(font, Component.literal((page + 1) + "/" + pages()), L + 182, T + 165, 0xFF9A9CB0);
        // search + rarity filter under the frame, in the same stone colours
        g.fill(L + 38, T + 187, L + 128, T + 205, 0xFF17181F);
        g.fill(L + 39, T + 188, L + 127, T + 204, search.isFocused() ? 0xFF3B3E4E : 0xFF2B2D3D);
        g.text(font, "\u2315", L + 42, T + 192, 0xFF9A9CB0, false);
        if (query.isEmpty() && !search.isFocused()) g.text(font, "Search...", L + 52, T + 193, 0xFF6D7186, false);
        g.fill(L + 130, T + 187, L + 218, T + 205, 0xFF17181F);
        g.fill(L + 131, T + 188, L + 217, T + 204, onFilter(mx, my) ? 0xFF3B3E4E : 0xFF2B2D3D);
        button(g, "filter", L + 133, T + 187, onFilter(mx, my));
        pill(g, filter == 0 ? "ALL" : Salvage.RARITIES.get(filter - 1), L + 152, T + 190);

        var want = Config.get().ravengard.wantedMats;
        int[] hov = at(mx, my);
        for (int r = 0; r < ROWS; r++)
            for (int c = 0; c < (r % 2 == 0 ? 5 : 4); c++) {
                int i = index(r, c);
                if (i < 0) continue;
                int x = cx(r, c), y = cy(r);
                String m = shown.get(i);
                if (tileOk) g.blit(RenderPipelines.GUI_TEXTURED, TILE, x - 17, y - 17, 0f, 0f, 34, 36, 64, 64);
                else g.fill(x - 10, y - 10, x + 10, y + 10, 0xFF555869);
                var pic = Salvage.packIcon(m);
                if (pic != null) g.blit(RenderPipelines.GUI_TEXTURED, pic, x - 8, y - 7, 0f, 0f, 16, 16, 16, 16);
                else {
                    ItemStack icon = Salvage.icon(m);
                    if (icon != null) g.item(icon, x - 8, y - 7);
                    else g.centeredText(font, Component.literal(m.substring(0, Math.min(2, m.length()))), x, y - 3, 0xFFE6DCCB);
                }
                boolean h = hov != null && hov[0] == r && hov[1] == c;
                int col = want.contains(m) ? 0xFFFFC23D : craftShort.contains(m) ? 0xFF6BE07A : h ? 0xFFFFFFFF : 0;
                if (col != 0 && selOk) g.blit(RenderPipelines.GUI_TEXTURED, SEL_C, x - 17, y - 17, 0f, 0f, 34, 36, 64, 64, col);
            }
        if (hov != null) {
            String m = shown.get(index(hov[0], hov[1]));
            List<Component> tip = new ArrayList<>();
            ItemStack real = Salvage.stack(m);
            Identifier style = null;
            if (real != null && minecraft.level != null) {
                tip.addAll(real.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(minecraft.level), minecraft.player, net.minecraft.world.item.TooltipFlag.NORMAL));
                style = real.get(net.minecraft.core.component.DataComponents.TOOLTIP_STYLE);
            } else {
                tip.add(Component.literal("§f" + m));
                String rar = Salvage.rarity(m);
                Component pillLine = Salvage.rarityLine(rar);
                if (pillLine != null) tip.add(pillLine);
                else if (rar != null) tip.add(Component.literal("§7" + rar));
            }
            List<String> src = Salvage.sources(m);
            if (src.isEmpty()) tip.add(Component.literal("§7No item known to give it yet."));
            else { tip.add(Component.literal("§7Salvaged from:")); for (String s : src) tip.add(Component.literal("§8 - §f" + s)); }
            tip.add(Component.literal(want.contains(m) ? "§6★ Wanted §8(click to stop)" : craftShort.contains(m) ? "§aNeeded for a tracked craft" : "§8Click to want it"));
            if (style != null) g.setComponentTooltipForNextFrame(font, tip, mx, my, style);
            else g.setComponentTooltipForNextFrame(font, tip, mx, my);
        } else if (onBack(mx, my)) g.setComponentTooltipForNextFrame(font, List.of(Component.literal("Close")), mx, my);
        else if (onFilter(mx, my)) g.setComponentTooltipForNextFrame(font, List.of(Component.literal("Rarity: " + (filter == 0 ? "All" : Salvage.RARITIES.get(filter - 1))),
                Component.literal("§8Left click: next  ·  Right click: back"), Component.literal("§8Rarity is learned when you see the material")), mx, my);
        super.extractRenderState(g, mx, my, pt);
    }

    /** Ravengard's rarity tag look (his screenshots: COMMON grey with a light edge, UNCOMMON green, RARE blue). */
    private void pill(GuiGraphicsExtractor g, String r, int x, int y) {
        Component own = Salvage.rarityLine(r);
        if (own != null) { g.text(font, own, x, y + 2, 0xFFFFFFFF, false); return; }   // Hypixel's exact pill
        int bg, edge;
        switch (r) {
            case "UNCOMMON" -> { bg = 0xFF2E8B3E; edge = 0xFF6FE07F; }
            case "RARE" -> { bg = 0xFF2D5FC2; edge = 0xFF7FA8FF; }
            case "EPIC" -> { bg = 0xFF7A2FC2; edge = 0xFFC08BFF; }
            case "LEGENDARY" -> { bg = 0xFFB86F10; edge = 0xFFFFD27F; }
            default -> { bg = 0xFF434A5E; edge = 0xFFBFC3D0; }
        }
        int w = font.width(r) + 5, h = 12;
        g.fill(x + 1, y, x + w - 1, y + h, edge);
        g.fill(x, y + 1, x + w, y + h - 1, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        g.text(font, r, x + 3, y + 2, 0xFFFFFFFF, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        if (onBack(e.x(), e.y())) { onClose(); return true; }
        if (onPrev(e.x(), e.y())) { page = Math.max(0, page - 1); return true; }
        if (onNext(e.x(), e.y())) { page = Math.min(pages() - 1, page + 1); return true; }
        if (onFilter(e.x(), e.y())) { filter = (filter + (e.button() == 1 ? 5 : 1)) % 6; page = 0; refilter(); return true; }
        int[] h = at(e.x(), e.y());
        if (h == null) return super.mouseClicked(e, doubled);
        String m = shown.get(index(h[0], h[1]));
        var want = Config.get().ravengard.wantedMats;
        if (!want.remove(m)) want.add(m);
        Config.save();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        page = Math.max(0, Math.min(pages() - 1, page + (sy < 0 ? 1 : -1)));
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    public static void open() { Minecraft mc = Minecraft.getInstance(); mc.execute(() -> mc.gui.setScreen(new MaterialsScreen())); }
}
