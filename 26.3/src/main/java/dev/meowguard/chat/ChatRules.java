package dev.meowguard.chat;

import dev.meowguard.core.Config;
import dev.meowguard.core.Hex;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Chat rules (NoFrills): match a chat message (equals / contains / starts with / ends with /
 * regex), then hide it, show a title, and/or play a sound. Island filter optional.
 */
public final class ChatRules {
    private static final Map<String, Pattern> REGEX = new HashMap<>();

    private ChatRules() {}

    /** @return false to hide the message. */
    public static boolean allow(Component message) {
        Config.ChatCfg c = Config.get().chat;
        if (!c.chatRules || c.rules.isEmpty()) return true;
        String plain = message.getString().replaceAll("§.", "");
        boolean keep = true;
        for (Config.ChatRule r : c.rules) {
            if (!r.enabled || r.match.isEmpty()) continue;
            if (!matches(plain, r)) continue;
            if (r.cancel) keep = false;
            act(r);
        }
        return keep;
    }

    private static boolean matches(String text, Config.ChatRule r) {
        String t = r.caseSensitive ? text : text.toLowerCase(Locale.ROOT);
        String m = r.caseSensitive ? r.match : r.match.toLowerCase(Locale.ROOT);
        return switch (r.matchType) {
            case "EQUALS" -> t.trim().equals(m.trim());
            case "STARTS_WITH" -> t.startsWith(m);
            case "ENDS_WITH" -> t.endsWith(m);
            case "REGEX" -> {
                Pattern p = REGEX.computeIfAbsent((r.caseSensitive ? "1" : "0") + r.match, k -> {
                    try { return Pattern.compile(r.match, r.caseSensitive ? 0 : Pattern.CASE_INSENSITIVE); }
                    catch (Exception e) { return Pattern.compile("(?!)"); }
                });
                yield p.matcher(text).find();
            }
            default -> t.contains(m);
        };
    }

    private static void act(Config.ChatRule r) {
        Minecraft mc = Minecraft.getInstance();
        if (!r.title.isEmpty()) {
            mc.gui.hud.setTimes(0, Math.max(1, r.titleStay), 10);
            mc.gui.hud.setTitle(Hex.parse(r.title));
            mc.gui.hud.setSubtitle(Component.empty());
        }
        if (!r.sound.isEmpty() && mc.player != null) {
            try {
                SoundEvent ev = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(r.sound));
                if (ev != null) mc.player.playSound(ev, r.soundVolume, r.soundPitch);
            } catch (Exception ignored) {}
        }
    }
}
