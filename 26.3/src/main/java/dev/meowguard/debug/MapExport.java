package dev.meowguard.debug;

import dev.meowguard.core.Chat;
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
 * `/mg mapexport`: copies Ravenguard's map pictures out of the server resource pack your game already loaded (for the
 * map pathfinder): the ravengard font file (which character is which picture), a list of all its pictures with sizes,
 * and the 8 biggest pictures, to config/meowguard/mapexport/. Only reads files on your PC; nothing is sent.
 */
public final class MapExport {
    private MapExport() {}

    public static void run() {
        Minecraft mc = Minecraft.getInstance();
        Path out = mc.gameDirectory.toPath().resolve("config/meowguard/mapexport");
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
            Chat.info("Saved " + rows.size() + " pictures' list + the 8 biggest to config/meowguard/mapexport.");
        } catch (Exception ex) { Chat.info("§cCouldn't export: " + ex); }
    }
}
