package dev.meowguard.ravenguard;

import com.mojang.blaze3d.platform.NativeImage;
import dev.meowguard.core.Config;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ravenguard draws its health and stamina bars as one line of the sidebar, each piece tagged by its colour
 * (#FEFD04 health "130/312", #FEFD06 stamina "100/100"; the server pack's shader puts them in place). With the option on,
 * those two pieces are left out of that line, and drawn instead as hearts (10 hearts, each 10% of your health) and a
 * hunger bar (10 drumsticks, each 10% of your stamina), with the numbers in small text above.
 *
 * <p>The heart and food pictures come from your own resource packs (hardcore hearts first, then normal ones), else the
 * game's own hardcore hearts and food; Ravenguard's server pack is skipped (it hides them). Only reads and draws:
 * nothing is sent.
 */
public final class VanillaBars {
    private VanillaBars() {}

    private static final int HEALTH = 0xFEFD04, STAMINA = 0xFEFD06;
    private static final Pattern NUMBERS = Pattern.compile("^\\s*(\\d+)\\s*/\\s*(\\d+)\\s*$");

    private static int hp, hpMax, stamina, staminaMax;
    private static long seenAt;
    /** The sidebar team holding Ravenguard's HUD line, and its last prefix filtered. */
    private static PlayerTeam hudTeam;
    private static Component cachedFrom, cachedOut;
    private static int tick;

    public static boolean on() { return Config.get().ravenguard.vanillaBars; }

    public static void init() {
        // Ravenguard's red and green bars are the game's own hearts and hunger, reskinned by its server pack: hidden while on
        HudElementRegistry.replaceElement(VanillaHudElements.HEALTH_BAR, old -> (g, delta) -> { if (!active()) old.extractRenderState(g, delta); });
        HudElementRegistry.replaceElement(VanillaHudElements.FOOD_BAR, old -> (g, delta) -> { if (!active()) old.extractRenderState(g, delta); });
        // the green stamina bar is the experience bar (its progress follows your stamina)
        HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, old -> (g, delta) -> { if (!active()) old.extractRenderState(g, delta); });
        HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, old -> (g, delta) -> { if (!active()) old.extractRenderState(g, delta); });
        // the numbers: own HUD elements, moved and resized in /mg gui
        dev.meowguard.core.Hud.add("rg_health", "Health Number", 0, 0, VanillaBars::numbersOn, (g, preview) -> number(g, preview, "240/240", hp + "/" + hpMax, 0xFFFF5555));
        dev.meowguard.core.Hud.add("rg_stamina", "Stamina Number", 0, 0, () -> numbersOn() && (staminaMax > 0 || dev.meowguard.core.Hud.editing),
            (g, preview) -> number(g, preview, "100/100", stamina + "/" + staminaMax, 0xFF55FF55));
        HudElementRegistry.attachElementAfter(VanillaHudElements.HEALTH_BAR, Identifier.fromNamespaceAndPath("meowguard", "vanilla_bars"), (g, delta) -> draw(g));
    }

    private static boolean numbersOn() {
        return on() && Config.get().ravenguard.barNumbers && (active() || dev.meowguard.core.Hud.editing);
    }

    private static int[] number(GuiGraphicsExtractor g, boolean preview, String example, String text, int color) {
        var font = Minecraft.getInstance().font;
        String s = preview || !active() ? example : text;
        g.text(font, s, 0, 0, color, true);
        return new int[]{font.width(s), 9};
    }

    /** First time: the numbers go just above the hearts (left) and the hunger bar (right). */
    private static void placeNumbers(Minecraft mc) {
        var hud = Config.get().hud;
        if (hud.containsKey("rg_health") && hud.containsKey("rg_stamina")) return;
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        hud.putIfAbsent("rg_health", new Config.HudPos(w / 2 - 91, h - 49));
        hud.putIfAbsent("rg_stamina", new Config.HudPos(w / 2 + 91 - mc.font.width("100/100"), h - 49));
        Config.save();
    }

    // ------------------------------------------------------------------ reading (twice a second)

    public static void tick(Minecraft mc) {
        if (++tick % 10 != 0) return;
        if (!on() || mc.level == null) { hudTeam = null; return; }
        PlayerTeam found = null;
        for (PlayerTeam team : mc.level.getScoreboard().getPlayerTeams()) {
            int[] v = read(team.getPlayerPrefix());
            if (v != null) {
                found = team;
                hp = v[0]; hpMax = v[1];
                if (v[2] >= 0) { stamina = v[2]; staminaMax = v[3]; }
                seenAt = System.currentTimeMillis();
                break;
            }
        }
        hudTeam = found;
        Textures.check(mc);
        placeNumbers(mc);
    }

    /** {hp, max, stamina, max} from the pieces with those colours (stamina -1 if missing), or null. */
    private static int[] read(Component c) {
        int[] out = {-1, -1, -1, -1};
        c.visit((style, text) -> {
            TextColor col = style.getColor();
            if (col == null) return Optional.empty();
            int slot = col.getValue() == HEALTH ? 0 : col.getValue() == STAMINA ? 2 : -1;
            if (slot < 0 || out[slot] >= 0) return Optional.empty();
            Matcher m = NUMBERS.matcher(text);
            if (m.matches()) { out[slot] = Integer.parseInt(m.group(1)); out[slot + 1] = Integer.parseInt(m.group(2)); }
            return Optional.empty();
        }, Style.EMPTY);
        return out[0] >= 0 && out[1] > 0 ? out : null;
    }

    private static boolean active() { return on() && hudTeam != null && System.currentTimeMillis() - seenAt < 3000; }

    // ------------------------------------------------------------------ hiding Ravenguard's two bars (Hud mixin)

    /** The sidebar line as the game built it; Ravenguard's HUD line comes back without the health and stamina pieces. */
    public static Component filterLine(Team team, MutableComponent line) {
        if (!active() || team != hudTeam) return line;
        if (line == cachedFrom || (cachedFrom != null && cachedOut != null && line.equals(cachedFrom))) return cachedOut;
        cachedFrom = line;
        Component out = strip(line);
        cachedOut = out == null ? Component.empty() : out;
        return cachedOut;
    }

    private static Component strip(Component c) {
        TextColor col = c.getStyle().getColor();
        if (col != null && (col.getValue() == HEALTH || col.getValue() == STAMINA)) return null;
        MutableComponent copy = MutableComponent.create(c.getContents()).setStyle(c.getStyle());
        for (Component s : c.getSiblings()) {
            Component f = strip(s);
            if (f != null) copy.append(f);
        }
        return copy;
    }

    // ------------------------------------------------------------------ drawing

    private static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!active() || mc.player == null || mc.gui.hud.isHidden() || mc.player.isSpectator()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int left = w / 2 - 91, right = w / 2 + 91, y = h - 33;   // where the hidden XP bar was: just above the hotbar
        // hearts, left to right; each half heart is 5% of your health
        int halves = hp <= 0 ? 0 : (int) Math.ceil(hp * 20.0 / hpMax);
        for (int i = 0; i < 10; i++) {
            int x = left + i * 8;
            Textures.blit(g, Textures.HEART_EMPTY, x, y);
            if (halves >= i * 2 + 2) Textures.blit(g, Textures.HEART_FULL, x, y);
            else if (halves == i * 2 + 1) Textures.blit(g, Textures.HEART_HALF, x, y);
        }
        // stamina as the hunger bar, right to left like vanilla's
        if (staminaMax > 0) {
            int sh = stamina <= 0 ? 0 : (int) Math.ceil(stamina * 20.0 / staminaMax);
            for (int i = 0; i < 10; i++) {
                int x = right - i * 8 - 9;
                Textures.blit(g, Textures.FOOD_EMPTY, x, y);
                if (sh >= i * 2 + 2) Textures.blit(g, Textures.FOOD_FULL, x, y);
                else if (sh == i * 2 + 1) Textures.blit(g, Textures.FOOD_HALF, x, y);
            }
        }
    }

    // ------------------------------------------------------------------ the pictures

    /** Heart and food pictures read straight from your packs (not the server's), loaded again when your packs change. */
    static final class Textures {
        static final Identifier HEART_EMPTY = id("heart_empty"), HEART_FULL = id("heart_full"), HEART_HALF = id("heart_half"),
            FOOD_EMPTY = id("food_empty"), FOOD_FULL = id("food_full"), FOOD_HALF = id("food_half");
        private static final int[][] SIZE = new int[6][];
        private static final Identifier[] IDS = {HEART_EMPTY, HEART_FULL, HEART_HALF, FOOD_EMPTY, FOOD_FULL, FOOD_HALF};
        private static String packsLoaded = null;

        private static Identifier id(String n) { return Identifier.fromNamespaceAndPath("meowguard", "vanilla_bars/" + n); }

        static void check(Minecraft mc) {
            List<Pack> selected = new ArrayList<>(mc.getResourcePackRepository().getSelectedPacks());
            StringBuilder key = new StringBuilder();
            for (Pack p : selected) key.append(p.getId()).append('|');
            if (key.toString().equals(packsLoaded)) return;
            packsLoaded = key.toString();
            load(mc, selected);
        }

        private static boolean yours(Pack p) {
            String id = p.getId();
            return !id.startsWith("server/") && !id.equals("vanilla") && !id.startsWith("fabric") && !id.startsWith("meowguard");
        }

        private static void load(Minecraft mc, List<Pack> selected) {
            Pack vanilla = null;
            List<Pack> mine = new ArrayList<>();
            for (int i = selected.size() - 1; i >= 0; i--) {   // top of the list first
                Pack p = selected.get(i);
                if (p.getId().equals("vanilla")) vanilla = p;
                else if (yours(p)) mine.add(p);
            }
            String[] hardcore = {"hud/heart/container_hardcore", "hud/heart/hardcore_full", "hud/heart/hardcore_half"};
            String[] normal = {"hud/heart/container", "hud/heart/full", "hud/heart/half"};
            String[] food = {"hud/food_empty", "hud/food_full", "hud/food_half"};
            // hearts: your pack's normal ones, else the game's hardcore ones
            Pack heartPack = first(mine, normal[1]);
            String[] hearts = normal;
            Pack foodPack = first(mine, food[1]);
            for (int i = 0; i < 3; i++) {
                put(mc, i, heartPack, hearts[i], vanilla, hardcore[i]);
                put(mc, i + 3, foodPack, food[i], vanilla, food[i]);
            }
        }

        private static Pack first(List<Pack> packs, String sprite) {
            for (Pack p : packs) if (has(p, sprite)) return p;
            return null;
        }

        private static Identifier path(String sprite) { return Identifier.withDefaultNamespace("textures/gui/sprites/" + sprite + ".png"); }

        private static boolean has(Pack p, String sprite) {
            try (var res = p.open()) { return res.anyMatch(r -> r.getResource(PackType.CLIENT_RESOURCES, path(sprite)) != null); }
            catch (Exception e) { return false; }
        }

        private static void put(Minecraft mc, int slot, Pack pack, String sprite, Pack fallback, String fallbackSprite) {
            NativeImage img = pack == null ? null : read(pack, sprite);
            if (img == null && fallback != null) img = read(fallback, fallbackSprite);
            mc.getTextureManager().release(IDS[slot]);
            SIZE[slot] = null;
            if (img == null) return;
            SIZE[slot] = new int[]{img.getWidth(), img.getHeight()};
            mc.getTextureManager().register(IDS[slot], new DynamicTexture(() -> "Meowguard " + sprite, img));
        }

        private static NativeImage read(Pack pack, String sprite) {
            try (var res = pack.open()) {
                var supplier = res.map(r -> r.getResource(PackType.CLIENT_RESOURCES, path(sprite))).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                if (supplier == null) return null;
                try (InputStream in = supplier.get()) { return NativeImage.read(in); }
            } catch (Exception e) {
                return null;
            }
        }

        static void blit(GuiGraphicsExtractor g, Identifier id, int x, int y) {
            int slot = -1;
            for (int i = 0; i < IDS.length; i++) if (IDS[i] == id) slot = i;
            int[] s = slot < 0 ? null : SIZE[slot];
            if (s == null) return;
            int fw = s[0], fh = Math.min(s[0], s[1]);   // an animated sprite: its first frame
            g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, 9, 9, fw, fh, s[0], s[1]);
        }
    }
}
