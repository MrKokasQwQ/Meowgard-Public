package dev.meowgard.debug;

import dev.meowgard.core.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * `/mg mapexport`: copies Ravengard's map pictures out of the server resource pack your game already loaded (for the
 * map pathfinder): the ravengard font file (which character is which picture), a list of all its pictures with sizes,
 * and the 8 biggest pictures, to config/meowgard/mapexport/. Only reads files on your PC; nothing is sent.
 */
public final class MapExport {
    private MapExport() {}

    /** /mg menuexport: copies Hypixel's menu pictures (textures/ui/menu/**) to config/meowgard/menuexport, so the
     *  /mg materials screen can be matched to their menus. Nothing is sent anywhere. */
    public static void menus() {
        Minecraft mc = Minecraft.getInstance();
        Path out = mc.gameDirectory.toPath().resolve("config/meowgard/menuexport");
        try {
            int n = 0;
            var rm = mc.getResourceManager();
            for (var e : rm.listResources("textures/ui/menu", id -> id.getNamespace().equals("hypixel_ravengard") && id.getPath().endsWith(".png")).entrySet()) {
                Path to = out.resolve(e.getKey().getPath().substring("textures/".length()));
                Files.createDirectories(to.getParent());
                try (InputStream in = e.getValue().open()) { Files.write(to, in.readAllBytes()); n++; }
            }
            Chat.info(n == 0 ? "§cNo menu pictures found: join Ravengard first (the server pack must be loaded)." : "Saved " + n + " menu pictures to config/meowgard/menuexport.");
        } catch (Exception ex) { Chat.info("§cCouldn't export: " + ex); }
    }

    public static void run() {
        Minecraft mc = Minecraft.getInstance();
        Path out = mc.gameDirectory.toPath().resolve("config/meowgard/mapexport");
        try {
            Files.createDirectories(out);
            var rm = mc.getResourceManager();
            for (Resource r : rm.getResourceStack(Identifier.fromNamespaceAndPath("hypixel_ravengard", "font/ravengard.json")))
                try (InputStream in = r.open()) { Files.write(out.resolve("font-ravengard.json"), in.readAllBytes()); }
            Map<Identifier, Resource> pics = rm.listResources("textures", id -> id.getNamespace().equals("hypixel_ravengard") && id.getPath().endsWith(".png"));
            List<String[]> rows = new ArrayList<>();
            for (var e : pics.entrySet()) {
                try (InputStream in = e.getValue().open()) {
                    byte[] head = in.readNBytes(24);   // PNG: width and height are bytes 16..23
                    if (head.length < 24) continue;
                    int w = java.nio.ByteBuffer.wrap(head, 16, 4).getInt(), h = java.nio.ByteBuffer.wrap(head, 20, 4).getInt();
                    rows.add(new String[]{String.valueOf((long) w * h), w + "x" + h, e.getKey().toString()});
                }
            }
            rows.sort((a, b) -> Long.compare(Long.parseLong(b[0]), Long.parseLong(a[0])));
            StringBuilder sb = new StringBuilder();
            for (String[] r : rows) sb.append(r[1]).append(' ').append(r[2]).append('\n');
            Files.writeString(out.resolve("pictures.txt"), sb.toString());
            for (int i = 0; i < Math.min(8, rows.size()); i++) {
                Identifier id = Identifier.parse(rows.get(i)[2]);
                try (InputStream in = pics.get(id).open()) {
                    Files.write(out.resolve(i + "_" + id.getPath().replace('/', '_')), in.readAllBytes());
                }
            }
            for (var e : pics.entrySet()) if (e.getKey().getPath().startsWith("textures/ui/minimap/")) {   // the map tiles
                Path to = out.resolve(e.getKey().getPath().substring("textures/".length()));
                Files.createDirectories(to.getParent());
                try (InputStream in = e.getValue().open()) { Files.write(to, in.readAllBytes()); }
            }
            Chat.info("Saved " + rows.size() + " pictures' list + the 8 biggest to config/meowgard/mapexport.");
        } catch (Exception ex) { Chat.info("§cCouldn't export: " + ex); }
    }
}
