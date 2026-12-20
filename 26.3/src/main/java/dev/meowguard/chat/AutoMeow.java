package dev.meowguard.chat;

import dev.meowguard.core.Config;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auto Meower: someone says meow (mrrp, mrow, nya...) and you meow back, in the same place - all chat, party,
 * guild/officer, co-op or their DMs. This one sends chat on its own, so it waits a moment before replying, replies to
 * the same person at most every few seconds (you choose) and to anyone at most every 4 (so two meowing bots can't get stuck meowing
 * at each other), and never answers itself.
 */
public final class AutoMeow {
    private AutoMeow() {}

    /** A cat word on its own (so "Meowguard" or "homeowner" don't count). */
    private static final Pattern CAT = Pattern.compile("(?i)(?<![a-z])(me+o+w+|mr+e*o+w+|mr+a+o+w+|mr+p+|nya+)(?![a-z])");
    private static final String NAME = "([A-Za-z0-9_]{1,16})";
    private static final String RANK = "(?:\\[[A-Z+]+\\] )?";
    private static final Pattern DM = Pattern.compile("^From " + RANK + NAME + ": (.+)$");
    private static final Pattern PARTY = Pattern.compile("^Party > " + RANK + NAME + ": (.+)$");
    private static final Pattern GUILD = Pattern.compile("^(Guild|Officer) > " + RANK + NAME + "(?: \\[[^\\]]+\\])?: (.+)$");
    private static final Pattern COOP = Pattern.compile("^Co-op > " + RANK + NAME + ": (.+)$");
    /** "[357] ♫ [MVP+] Name: hi", "[VIP] Name: hi", "Name: hi" - not "[NPC] Kat: ...". */
    private static final Pattern ALL = Pattern.compile("^(?:\\[\\d+\\] )?(?:[^\\w\\s\\[]+ )*" + RANK + NAME + "(?: \\[[^\\]]+\\])?: (.+)$");

    private static final Map<String, Long> lastTo = new HashMap<>();
    private static long lastAny;
    private static String lastSaid = "";
    private static String queued;
    private static boolean queuedCommand;
    private static long queuedAt, noScreenSince = -1;
    private static long sendAt;

    /** Where to meow back for this chat line ("/pc", "/msg Name", "" for all chat), or null when it isn't a meow for us. */
    public static String replyTarget(String plain, String self) {
        Config.ChatCfg c = Config.get().chat;
        Matcher m;
        String where, from, text;
        if ((m = DM.matcher(plain)).matches()) { if (!c.meowDm) return null; from = m.group(1); text = m.group(2); where = "msg " + from; }
        else if ((m = PARTY.matcher(plain)).matches()) { if (!c.meowParty) return null; from = m.group(1); text = m.group(2); where = "pc"; }
        else if ((m = GUILD.matcher(plain)).matches()) { if (!c.meowGuild) return null; from = m.group(2); text = m.group(3); where = m.group(1).equals("Guild") ? "gc" : "oc"; }
        else if ((m = COOP.matcher(plain)).matches()) { if (!c.meowCoop) return null; from = m.group(1); text = m.group(2); where = "cc"; }
        else if (!plain.startsWith("To ") && !plain.contains("[NPC]") && (m = ALL.matcher(plain)).matches()) { if (!c.meowAll) return null; from = m.group(1); text = m.group(2); where = ""; }
        else return null;
        if (from.equalsIgnoreCase(self) || !CAT.matcher(text).find()) return null;
        return where + "\u0000" + from.toLowerCase(Locale.ROOT);
    }

    /** A chat line came in. */
    public static void onChat(String plain) {
        if (!Config.get().chat.autoMeow || queued != null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String t = replyTarget(plain, mc.player.getGameProfile().name());
        if (t == null) return;
        String where = t.substring(0, t.indexOf('\u0000')), who = t.substring(t.indexOf('\u0000') + 1);
        long now = System.currentTimeMillis();
        if (now - lastAny < 4000 || now - lastTo.getOrDefault(who, 0L) < Config.get().chat.meowCooldown * 1000L) return;
        lastAny = now;
        lastTo.put(who, now);
        // your replies (/meow > Chat > Auto Meower); never the same twice in a row when there's a choice (Hypixel won't take it)
        java.util.List<String> says = new java.util.ArrayList<>();
        for (Config.MeowReply r : Config.get().chat.meowReplies) if (r != null && r.text != null && !r.text.isBlank()) says.add(r.text.trim());
        if (says.isEmpty()) says.add("meow");
        if (says.size() > 1) says.remove(lastSaid);
        String meow = says.get(ThreadLocalRandom.current().nextInt(says.size()));
        lastSaid = meow;
        queuedAt = now;
        queuedCommand = !where.isEmpty();
        queued = where.isEmpty() ? meow : where + " " + meow;
        sendAt = now + 700 + ThreadLocalRandom.current().nextInt(900);   // a moment, like a person typing
        if (lastTo.size() > 200) lastTo.clear();
    }

    /**
     * Each tick: sends the queued meow once its moment comes, and only with no screen open (inventory, chat, menus):
     * it waits for you to close it, then a moment more, like you would. Not sent if that takes over a minute.
     */
    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (mc.gui.screen() != null) noScreenSince = -1;
        else if (noScreenSince < 0) noScreenSince = now;
        String q = queued;
        if (q == null) return;
        if (now - queuedAt > 60_000) { queued = null; return; }
        if (now < sendAt || noScreenSince < 0 || now - noScreenSince < 600) return;
        queued = null;
        if (mc.player == null || !Config.get().chat.autoMeow) return;
        if (queuedCommand) mc.player.connection.sendCommand(q);
        else mc.player.connection.sendChat(q);
    }
}
