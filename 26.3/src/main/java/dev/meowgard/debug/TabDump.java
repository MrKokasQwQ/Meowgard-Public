package dev.meowgard.debug;

import com.mojang.serialization.JsonOps;
import dev.meowgard.core.Chat;
import dev.meowgard.mixin.BossOverlayAccess;
import dev.meowgard.mixin.TabListAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import java.nio.file.Files;
import java.nio.file.Path;

/** `/mg tab`: writes the tab list's header/footer and the boss bars (full data) to config/meowgard/tab-dump.txt,
 *  to find out how Ravengard draws its map and minimap. Only reads. */
public final class TabDump {
    private TabDump() {}

    public static void run() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder();
        TabListAccess tab = (TabListAccess) mc.gui.hud.getTabList();
        sb.append("== tab header\n").append(json(tab.meowgard$header())).append("\n== tab footer\n").append(json(tab.meowgard$footer()));
        sb.append("\n== boss bars\n");
        for (var e : ((BossOverlayAccess) mc.gui.hud.getBossOverlay()).meowgard$events().values())
            sb.append(e.getProgress()).append(' ').append(e.getColor()).append(' ').append(json(e.getName())).append('\n');
        // where is the minimap (glyphs \ue100-\ue12b, ruins \uf25d-\uf262)?
        sb.append("== teams with map glyphs\n");
        for (var t : mc.level.getScoreboard().getPlayerTeams())
            for (Component c : new Component[]{t.getPlayerPrefix(), t.getPlayerSuffix(), t.getDisplayName()})
                if (mapGlyphs(c.getString())) sb.append(t.getName()).append(' ').append(json(c)).append('\n');
        sb.append("== objectives\n");
        for (var o : mc.level.getScoreboard().getObjectives()) sb.append(o.getName()).append(' ').append(json(o.getDisplayName())).append('\n');
        sb.append("== text displays within 8 blocks with map glyphs\n");
        for (var e : mc.level.getEntities((net.minecraft.world.entity.Entity) null, mc.player.getBoundingBox().inflate(8), x -> x instanceof net.minecraft.world.entity.Display.TextDisplay))
            for (var v : e.getEntityData().getNonDefaultValues() == null ? java.util.List.<net.minecraft.network.syncher.SynchedEntityData.DataValue<?>>of() : e.getEntityData().getNonDefaultValues())
                if (v.value() instanceof Component c && mapGlyphs(c.getString())) sb.append(e.getId()).append(' ').append(json(c)).append('\n');
        sb.append("== player list names with map glyphs\n");
        if (mc.getConnection() != null) for (var pi : mc.getConnection().getListedOnlinePlayers())
            if (pi.getTabListDisplayName() != null && mapGlyphs(pi.getTabListDisplayName().getString())) sb.append(json(pi.getTabListDisplayName())).append('\n');
        try {
            Path p = mc.gameDirectory.toPath().resolve("config/meowgard/tab-dump.txt");
            Files.createDirectories(p.getParent());
            Files.writeString(p, sb.toString());
            Chat.info("Saved to config/meowgard/tab-dump.txt (" + sb.length() / 1024 + " KB).");
        } catch (Exception ex) { Chat.info("§cCouldn't save: " + ex.getMessage()); }
    }

    private static boolean mapGlyphs(String s) {
        return s.chars().anyMatch(ch -> ch >= 0xE100 && ch <= 0xE12B || ch >= 0xF25D && ch <= 0xF262);
    }

    private static String json(Component c) {
        if (c == null) return "(none)";
        return ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, c).result().map(Object::toString).orElse(c.getString());
    }
}
