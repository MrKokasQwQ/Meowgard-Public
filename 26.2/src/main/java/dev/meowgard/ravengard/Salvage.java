package dev.meowgard.ravengard;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.meowgard.core.Chat;
import dev.meowgard.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Learns what each item salvages into, from the "Salvaging" menu: the anvil button's "You will receive:" list minus
 *  what the other (already known) items give; one unknown item left = learned. Shown in tooltips, in /mg materials,
 *  and items that give a material you want (picked in /mg materials, or short for a tracked craft) are outlined. */
public final class Salvage {
    private Salvage() {}
    private static final Pattern LINE = Pattern.compile("^\\s*-\\s*(.+?)\\s*\\((\\d+)\\)\\s*$");
    /** item name -> (material -> count for ONE item) */
    private static Map<String, Map<String, Integer>> data;
    /** item model -> item name (so loot on walls/in chests can be matched without its name) */
    private static Map<String, String> models;
    private static String lastSig = "";

    private static Path dir() { return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meowgard"); }

    private static Map<String, Map<String, Integer>> data() {
        if (data != null) return data;
        data = new TreeMap<>(); models = new HashMap<>();
        try {
            Path f = dir().resolve("salvage.json");
            if (Files.exists(f)) {
                Map<String, Map<String, Integer>> d = new Gson().fromJson(Files.readString(f), new TypeToken<Map<String, Map<String, Integer>>>() {}.getType());
                if (d != null) data.putAll(d);
            }
            Path m = dir().resolve("item-names.json");
            if (Files.exists(m)) {
                Map<String, String> d = new Gson().fromJson(Files.readString(m), new TypeToken<Map<String, String>>() {}.getType());
                if (d != null) models.putAll(d);
            }
        } catch (Exception ignored) {}
        return data;
    }

    private static void save() {
        try {
            Files.createDirectories(dir());
            Files.writeString(dir().resolve("salvage.json"), new Gson().toJson(data));
            Files.writeString(dir().resolve("item-names.json"), new Gson().toJson(models));
            Files.writeString(dir().resolve("salvage-sure.json"), new Gson().toJson(sure()));
        } catch (Exception ignored) {}
    }

    static String name(ItemStack s) { return Chat.strip(s.getHoverName().getString()).trim(); }

    public static void tick(Minecraft mc) {
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s) || !s.getTitle().getString().contains("Salvag")) return;
        var menu = s.getMenu();
        int own = Math.max(0, menu.slots.size() - 36);   // container slots come first, then your inventory
        Map<String, Integer> receive = null;
        Map<String, Integer> in = new TreeMap<>();
        StringBuilder sig = new StringBuilder();
        for (int i = 0; i < own; i++) {
            ItemStack st = menu.slots.get(i).getItem();
            if (st.isEmpty()) continue;
            Map<String, Integer> r = receives(st);
            if (r != null) { receive = r; sig.append(r); continue; }
            if (i % 9 <= 1 && RunTracker.crowns(st) > 0) { in.merge(name(st), st.getCount(), Integer::sum); remember(st); }
        }
        sig.append(in);
        if (receive == null || sig.toString().equals(lastSig)) return;
        lastSig = sig.toString();
        // items changed but the list didn't update yet: wait for it, keep comparing with the older state
        if (prevIn != null && !in.equals(prevIn) && receive.equals(prevReceive)) return;
        diff(in, receive);
        prevIn = in; prevReceive = receive;
        if (!in.isEmpty()) { check(in, receive); learn(in, receive); }
    }

    /** Items learned while they were alone in the menu: those numbers are certain. */
    private static Set<String> sure;

    private static Set<String> sure() {
        if (sure != null) return sure;
        sure = new TreeSet<>();
        try {
            Path f = dir().resolve("salvage-sure.json");
            if (Files.exists(f)) { Set<String> d = new Gson().fromJson(Files.readString(f), new TypeToken<Set<String>>() {}.getType()); if (d != null) sure.addAll(d); }
        } catch (Exception ignored) {}
        return sure;
    }

    /** His check: if everything in the menu is already known, the list must add up. Alone in the menu = always right
     *  (overwrite). Several items that don't add up = the ones not learned alone are forgotten and learned again. */
    private static void check(Map<String, Integer> in, Map<String, Integer> receive) {
        var d = data();
        if (in.size() == 1) {
            String item = in.keySet().iterator().next(); int n = in.get(item);
            Map<String, Integer> each = new TreeMap<>();
            for (var e : receive.entrySet()) { if (e.getValue() % n != 0) return; each.put(e.getKey(), e.getValue() / n); }
            if (each.isEmpty()) return;
            boolean fix = d.containsKey(item) && !each.equals(d.get(item));
            if (!each.equals(d.get(item)) || !sure().contains(item)) {
                d.put(item, each); sure().add(item); save();
                if (fix) Chat.info("Fixed what §f" + item + "§7 salvages into.");
            }
            return;
        }
        Map<String, Integer> expect = new TreeMap<>();
        for (var e : in.entrySet()) {
            var k = d.get(e.getKey());
            if (k == null) return;   // something unknown: nothing to check
            for (var m : k.entrySet()) expect.merge(m.getKey(), m.getValue() * e.getValue(), Integer::sum);
        }
        if (expect.equals(receive)) return;
        List<String> dropped = new ArrayList<>();
        for (String item : in.keySet()) if (!sure().contains(item)) { d.remove(item); dropped.add(item); }
        if (!dropped.isEmpty()) { save(); Chat.info("§cSalvage numbers didn't add up§7: forgot " + String.join(", ", dropped) + " (they'll be learned again)."); }
    }

    private static Map<String, Integer> prevIn, prevReceive;

    /** His idea: compare with the menu just before. One kind of item added (or taken out) = the change in the
     *  "You will receive" list is what that item gives, even if the items already in there are unknown. */
    private static void diff(Map<String, Integer> in, Map<String, Integer> receive) {
        if (prevIn == null || prevReceive == null) return;
        String item = null; int delta = 0;
        Set<String> keys = new TreeSet<>(in.keySet()); keys.addAll(prevIn.keySet());
        for (String k : keys) {
            int d = in.getOrDefault(k, 0) - prevIn.getOrDefault(k, 0);
            if (d == 0) continue;
            if (item != null) return;   // two kinds changed at once: can't tell
            item = k; delta = d;
        }
        if (item == null) return;
        Set<String> mats = new TreeSet<>(receive.keySet()); mats.addAll(prevReceive.keySet());
        Map<String, Integer> each = new TreeMap<>();
        for (String m : mats) {
            int d = receive.getOrDefault(m, 0) - prevReceive.getOrDefault(m, 0);
            if (d == 0) continue;
            if (d % delta != 0 || d / delta < 0) return;   // doesn't add up (list not updated yet?): skip
            each.put(m, d / delta);
        }
        if (each.isEmpty() || each.equals(data().get(item)) || sure().contains(item)) return;   // learned alone = certain
        data().put(item, each);
        save();
        Chat.info("Learned what §f" + item + "§7 salvages into.");
    }

    /** The button's "You will receive:" list, or null. */
    private static Map<String, Integer> receives(ItemStack st) {
        var lore = st.get(DataComponents.LORE);
        if (lore == null) return null;
        Map<String, Integer> out = null;
        for (Component l : lore.lines()) {
            String t = Chat.strip(l.getString());
            if (t.contains("You will receive")) { out = new TreeMap<>(); continue; }
            if (out == null) continue;
            Matcher m = LINE.matcher(t);
            if (m.find()) out.merge(m.group(1), Integer.parseInt(m.group(2)), Integer::sum);
        }
        return out;
    }

    private static void learn(Map<String, Integer> in, Map<String, Integer> receive) {
        var d = data();
        Map<String, Integer> left = new TreeMap<>(receive);
        String unknown = null;
        for (var e : in.entrySet()) {
            var known = d.get(e.getKey());
            if (known == null) { if (unknown != null) return; unknown = e.getKey(); continue; }   // 2+ unknown: can't tell
            for (var k : known.entrySet()) left.merge(k.getKey(), -k.getValue() * e.getValue(), Integer::sum);
        }
        if (unknown == null) return;
        int n = in.get(unknown);
        Map<String, Integer> each = new TreeMap<>();
        for (var e : left.entrySet()) {
            if (e.getValue() < 0 || e.getValue() % n != 0) return;   // doesn't add up: don't learn wrong data
            if (e.getValue() > 0) each.put(e.getKey(), e.getValue() / n);
        }
        if (each.isEmpty()) return;
        d.put(unknown, each);
        save();
        Chat.info("Learned what §f" + unknown + "§7 salvages into.");
    }

    private static void remember(ItemStack st) {
        var id = st.get(DataComponents.ITEM_MODEL);
        if (id == null) return;
        data();
        if (!name(st).equals(models.get(id.toString()))) { models.put(id.toString(), name(st)); save(); }
    }

    /** Inventory items (every second in a run, from RunTracker) teach model -> name; any item teaches its picture. */
    public static void learnNames(Iterable<ItemStack> items) { for (ItemStack s : items) if (!s.isEmpty()) { picture(s); if (RunTracker.crowns(s) > 0) remember(s); } }

    /** name -> item model, for the pictures in /mg materials. */
    private static Map<String, String> pics;

    private static Map<String, String> pics() {
        if (pics != null) return pics;
        pics = new HashMap<>();
        try {
            Path f = dir().resolve("item-pictures.json");
            if (Files.exists(f)) { Map<String, String> d = new Gson().fromJson(Files.readString(f), new TypeToken<Map<String, String>>() {}.getType()); if (d != null) pics.putAll(d); }
        } catch (Exception ignored) {}
        return pics;
    }

    public static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY");
    private static Map<String, String> rarity;

    private static Map<String, String> rarities() {
        if (rarity != null) return rarity;
        rarity = new HashMap<>();
        try {
            Path f = dir().resolve("item-rarity.json");
            if (Files.exists(f)) { Map<String, String> d = new Gson().fromJson(Files.readString(f), new TypeToken<Map<String, String>>() {}.getType()); if (d != null) rarity.putAll(d); }
        } catch (Exception ignored) {}
        return rarity;
    }

    /** Learned rarity of an item/material (from its lore tag line, e.g. "UNCOMMON  DAGGER"), or null. */
    public static String rarity(String name) { return rarities().get(name); }

    /** Hypixel's own rarity tag (the lore line that is just "COMMON" etc. in their pill font), saved whole per rarity
     *  (rarity-lines.json) so our screens show exactly their pill. */
    private static Map<String, String> rLines;
    private static final Map<String, Component> rLineCache = new HashMap<>();
    private static Map<String, String> rLines() {
        if (rLines != null) return rLines;
        rLines = new HashMap<>();
        try {
            Path f = dir().resolve("rarity-lines.json");
            if (Files.exists(f)) { Map<String, String> d = new Gson().fromJson(Files.readString(f), new TypeToken<Map<String, String>>() {}.getType()); if (d != null) rLines.putAll(d); }
        } catch (Exception ignored) {}
        return rLines;
    }
    public static Component rarityLine(String r) {
        if (r == null) return null;
        if (rLineCache.containsKey(r)) return rLineCache.get(r);
        String j = rLines().get(r);
        Component c = null;
        var lvl = Minecraft.getInstance().level;
        if (j != null && lvl != null) try {
            c = net.minecraft.network.chat.ComponentSerialization.CODEC.parse(lvl.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), com.google.gson.JsonParser.parseString(j)).getOrThrow();
        } catch (Exception ignored) {}
        if (c != null || lvl != null) rLineCache.put(r, c);
        return c;
    }
    private static void saveRarityLine(String r, Component line) {
        if (rLines().containsKey(r)) return;
        var lvl = Minecraft.getInstance().level;
        if (lvl == null) return;
        try {
            rLines.put(r, net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(lvl.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), line).getOrThrow().toString());
            rLineCache.remove(r);
            Files.createDirectories(dir()); Files.writeString(dir().resolve("rarity-lines.json"), new Gson().toJson(rLines));
        } catch (Exception ignored) {}
    }

    private static void saveRarity(String n, String w) {
        if (w.equals(rarities().get(n))) return;
        rarities().put(n, w);
        try { Files.createDirectories(dir()); Files.writeString(dir().resolve("item-rarity.json"), new Gson().toJson(rarity)); } catch (Exception ignored) {}
    }

    /** Rarity from the name colour (his screenshots: Rusty Greataxe white = COMMON, green UNCOMMON, blue RARE pills;
     *  purple EPIC / gold LEGENDARY assumed), nearest of the five by hue; grey/none = unknown. */
    private static String rarityFromColour(ItemStack st) {
        var c = st.getHoverName().getStyle().getColor();
        if (c == null) for (var sib : st.getHoverName().getSiblings()) if (sib.getStyle().getColor() != null) { c = sib.getStyle().getColor(); break; }
        if (c == null) return null;
        int v = c.getValue(), r = (v >> 16) & 255, g = (v >> 8) & 255, b = v & 255;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        if (max - min < 40) return max > 200 ? "COMMON" : null;
        float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
        float h = hsb[0] * 360;
        if (h < 70 && h >= 25) return "LEGENDARY";
        if (h >= 70 && h < 170) return "UNCOMMON";
        if (h >= 170 && h < 250) return "RARE";
        if (h >= 250 && h < 330) return "EPIC";
        return null;
    }

    private static void learnRarity(ItemStack st, String n) {
        var lore = st.get(DataComponents.LORE);
        if (lore == null) { String c = rarityFromColour(st); if (c != null) saveRarity(n, c); return; }
        String byColour = rarityFromColour(st);
        for (var line : lore.lines()) {
            String caps = line.getString().replaceAll("[^A-Z]", " ").trim();
            if (RARITIES.contains(caps)) saveRarityLine(caps, line);   // a line that is only the rarity pill
            for (String w : caps.split("\\s+"))   // tag pills are font glyphs around the word
                if (RARITIES.contains(w)) { saveRarity(n, w); return; }
        }
        if (byColour != null) saveRarity(n, byColour);
    }

    /** Debug: the Materials menu's items with their full name + lore (fonts/colours), once per opening, to
     *  config/meowgard/materials-dump.txt (to see how Hypixel writes rarity). */
    public static void dumpMenu(java.util.List<ItemStack> items) {
        StringBuilder sb = new StringBuilder();
        var ops = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        for (ItemStack st : items) {
            sb.append("== ").append(name(st)).append('\n');
            try {
                if (ops != null) sb.append("name ").append(net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(ops, st.getHoverName()).getOrThrow()).append('\n');
                var lore = st.get(DataComponents.LORE);
                if (lore != null && ops != null) for (var l : lore.lines()) sb.append("  ").append(net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(ops, l).getOrThrow()).append('\n');
            } catch (Exception e) { sb.append("  ? ").append(e).append('\n'); }
        }
        try { Files.createDirectories(dir()); Files.writeString(dir().resolve("materials-dump.txt"), sb.toString()); } catch (Exception ignored) {}
    }

    /** name -> the whole item as Hypixel sent it (JSON), so /mg materials can show their exact tooltip (pill tags, frame). */
    private static Map<String, String> stacks;
    private static final Map<String, ItemStack> decoded = new HashMap<>();

    private static Map<String, String> stacks() {
        if (stacks != null) return stacks;
        stacks = new HashMap<>();
        try {
            Path f = dir().resolve("item-stacks.json");
            if (Files.exists(f)) { Map<String, String> d = new Gson().fromJson(Files.readString(f), new TypeToken<Map<String, String>>() {}.getType()); if (d != null) stacks.putAll(d); }
        } catch (Exception ignored) {}
        return stacks;
    }

    private static void rememberStack(ItemStack st, String n) {
        var lvl = Minecraft.getInstance().level;
        if (lvl == null || stacks().containsKey(n) || !(packMaterials().containsKey(n) || Config.get().ravengard.matBag.containsKey(n))) return;
        try {
            var ops = lvl.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            stacks.put(n, ItemStack.CODEC.encodeStart(ops, st.copyWithCount(1)).getOrThrow().toString());
            Files.createDirectories(dir());
            Files.writeString(dir().resolve("item-stacks.json"), new Gson().toJson(stacks));
        } catch (Exception ignored) {}
    }

    /** The saved Hypixel item for this name, or null. */
    public static ItemStack stack(String n) {
        if (decoded.containsKey(n)) return decoded.get(n);
        var lvl = Minecraft.getInstance().level;
        String js = stacks().get(n);
        if (lvl == null || js == null) return null;
        ItemStack out = null;
        try {
            var ops = lvl.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            out = ItemStack.CODEC.parse(ops, com.google.gson.JsonParser.parseString(js)).getOrThrow();
        } catch (Exception ignored) {}
        decoded.put(n, out);
        return out;
    }

    public static void picture(ItemStack st) {
        String rn = name(st);
        if (!rn.isEmpty() && !Crafts.button(rn)) { learnRarity(st, rn); rememberStack(st, rn); }
        var id = st.get(DataComponents.ITEM_MODEL);
        if (id == null) return;
        String n = name(st);
        if (n.isEmpty() || Crafts.button(n) || id.toString().equals(pics().get(n))) return;
        pics().put(n, id.toString());
        try { Files.createDirectories(dir()); Files.writeString(dir().resolve("item-pictures.json"), new Gson().toJson(pics)); } catch (Exception ignored) {}
    }

    /** A stack that draws as this material (its learned model), or null. */
    public static ItemStack icon(String name) {
        String m = pics().get(name);
        if (m == null) return null;
        ItemStack st = new ItemStack(net.minecraft.world.item.Items.PAPER);
        st.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.parse(m));
        return st;
    }

    public static Map<String, Integer> of(String item) { return data().get(item); }

    /** Materials you want: picked in /mg materials + still short for a tracked craft. */
    public static boolean wanted(String mat) {
        return Config.get().ravengard.wantedMats.contains(mat) || Crafts.stillShort(mat);
    }

    public static boolean givesWanted(String item) {
        var m = of(item);
        if (m == null) return false;
        for (String k : m.keySet()) if (wanted(k)) return true;
        return false;
    }

    public static boolean givesWanted(ItemStack st) { return st != null && !st.isEmpty() && givesWanted(name(st)); }

    /** A loot display (wall/chest) whose item salvages into a wanted material. */
    public static boolean wantedDisplay(Entity e) {
        var vals = e.getEntityData().getNonDefaultValues();
        if (vals != null) for (var v : vals)
            if (v.value() instanceof ItemStack st) {
                if (st.has(DataComponents.CUSTOM_NAME) && givesWanted(name(st))) return true;
                var id = st.get(DataComponents.ITEM_MODEL);
                data();
                String n = id == null ? null : models.get(id.toString());
                return n != null && givesWanted(n);
            }
        return false;
    }

    /** /mg salvagemode: items never salvaged yet (not materials). */
    public static boolean unsalvaged(String item) {
        return Config.get().ravengard.salvageMode && item != null && !item.isEmpty() && !data().containsKey(item) && !materials().contains(item);
    }

    public static boolean unsalvaged(ItemStack st) { return st != null && !st.isEmpty() && RunTracker.crowns(st) > 0 && unsalvaged(name(st)); }

    /** A loot display (wall/chest) whose item was never salvaged (unknown items count too: go find out). */
    public static boolean unsalvagedDisplay(Entity e) {
        if (!Config.get().ravengard.salvageMode) return false;
        var vals = e.getEntityData().getNonDefaultValues();
        if (vals != null) for (var v : vals)
            if (v.value() instanceof ItemStack st) {
                if (st.has(DataComponents.CUSTOM_NAME)) return unsalvaged(name(st));
                var id = st.get(DataComponents.ITEM_MODEL);
                if (id == null || ItemValues.worldValue(e) <= 0) return false;   // decoration, not loot
                data();
                String n = models.get(id.toString());
                return n == null || unsalvaged(n);
            }
        return false;
    }

    public static void toggleMode() {
        var rg = Config.get().ravengard;
        rg.salvageMode = !rg.salvageMode;
        Config.save();
        Chat.info("Salvage mode " + (rg.salvageMode ? "§aon§7: items you never salvaged are outlined (" + data().size() + " known)." : "§coff§7."));
    }

    /** Tooltip lines: "Salvages into:" + materials (wanted ones green). */
    public static List<Component> tooltip(ItemStack st, List<Component> lines) {
        if (st == null || st.isEmpty()) return lines;
        var m = of(name(st));
        if (m == null) return lines;
        List<Component> out = new ArrayList<>(lines);
        out.add(Component.literal(""));
        out.add(Component.literal("§7Salvages into:"));
        for (var e : m.entrySet()) out.add(Component.literal("§8 - " + (wanted(e.getKey()) ? "§a" : "§f") + e.getKey() + " §7(" + e.getValue() + ")"));
        return out;
    }

    /** Material pictures in Hypixel's pack: textures/item/crafting/<snake_name>.png (his pictures list: 125 of them). */
    private static Map<String, net.minecraft.resources.Identifier> packMats;

    public static Map<String, net.minecraft.resources.Identifier> packMaterials() {
        if (packMats != null && !packMats.isEmpty()) return packMats;
        packMats = new TreeMap<>();
        try {
            var rm = Minecraft.getInstance().getResourceManager();
            for (var id : rm.listResources("textures/item/crafting", i -> i.getNamespace().equals("hypixel_ravengard") && i.getPath().endsWith(".png")).keySet()) {
                String f = id.getPath().substring(id.getPath().lastIndexOf('/') + 1, id.getPath().length() - 4);
                StringBuilder n = new StringBuilder();
                for (String w : f.split("_")) if (!w.isEmpty()) n.append(n.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
                packMats.put(n.toString(), id);
            }
        } catch (Exception ignored) {}
        return packMats;
    }

    /** The pack picture for a material name ("Dark Steel Ingot" -> dark_steel_ingot.png), or null. */
    public static net.minecraft.resources.Identifier packIcon(String name) { return packMaterials().get(name); }

    /** Every material we know of (Hypixel's pack, salvage results, your bag, tracked crafts). */
    public static List<String> materials() {
        Set<String> s = new TreeSet<>(packMaterials().keySet());
        for (var m : data().values()) s.addAll(m.keySet());
        if (Config.get().ravengard.matBag.keySet().removeIf(Crafts::button)) Config.save();   // old saves had the page buttons
        s.addAll(Config.get().ravengard.matBag.keySet());
        for (Config.Craft c : Config.get().ravengard.crafts) for (Config.Mat m : c.mats) s.add(m.name);
        return new ArrayList<>(s);
    }

    /** Items that give a material, with how many each. */
    public static List<String> sources(String mat) {
        List<String> out = new ArrayList<>();
        for (var e : data().entrySet()) { Integer n = e.getValue().get(mat); if (n != null) out.add(e.getKey() + " §7(" + n + ")"); }
        return out;
    }
}
