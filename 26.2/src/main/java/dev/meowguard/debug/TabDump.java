package dev.meowguard.debug;

import com.mojang.serialization.JsonOps;
import dev.meowguard.core.Chat;
import dev.meowguard.mixin.BossOverlayAccess;
import dev.meowguard.mixin.TabListAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import java.nio.file.Files;
import java.nio.file.Path;

/** `/mg tab`: writes the tab list's header/footer and the boss bars (full data) to config/meowguard/tab-dump.txt,
 *  to find out how Ravenguard draws its map and minimap. Only reads. */
public final class TabDump {
    private TabDump() {}

    public static void run() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder();
        TabListAccess tab = (TabListAccess) mc.gui.hud.getTabList();
        sb.append("== tab header\n").append(json(tab.meowguard$header())).append("\n== tab footer\n").append(json(tab.meowguard$footer()));
        sb.append("\n== boss bars\n");
        for (var e : ((BossOverlayAccess) mc.gui.hud.getBossOverlay()).meowguard$events().values())
            sb.append(e.getProgress()).append(' ').append(e.getColor()).append(' ').append(json(e.getName())).append('\n');
        try {
            Path p = mc.gameDirectory.toPath().resolve("config/meowguard/tab-dump.txt");
            Files.createDirectories(p.getParent());
            Files.writeString(p, sb.toString());
            Chat.info("Saved to config/meowguard/tab-dump.txt (" + sb.length() / 1024 + " KB).");
        } catch (Exception ex) { Chat.info("§cCouldn't save: " + ex.getMessage()); }
    }

    private static String json(Component c) {
        if (c == null) return "(none)";
        return ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, c).result().map(Object::toString).orElse(c.getString());
    }
}
