package dev.meowguard.cosmetics;

import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.net.URI;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Match armor" for the cat ears and tail: the colour of your own armor, read every frame (so animated dyes,
 * which Hypixel changes on the item, animate the fur too). Leather pieces: their dye. A head (skull) helmet:
 * the most used colour on the top of the head in its skin texture (downloaded once per skin, like the game does).
 */
public final class ArmorColors {
    private ArmorColors() {}

    private static final Map<String, Integer> SKIN_TOP = new ConcurrentHashMap<>();

    /** Fur colours (fur, inner ear, dark) from your armor piece, or null when it has no colour to take. */
    public static int[] fur(EquipmentSlot slot) {
        var p = Minecraft.getInstance().player;
        if (p == null) return null;
        Integer rgb = color(p.getItemBySlot(slot));
        return rgb == null ? null : furOf(rgb);
    }

    private static Integer color(ItemStack it) {
        if (it.isEmpty()) return null;
        var dye = it.get(DataComponents.DYED_COLOR);
        if (dye != null) return dye.rgb() & 0xFFFFFF;
        var prof = it.get(DataComponents.PROFILE);
        if (prof == null) return null;
        String url = skinUrl(prof.partialProfile());
        if (url == null) return null;
        Integer c = SKIN_TOP.get(url);
        if (c == null) { SKIN_TOP.put(url, -1); load(url); return null; }
        return c < 0 ? null : c;
    }

    private static String skinUrl(com.mojang.authlib.GameProfile gp) {
        try {
            for (var prop : gp.properties().get("textures")) {
                var j = JsonParser.parseString(new String(Base64.getDecoder().decode(prop.value())))
                    .getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
                return j.get("url").getAsString().replace("http://", "https://");
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static void load(String url) {
        if (!url.startsWith("https://textures.minecraft.net/")) return;
        Thread t = new Thread(() -> {
            try (var in = URI.create(url).toURL().openStream()) {
                var img = javax.imageio.ImageIO.read(in);
                // the head's top: the hat layer where it's drawn, else the head itself
                Integer c = top(img, 40, 0);
                if (c == null) c = top(img, 8, 0);
                if (c != null) SKIN_TOP.put(url, c);
            } catch (Exception ignored) {}
        }, "Meowguard armor colour");
        t.setDaemon(true);
        t.start();
    }

    /** Most used colour of an 8x8 face (colours close together count as one), null if it's see-through. */
    private static Integer top(java.awt.image.BufferedImage img, int x0, int y0) {
        Map<Integer, Integer> n = new HashMap<>();
        Map<Integer, long[]> sum = new HashMap<>();
        int solid = 0;
        for (int y = y0; y < y0 + 8; y++) for (int x = x0; x < x0 + 8; x++) {
            int argb = img.getRGB(x, y);
            if ((argb >>> 24) < 128) continue;
            solid++;
            int key = ((argb >> 20) & 0xF) << 8 | ((argb >> 12) & 0xF) << 4 | ((argb >> 4) & 0xF);
            n.merge(key, 1, Integer::sum);
            long[] s = sum.computeIfAbsent(key, k -> new long[3]);
            s[0] += (argb >> 16) & 255; s[1] += (argb >> 8) & 255; s[2] += argb & 255;
        }
        if (solid < 32) return null;
        int best = n.entrySet().stream().max(Map.Entry.comparingByValue()).get().getKey();
        long[] s = sum.get(best);
        int k = n.get(best);
        return (int) (s[0] / k) << 16 | (int) (s[1] / k) << 8 | (int) (s[2] / k);
    }

    static int[] furOf(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int inner = 0xFF000000 | mix(r, 255, .4f) << 16 | mix(g, 190, .4f) << 8 | mix(b, 200, .4f);
        int dark = 0xFF000000 | (int) (r * .65f) << 16 | (int) (g * .65f) << 8 | (int) (b * .65f);
        return new int[] {0xFF000000 | rgb, inner, dark};
    }

    private static int mix(int a, int b, float t) { return Math.round(a + (b - a) * t); }
}
