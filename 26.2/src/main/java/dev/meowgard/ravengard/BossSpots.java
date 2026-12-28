package dev.meowgard.ravengard;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** Boss portals learned while you play: whenever one is in sight, its spot (per map: crypt / ruins) is saved to
 *  config/meowgard/boss-spots.json and shown on both maps with the boss name, also in later runs. */
public final class BossSpots {
    private BossSpots() {}

    public static final class Spot { public String map, name; public double x, z; public int color; }

    private static List<Spot> spots;

    private static Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meowgard").resolve("boss-spots.json");
    }

    private static List<Spot> all() {
        if (spots != null) return spots;
        spots = new ArrayList<>();
        try {
            if (Files.exists(file())) {
                List<Spot> l = new Gson().fromJson(Files.readString(file()), new TypeToken<List<Spot>>() {}.getType());
                if (l != null) spots.addAll(l);
            }
        } catch (Exception ignored) {}
        return spots;
    }

    /** "item/gameplay/portals/miniboss/boss_portal_goblin" -> "Goblin". */
    static String name(String model) {
        int i = model.indexOf("boss_portal_");
        String n = i < 0 ? "boss" : model.substring(i + 12);
        n = n.replace('_', ' ').trim();
        return n.isEmpty() ? "Boss" : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    /** A boss portal in sight (world x/z). Saved once per map + name (moves it if it's 3+ blocks off). */
    static void seen(String model, double x, double z, int color) {
        String map = DungeonMap.loaded();
        if (map == null) return;
        String n = name(model);
        for (Spot s : all()) if (s.map.equals(map) && s.name.equals(n)) {
            if (Math.abs(s.x - x) < 8 && Math.abs(s.z - z) < 8 && s.color == color) return;   // portal parts sit a few blocks apart: keep the first spot
            s.x = x; s.z = z; s.color = color; save(); return;
        }
        Spot s = new Spot(); s.map = map; s.name = n; s.x = x; s.z = z; s.color = color;
        all().add(s);
        save();
    }

    /** Portal colour: the item's dye if Hypixel set one, else by boss name (fire red, goblin green, others purple). */
    static int color(String model, net.minecraft.world.item.component.DyedItemColor dye) {
        String n = model == null ? "" : model.toLowerCase();   // name first: Hypixel dyes them all green
        if (n.contains("fire") || n.contains("flame") || n.contains("lava")) return 0xFF5533;
        if (n.contains("goblin")) return 0x55FF55;
        if (dye != null && (dye.rgb() & 0xFFFFFF) != 0xFFFFFF && (dye.rgb() & 0xFFFFFF) != 0x55FF55) return dye.rgb() & 0xFFFFFF;
        return 0xBB66FF;
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new Gson().toJson(spots));
        } catch (Exception ignored) {}
    }

    /** Draws this map's spots: a coloured diamond + the name. at = world x/z -> screen; textScale for the label. */
    static void draw(GuiGraphicsExtractor g, BiFunction<Double, Double, float[]> at, float textScale) {
        String map = DungeonMap.loaded();
        if (map == null || !dev.meowgard.core.Config.get().ravengard.bossPortal) return;
        var font = Minecraft.getInstance().font;
        for (Spot s : all()) {
            if (!s.map.equals(map)) continue;
            float[] p = at.apply(s.x, s.z);
            int c = 0xFF000000 | color("boss_portal_" + s.name, null);
            int px = Math.round(p[0]), py = Math.round(p[1]);
            for (int d = 0; d <= 3; d++) {   // small diamond
                g.fill(px - (3 - d), py - d, px + (3 - d) + 1, py - d + 1, c);
                g.fill(px - (3 - d), py + d, px + (3 - d) + 1, py + d + 1, c);
            }
            g.pose().pushMatrix();
            g.pose().translate(p[0], p[1] - 5 - 8 * textScale);
            g.pose().scale(textScale, textScale);
            g.text(font, s.name, -font.width(s.name) / 2, 0, c, true);
            g.pose().popMatrix();
        }
    }

    public static int count() { return all().size(); }
}
