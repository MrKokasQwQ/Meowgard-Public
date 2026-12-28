package dev.meowgard.gui;

import dev.meowgard.core.Config;
import dev.meowgard.core.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** /meowgard: every setting, one tab per area. */
public final class ConfigScreen {
    private ConfigScreen() {}

    public static void open() {
        if (dev.meowgard.core.Access.locked) { dev.meowgard.core.Chat.info("§cMeowgard isn't enabled for this account."); return; }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.gui.setScreen(create(null)));
    }

    /** Opens the menu on the page called [name]. */
    public static void openPage(String name) {
        if (dev.meowgard.core.Access.locked) { dev.meowgard.core.Chat.info("§cMeowgard isn't enabled for this account."); return; }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            MenuScreen screen = (MenuScreen) create(null);
            screen.showPage(name);
            mc.gui.setScreen(screen);
        });
    }

    public static Screen create(Screen parent) {
        return new MenuScreen(parent, List.of(
            cat("Ravengard", "🦇|C9B6FF",
                f("Health Bars", "❤|FF5555", "Hearts and hunger bar for you, smooth health bars on mobs", ConfigScreen::vanillaBars),
                f("Run Profit", "💰|FFD54A", "Crowns you made each run", ConfigScreen::runProfit),
                f("Crafting", "🔨|D9A066", "Track crafts: materials listed, outlined and protected", ConfigScreen::crafting),
                f("Ability Timers", "⏳|7FD8FF", "Your R and F abilities: active and cooldown timers", ConfigScreen::abilityHud),
                f("Highlights", "★|FFF27A", "Outlines loot, chests, mimics and mobs in dungeons", ConfigScreen::lootHighlight),
                f("Attack Helper", "🪓|E0E0E0", "Crosshair changes colour when your hit is fully charged", ConfigScreen::attackHelper),
                f("Parry Helper", "⛨|9FB4FF", "Learns mob attacks, tells you when to parry", ConfigScreen::parryHelper),
                f("Dungeon Map", "🗺|8FE08F", "Hold Tab, click a spot, get the fastest way there", ConfigScreen::dungeonMap)),
            cat("Visuals", "🌟|D49BFF",
                f("Viewmodel", "👁|FFD3A8", "Where your held item sits, only in your view", ConfigScreen::viewmodel),
                f("Visual Words", "📝|FFFFFF", "Swap words in chat and on items", ConfigScreen::words),
                f("Hide Armor", "👕|B8B8B8", "Hide the armor you wear, with a key", ConfigScreen::hideArmor)),
            cat("Chat", "💬|FFFFFF",
                f("Chat", "✉|DDDDDD", "Longer chat, kept chat, repeated messages counted", ConfigScreen::chat),
                f("Chat Rules", "⚖|FF8A65", "Hide, recolour or react to chat messages", ConfigScreen::chatRules),
                f("Emojis", "😺|FFE066", "Discord emojis like :sob: drawn in chat", ConfigScreen::emojis),
                f("Chat Filters", "⛔|FF6B6B", "Hides spammy messages", ConfigScreen::chatFilters),
                f("Auto Meower", "🎵|FFB3D9", "Someone meows, you meow back, wherever they said it", ConfigScreen::autoMeow)),
            cat("Cosmetics", "✿|FF9AD5",
                f("Cat Ears", "🐈|FFB3D9", "Little pixel cat ears that flick", ConfigScreen::catEars),
                f("Cat Tail", "🌀|FFB3D9", "A tail that swishes, more when you walk", ConfigScreen::catTail),
                f("Capes", "🚩|B07CFF", "Animated capes, or your own image", ConfigScreen::capes),
                f("Auras", "✴|FFF27A", "Bats, hearts, sparkles or cats around you", ConfigScreen::auras),
                f("Pets", "🐾|FF7EB6", "A little cat floating by your shoulder", ConfigScreen::pets)),
            cat("Misc", "🛠|BBBBBB",
                f("Command Keybinds", "🔑|DDDDDD", "Keys that run commands", ConfigScreen::commandBinds),
                f("Item Protection", "🔒|FFD54A", "Stops protected items being dropped or sold", ConfigScreen::protection),
                f("Spotify", "♪|1ED760", "What's playing, with keys to skip", ConfigScreen::spotify),
                f("Discord Status", "👾|8FA1FF", "Shows what you're doing on Discord", ConfigScreen::discord),
                f("Theme", "🌓|C08CFF", "Galaxy, Gray, Cat or your own colours", ConfigScreen::theme),
                f("HUD", "✥|9AD0FF", "Move and style the on-screen displays", ConfigScreen::hud))));
    }

    private static MenuScreen.Category cat(String name, String icon, MenuScreen.Feature... fs) { return new MenuScreen.Category(name, icon, List.of(fs)); }
    private static MenuScreen.Feature f(String name, String icon, String desc, Supplier<List<Row>> rows) { return new MenuScreen.Feature(name, icon, desc, rows); }

    private static Config.Root c() { return Config.get(); }
    private static Screen current() { return Minecraft.getInstance().gui.screen(); }
    private static void go(Screen s) { Minecraft.getInstance().gui.setScreen(s); }

    private static final String[] MATCH = {"EQUALS", "CONTAINS", "STARTS_WITH", "ENDS_WITH", "REGEX"};
    private static final String[] MODS = {"ANY", "NONE", "SHIFT", "CTRL", "ALT"};
    private static final String COSMETIC_NOTE = "Client-side: only you see it, on your own player.";
    private static final int[] THEMES = {0, 1, 3, 4};

    private static String tenths(int x) { return x == 0 ? "0" : String.format(java.util.Locale.ROOT, "%+.1fpx", x / 10f); }

    // ------------------------------------------------------------------ Chat filters (none yet: Kokito adds them as he finds spam)
    private static List<Row> chatFilters() {
        Config.ChatCfg ch = c().chat;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Chat filters", "Hides spammy messages. None yet: tell Claude which ones to add.", () -> ch.chatFilters, x -> ch.chatFilters = x));
        return r;
    }

    private static List<Row> protection() {
        Config.Misc k = c().misc;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("Item Protection"));
        r.add(Row.toggle("Item protection", "Protected items can't be dropped or sold to NPCs (the click just isn't sent).", () -> k.protection, x -> k.protection = x));
        r.add(Row.key("Protect key", "Put the mouse over an item in any menu (or hold it) and press this to protect or unprotect it.", () -> k.keyProtect, x -> k.keyProtect = x));
        r.add(Row.toggle("Star on protected items", "A small star in the corner, in menus and the hotbar.", () -> k.protectStar, x -> k.protectStar = x));
        r.add(Row.button("Unprotect everything", "", () -> k.protectedItems.size() + " protected", () -> { k.protectedItems.clear(); Config.save(); }));
        return r;
    }

    private static List<Row> parryHelper() {
        var rg = Config.get().ravengard;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Parry helper", "Learns while you play: a mob sound that keeps coming right before a hit becomes an attack. Then it shows PARRY with a bar that runs out when to press (your ping counted). Attacks you couldn't block or parry show HEAVY. /mg parry lists what it learned.",
            () -> rg.parryHelper, x -> rg.parryHelper = x));
        r.add(Row.button("Press earlier", "How much earlier than the hit the bar runs out (on top of your ping). Click to change.", () -> rg.parryEarlyMs + " ms",
            () -> { rg.parryEarlyMs = rg.parryEarlyMs >= 300 ? 0 : rg.parryEarlyMs + 50; Config.save(); }));
        r.add(Row.button("Forget everything", "Starts learning again from nothing.", () -> "", dev.meowgard.ravengard.ParryHelper::reset));
        return r;
    }

    private static List<Row> dungeonMap() {
        var rg = Config.get().ravengard;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Dungeon map", "Hold Tab in a dungeon: the mouse moves a cursor instead of your camera, scroll zooms, left click picks where to go, right click clears it. Turn off to get Ravengard's own Tab map back.",
            () -> rg.map, x -> rg.map = x));
        r.add(Row.cycle("Trail in the world", "How the path shows in the world: dust particles, fewer of them (if you lag), a thin line, or off (minimap and Tab map only).",
            new String[]{"Clouds", "Dust", "Line", "Off"}, () -> rg.mapWorldLine ? Math.min(2, rg.mapTrail) : 3, x -> { rg.mapTrail = x; rg.mapWorldLine = x != 3; }));
        r.add(Row.key("Cursor key", "With the Tab map open your camera moves as usual; this key gives you the cursor to click a spot.", () -> rg.mapCursorKey, x -> rg.mapCursorKey = x));
        r.add(Row.toggle("Cursor key toggles", "On: press the key once for the cursor, again to get your camera back. Off: hold it.", () -> rg.mapCursorToggle, x -> rg.mapCursorToggle = x));
        r.add(Row.toggle("Minimap", "Our own minimap with Hypixel's frame and your path, always on in dungeons; hides Hypixel's minimap. Move it with /mg gui.", () -> rg.miniMap, x -> rg.miniMap = x));
        r.add(Row.button("Path colour", "", () -> String.format(java.util.Locale.ROOT, "#%06X", rg.mapPathColor),
            () -> go(new ColorPickerScreen(current(), "Path colour", rg.mapPathColor, x -> rg.mapPathColor = x))).swatch(() -> rg.mapPathColor));
        return r;
    }

    private static List<Row> abilityHud() {
        var rg = Config.get().ravengard;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Ability timers", "Shows your R and F abilities in dungeons. Blue while one is active, grey while it cools down (from the item's lore; an earring's Ability Cooldown Reduction counts). Move it with /mg gui.",
            () -> rg.abilityHud, x -> rg.abilityHud = x));
        r.add(Row.toggle("Storm & portal timer", "When the storm moves next and when exit portals can spawn (S = single, C = cluster), from times measured in real games. Move it with /mg gui.",
            () -> rg.stormTimer, x -> rg.stormTimer = x));
        return r;
    }

    private static List<Row> attackHelper() {
        var rg = Config.get().ravengard;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Attack helper", "Your crosshair (from your texture pack, only recoloured) is one colour while the attack bar loads and another when it's full.",
            () -> rg.attackHelper, x -> rg.attackHelper = x));
        r.add(Row.toggle("Bow charge bar", "A thin bar under your crosshair while drawing a bow; green when fully drawn. Move it with /mg gui.",
            () -> rg.bowCharge, x -> rg.bowCharge = x));
        r.add(Row.toggle("Weapon DPS", "Adds a DPS line under a weapon's stats in its tooltip (damage x attacks per second, fully charged).",
            () -> rg.weaponDps, x -> rg.weaponDps = x));
        r.add(Row.toggle("Upgrade badges", "Gear better than what you wear gets a small diamond in the slot corner (green = better in everything, gold = trade-off) and a \"Compared to what you wear\" list in its tooltip.",
            () -> rg.upgrades, x -> rg.upgrades = x));
        r.add(Row.button("Ready colour", "", () -> String.format(java.util.Locale.ROOT, "#%06X", rg.attackReadyColor),
            () -> go(new ColorPickerScreen(current(), "Ready colour", rg.attackReadyColor, x -> rg.attackReadyColor = x))).swatch(() -> rg.attackReadyColor));
        r.add(Row.button("Loading colour", "", () -> String.format(java.util.Locale.ROOT, "#%06X", rg.attackLoadingColor),
            () -> go(new ColorPickerScreen(current(), "Loading colour", rg.attackLoadingColor, x -> rg.attackLoadingColor = x))).swatch(() -> rg.attackLoadingColor));
        return r;
    }

    private static List<Row> lootHighlight() {
        Config.Ravengard rg = c().ravengard;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Highlights", "Outlines loot and chests you can pick up or open (they have a clickable box; decorations don't), mimics and, if on, mobs.",
            () -> rg.lootHighlight, x -> rg.lootHighlight = x));
        r.add(Row.toggle("Through walls", "Also show the outlines behind walls.", () -> rg.lootThroughWalls, x -> rg.lootThroughWalls = x));
        r.add(Row.button("Colour", "", () -> String.format(java.util.Locale.ROOT, "#%06X", rg.lootColor),
            () -> go(new ColorPickerScreen(current(), "Loot colour", rg.lootColor, x -> rg.lootColor = x))).swatch(() -> rg.lootColor));
        r.add(Row.button("Mimic colour", "Sleeping mimics (like the pink bottle) get this colour. Chest mimics look and sound like normal chests until you click them, so they can't be shown.",
            () -> String.format(java.util.Locale.ROOT, "#%06X", rg.mimicColor),
            () -> go(new ColorPickerScreen(current(), "Mimic colour", rg.mimicColor, x -> rg.mimicColor = x))).swatch(() -> rg.mimicColor));
        r.add(Row.cycle("Loot style", "Box = outline of the clickable box; Filled box = also filled; Glow = outline around the model itself (like the glowing effect); Glow + filled box = both.", new String[]{"Box", "Filled", "Glow", "Glow+fill"}, () -> rg.lootStyle, x -> rg.lootStyle = x));
        r.add(Row.cycle("Mimic style", "", new String[]{"Box", "Filled", "Glow", "Glow+fill"}, () -> rg.mimicStyle, x -> rg.mimicStyle = x));
        r.add(Row.toggle("Mobs", "Also outline mobs.", () -> rg.mobHighlight, x -> rg.mobHighlight = x));
        r.add(Row.toggle("Teammates", "Your teammates (the players on Hypixel's map markers) glow, on your screen only.", () -> rg.teammateGlow, x -> rg.teammateGlow = x));
        r.add(Row.toggle("Boss portal", "Outlines the boss portal in its own colour (uses the Loot style).", () -> rg.bossPortal, x -> rg.bossPortal = x));
        r.add(Row.cycle("Mob style", "", new String[]{"Box", "Filled", "Glow", "Glow+fill"}, () -> rg.mobStyle, x -> rg.mobStyle = x));
        r.add(Row.button("Mob colour", "", () -> String.format(java.util.Locale.ROOT, "#%06X", rg.mobColor),
            () -> go(new ColorPickerScreen(current(), "Mob colour", rg.mobColor, x -> rg.mobColor = x))).swatch(() -> rg.mobColor));
        return r;
    }

    private static List<Row> crafting() {
        Config.Ravengard rg = c().ravengard;
        List<Row> r = new ArrayList<>();
        r.add(Row.key("Track key", "In the Crafting menu, put the mouse over a blueprint and press this to track it (again to stop). "
            + "Its materials show in the Crafting HUD (/mg gui), get an outline and are protected from selling; the protect key unprotects one.",
            () -> rg.craftKey, x -> rg.craftKey = x));
        r.add(Row.button("Material colour", "", () -> String.format(java.util.Locale.ROOT, "#%06X", rg.craftColor),
            () -> go(new ColorPickerScreen(current(), "Material colour", rg.craftColor, x -> rg.craftColor = x))).swatch(() -> rg.craftColor));
        r.add(Row.button("Tracking", "Click to stop tracking all of them.", () -> rg.crafts.isEmpty() ? "nothing" : rg.crafts.size() + " craft" + (rg.crafts.size() == 1 ? "" : "s"),
            () -> { rg.crafts.clear(); Config.save(); }));
        return r;
    }

    private static List<Row> runProfit() {
        Config.Ravengard rg = c().ravengard;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Run profit", "When the game starts (the 20 seconds message) it counts the Crowns your items are worth; "
            + "when you die or leave, it says what you made. Move the HUD with /mg gui.", () -> rg.runProfit, x -> rg.runProfit = x));
        r.add(Row.button("Reset", "Clears the session total and the current run. Same as /mg profit reset.", () -> "Reset",
            dev.meowgard.ravengard.RunTracker::reset));
        r.add(Row.toggle("Match summary", "When a run ends: a short summary in chat (result, who got you, time, kills, loot and profit). Only you see it.", () -> rg.matchSummary, x -> rg.matchSummary = x));
        r.add(Row.header("Item values"));
        r.add(Row.toggle("Value on items", "Each item's crown value, small at the top of its slot in menus.", () -> rg.itemValue, x -> rg.itemValue = x));
        r.add(Row.toggle("Outline valuable items", "Items worth at least the amount below get an outline in menus (chests too), and loot in the dungeon whose kind you've seen before.",
            () -> rg.valuable, x -> rg.valuable = x));
        r.add(Row.num("Valuable from", "Crowns an item has to be worth.", 1, 500, 1, () -> rg.valuableMin, x -> rg.valuableMin = x));
        r.add(Row.button("Valuable colour", "", () -> String.format(java.util.Locale.ROOT, "#%06X", rg.valuableColor),
            () -> go(new ColorPickerScreen(current(), "Valuable colour", rg.valuableColor, x -> rg.valuableColor = x))).swatch(() -> rg.valuableColor));
        return r;
    }

    private static List<Row> vanillaBars() {
        Config.Ravengard rg = c().ravengard;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Vanilla bars", "Ravengard's health bar becomes 10 hearts (each one 10% of your health) and its stamina bar the hunger bar. "
            + "Pictures from your resource pack, or the game's hardcore hearts. Only on your screen.", () -> rg.vanillaBars, x -> rg.vanillaBars = x));
        r.add(Row.toggle("Numbers above", "Your health and stamina (130/312) as text. Move and resize them with /mg gui.", () -> rg.barNumbers, x -> rg.barNumbers = x));
        r.add(Row.toggle("Mob health bars", "The 10 squares above mobs become one smooth bar (green to red), with a white part that drains after a hit. Only on your screen.", () -> rg.mobBars, x -> rg.mobBars = x));
        return r;
    }

    // ------------------------------------------------------------------ Discord
    private static List<Row> discord() {
        Config.Discord d = c().discord;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("Discord status"));
        r.add(Row.toggle("Discord status", "Shows what you're doing on your Discord profile while you're on Hypixel.", () -> d.enabled, x -> d.enabled = x));
        String[] lines = dev.meowgard.discord.DiscordStatus.LINES, names = dev.meowgard.discord.DiscordStatus.LINE_NAMES;
        r.add(Row.cycle("First line", "", names, () -> idx(lines, d.line1), x -> d.line1 = lines[x]));
        if ("CUSTOM".equals(d.line1)) r.add(Row.text("First line text", "", () -> d.line1Text, x -> d.line1Text = x));
        r.add(Row.cycle("Second line", "", names, () -> idx(lines, d.line2), x -> d.line2 = lines[x]));
        if ("CUSTOM".equals(d.line2)) r.add(Row.text("Second line text", "", () -> d.line2Text, x -> d.line2Text = x));
        r.add(Row.toggle("Show time played", "", () -> d.showTime, x -> d.showTime = x));
        r.add(Row.button("Status", "Discord has to be open on this computer.", () -> d.enabled ? dev.meowgard.discord.DiscordStatus.status() : "off", () -> {}));
        r.add(Row.text("Discord app id", "Your own Discord application (discord.com/developers): its name is what your status shows. Empty = the built-in Ravengard app (crypt / ruins / spawn pictures).", () -> d.appId, x -> d.appId = x.trim()));
        r.add(Row.text("Picture", "The name of a picture uploaded to that app's Rich Presence art. Empty = none.", () -> d.picture, x -> d.picture = x.trim()));
        r.add(Row.toggle("Pictures by place", "Uses the pictures named crypt, ruins and town from your app instead (upload those 3).", () -> d.placePictures, x -> d.placePictures = x));
        return r;
    }

    /** A reset that asks first: "Do you really want to ...?" Yes / No. */
    private static Runnable confirm(String what, Runnable action) {
        return () -> {
            Screen back = current();
            go(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> { if (yes) action.run(); go(back); },
                net.minecraft.network.chat.Component.literal("Do you really want to " + what + "?"), net.minecraft.network.chat.Component.literal("This can't be undone.")));
        };
    }

    private static List<Row> chatRules() {
        Config.ChatCfg ch = c().chat;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("Chat rules"));
        r.add(Row.toggle("Chat rules", "Hide messages, or show a title / play a sound when one matches.", () -> ch.chatRules, v -> ch.chatRules = v));
        r.add(Row.header("Rules"));
        r.addAll(inlineList("Chat rule", ch.rules, rule -> (rule.enabled ? "§a" : "§c") + rule.name, ConfigScreen::ruleRows, Config.ChatRule::new, "+ Add a rule"));
        return r;
    }

    private static List<Row> commandBinds() {
        Config.ChatCfg ch = c().chat;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("Command keybinds"));
        r.add(Row.toggle("Command keybinds", "Press a key to run a command or say something.", () -> ch.commandKeybinds, v -> ch.commandKeybinds = v));
        r.add(Row.header("Binds"));
        r.addAll(inlineList("Command keybind", ch.binds, b -> (b.enabled ? "§a" : "§c") + b.name + " §8[" + Keys.name(b.key) + "] §7" + b.command,
            ConfigScreen::bindRows, Config.CommandBind::new, "+ Add a bind"));
        return r;
    }

    private static List<Row> words() {
        Config.ChatCfg ch = c().chat;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("Visual words"));
        r.add(Row.toggle("Visual words", "Swap words for other text or colours, only on your screen. Birdflop hex works.", () -> ch.visualWords, v -> ch.visualWords = v));
        r.add(Row.header("Words"));
        r.addAll(inlineList("Visual word", ch.words, w -> (w.enabled ? "§a" : "§c") + w.phrase + " §8→ §f" + dev.meowgard.core.Hex.parse(w.replacement).getString(),
            ConfigScreen::wordRows, Config.WordRule::new, "+ Add a word"));
        return r;
    }

    private static List<Row> ruleRows(Config.ChatRule x) {
        List<Row> r = new ArrayList<>();
        r.add(Row.text("Name", "", () -> x.name, v -> x.name = v));
        r.add(Row.toggle("Enabled", "", () -> x.enabled, v -> x.enabled = v));
        r.add(Row.text("Match text", "", () -> x.match, v -> x.match = v));
        r.add(Row.cycle("Match type", "", MATCH, () -> idx(MATCH, x.matchType), v -> x.matchType = MATCH[v]));
        r.add(Row.toggle("Case sensitive", "", () -> x.caseSensitive, v -> x.caseSensitive = v));
        r.add(Row.toggle("Hide message", "", () -> x.cancel, v -> x.cancel = v));
        r.add(Row.text("Title", "Shown on screen when it matches.", () -> x.title, v -> x.title = v));
        r.add(Row.num("Title time (ticks)", "", 5, 200, 5, () -> x.titleStay, v -> x.titleStay = v));
        r.add(Row.text("Sound", "e.g. minecraft:block.note_block.pling", () -> x.sound, v -> x.sound = v));
        return r;
    }

    private static List<Row> bindRows(Config.CommandBind x) {
        List<Row> r = new ArrayList<>();
        r.add(Row.text("Name", "", () -> x.name, v -> x.name = v));
        r.add(Row.toggle("Enabled", "", () -> x.enabled, v -> x.enabled = v));
        r.add(Row.key("Key", "", () -> x.key, v -> x.key = v));
        r.add(Row.cycle("Modifier", "ANY = whatever else you hold.", MODS, () -> idx(MODS, x.modifier), v -> x.modifier = MODS[v]));
        r.add(Row.text("Command", "With / for a command, without to say it in chat.", () -> x.command, v -> x.command = v));
        r.add(Row.toggle("Also in menus", "", () -> x.allowInGui, v -> x.allowInGui = v));
        return r;
    }

    private static List<Row> wordRows(Config.WordRule x) {
        List<Row> r = new ArrayList<>();
        r.add(Row.text("Phrase", "The text to replace.", () -> x.phrase, v -> x.phrase = v));
        r.add(Row.text("Replacement", "&a, &#RRGGBB, <#RRGGBB>, &x&R&R&G&G&B&B all work.", () -> x.replacement, v -> x.replacement = v));
        r.add(Row.toggle("Enabled", "", () -> x.enabled, v -> x.enabled = v));
        r.add(Row.toggle("Case sensitive", "", () -> x.caseSensitive, v -> x.caseSensitive = v));
        return r;
    }

    private static Row speed(String label, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
        return Row.num(label, "How fast it animates.", 10, 300, 10, get, set).fmt(x -> x + "%");
    }

    private static Row preview(dev.meowgard.cosmetics.Cosmetics.Kind k, String[] names, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
        return Row.custom("Preview", new PreviewBox(k, names, get, set));
    }

    private static List<Row> capes() {
        Config.Cosmetics c = Config.get().cosmetics;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Capes", COSMETIC_NOTE, () -> c.capeOn, x -> c.capeOn = x));
        r.add(preview(dev.meowgard.cosmetics.Cosmetics.Kind.CAPE, dev.meowgard.cosmetics.Cosmetics.CAPES, () -> c.capeStyle, x -> c.capeStyle = x));
        r.add(speed("Animation speed", () -> c.capeSpeed, x -> c.capeSpeed = x));
        r.add(Row.header("Your image"));
        r.add(Row.button("Image", "A PNG from the capes folder: a normal 64x32-layout cape (any size), or frames stacked top to bottom to animate. Click for the next one.",
            () -> c.capeFile.isEmpty() ? "none" : c.capeFile, () -> {
                List<String> fs = dev.meowgard.cosmetics.Cosmetics.capeFiles();
                if (fs.isEmpty()) { c.capeFile = ""; return; }
                c.capeFile = fs.get((fs.indexOf(c.capeFile) + 1) % fs.size());
                c.capeStyle = 3;
                Config.save();
            }));
        r.add(Row.button("Open capes folder", "", () -> "open", dev.meowgard.cosmetics.Cosmetics::openCapes));
        return r;
    }

    private static List<Row> catEars() {
        Config.Cosmetics c = Config.get().cosmetics;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Cat Ears", COSMETIC_NOTE, () -> c.ears, x -> c.ears = x));
        r.add(preview(dev.meowgard.cosmetics.Cosmetics.Kind.EARS, dev.meowgard.cosmetics.Cosmetics.COLORS, () -> c.earColor, x -> c.earColor = x));
        r.add(Row.toggle("Match armor", "Your helmet's colour: a dyed one's dye (animated dyes too), a head's most used colour on top.", () -> c.earsMatchArmor, x -> c.earsMatchArmor = x));
        r.add(speed("Animation speed", () -> c.catSpeed, x -> c.catSpeed = x));
        r.add(Row.header("Fit"));
        r.add(Row.num("Size", "Also Shift+scroll on the preview.", 40, 250, 10, () -> c.earSize, x -> c.earSize = x).fmt(x -> x + "%"));
        r.add(Row.num("Spacing", "Further apart or closer together.", -25, 25, 1, () -> c.earSpread, x -> c.earSpread = x).fmt(ConfigScreen::tenths));
        r.add(Row.num("Forward / back", "", -35, 35, 1, () -> c.earForward, x -> c.earForward = x).fmt(ConfigScreen::tenths));
        r.add(Row.num("Height", "", -25, 25, 1, () -> c.earHeight, x -> c.earHeight = x).fmt(ConfigScreen::tenths));
        r.add(Row.num("Tilt", "How far they lean outwards.", -30, 45, 1, () -> c.earTilt, x -> c.earTilt = x).fmt(x -> x + "°"));
        r.add(Row.button("Reset fit", "", () -> "reset", () -> { c.earSize = 100; c.earSpread = 0; c.earForward = 0; c.earHeight = 0; c.earTilt = 10; Config.save(); }));
        return r;
    }

    private static List<Row> catTail() {
        Config.Cosmetics c = Config.get().cosmetics;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Cat Tail", COSMETIC_NOTE, () -> c.tail, x -> c.tail = x));
        r.add(preview(dev.meowgard.cosmetics.Cosmetics.Kind.TAIL, dev.meowgard.cosmetics.Cosmetics.COLORS, () -> c.tailColor, x -> c.tailColor = x));
        r.add(Row.toggle("Match armor", "Your leggings' dye colour (animated dyes too).", () -> c.tailMatchArmor, x -> c.tailMatchArmor = x));
        r.add(speed("Animation speed", () -> c.catSpeed, x -> c.catSpeed = x));
        r.add(Row.header("Fit"));
        r.add(Row.num("Length", "Also Shift+scroll on the preview.", 3, 20, 1, () -> c.tailLength, x -> c.tailLength = x));
        r.add(Row.num("Curl", "Up (+) or drooping down (-).", -100, 100, 5, () -> c.tailCurl, x -> c.tailCurl = x).fmt(x -> x + "%"));
        r.add(Row.num("Side", "Point it to one side.", -90, 90, 5, () -> c.tailSide, x -> c.tailSide = x).fmt(x -> x + "°"));
        r.add(Row.num("Height", "Higher or lower on your back.", -40, 30, 1, () -> c.tailHeight, x -> c.tailHeight = x).fmt(ConfigScreen::tenths));
        r.add(Row.button("Reset fit", "", () -> "reset", () -> { c.tailLength = 9; c.tailCurl = 50; c.tailSide = 0; c.tailHeight = 0; Config.save(); }));
        return r;
    }

    private static List<Row> auras() {
        Config.Cosmetics c = Config.get().cosmetics;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Auras", COSMETIC_NOTE, () -> c.auraOn, x -> c.auraOn = x));
        r.add(preview(dev.meowgard.cosmetics.Cosmetics.Kind.AURA, dev.meowgard.cosmetics.Cosmetics.AURAS, () -> c.auraStyle, x -> c.auraStyle = x));
        r.add(speed("Animation speed", () -> c.auraSpeed, x -> c.auraSpeed = x));
        r.add(Row.num("Amount", "How many bats, hearts, sparkles or cats.", 5, 100, 5, () -> c.auraAmount, x -> c.auraAmount = x).fmt(x -> x + "%"));
        return r;
    }

    private static List<Row> pets() {
        Config.Cosmetics c = Config.get().cosmetics;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Pets", COSMETIC_NOTE + " Slime sprites by Lin-ain (itch.io).", () -> c.petOn, x -> c.petOn = x));
        String[] all = dev.meowgard.cosmetics.Cosmetics.PETS;
        int from = c.petGroup == 1 ? 7 : 0, to = c.petGroup == 1 ? all.length : 7;
        r.add(Row.cycle("Type", "", new String[]{"Cats", "Slimes"}, () -> c.petGroup, x -> { c.petGroup = x; c.petStyle = x == 1 ? 7 : 0; }));
        r.add(Row.custom("Preview", new PreviewBox(dev.meowgard.cosmetics.Cosmetics.Kind.PET, java.util.Arrays.copyOfRange(all, from, to),
            () -> c.petStyle >= from && c.petStyle < to ? c.petStyle - from : 0, x -> c.petStyle = from + x).offset(from)));
        r.add(speed("Animation speed", () -> c.petSpeed, x -> c.petSpeed = x));
        r.add(Row.num("Size", "", 50, 250, 10, () -> c.petSize, x -> c.petSize = x).fmt(x -> x + "%"));
        r.add(Row.cycle("Shoulder", "", new String[]{"Left", "Right"}, () -> c.petSide, x -> c.petSide = x));
        return r;
    }

    private static List<Row> hideArmor() {
        Config.Cosmetics c = Config.get().cosmetics;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Hide Armor", "Your armor and head items aren't drawn on you. Only on your own screen: everyone else still sees it.", () -> c.hideArmor, x -> c.hideArmor = x));
        r.add(Row.key("Toggle key", "Hides / shows your armor.", () -> c.keyHideArmor, x -> c.keyHideArmor = x));
        return r;
    }

    private static List<Row> viewmodel() {
        Config.Visual v = c().visual;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("Viewmodel"));
        r.add(Row.toggle("Viewmodel", "Changes how your held item looks to you. Nobody else sees it.", () -> v.viewmodel, x -> v.viewmodel = x));
        r.add(Row.toggle("Show your own name tag", "Your name above your head in third person (F5). Only on your screen.", () -> v.ownNameTag2, x -> v.ownNameTag2 = x));
        r.add(Row.toggle("No Haste swing", "", () -> v.vmNoHaste, x -> v.vmNoHaste = x));
        r.add(Row.toggle("No equip animation", "", () -> v.vmNoEquipAnim, x -> v.vmNoEquipAnim = x));
        r.add(Row.toggle("No bow swing", "", () -> v.vmNoBowSwing, x -> v.vmNoBowSwing = x));
        r.add(Row.toggle("Apply to empty hand", "", () -> v.vmApplyToHand, x -> v.vmApplyToHand = x));
        r.add(Row.num("Swing length (ticks, 0 = normal)", "", 0, 40, 1, () -> v.vmSwingSpeed, x -> v.vmSwingSpeed = x));
        r.add(Row.header("Position"));
        r.add(f("Offset X", () -> v.vmOffsetX, x -> v.vmOffsetX = x));
        r.add(f("Offset Y", () -> v.vmOffsetY, x -> v.vmOffsetY = x));
        r.add(f("Offset Z", () -> v.vmOffsetZ, x -> v.vmOffsetZ = x));
        r.add(Row.header("Scale"));
        r.add(f("Scale X", () -> v.vmScaleX, x -> v.vmScaleX = x));
        r.add(f("Scale Y", () -> v.vmScaleY, x -> v.vmScaleY = x));
        r.add(f("Scale Z", () -> v.vmScaleZ, x -> v.vmScaleZ = x));
        r.add(Row.header("Rotation"));
        r.add(deg("Rotation X", () -> v.vmRotX, x -> v.vmRotX = x));
        r.add(deg("Rotation Y", () -> v.vmRotY, x -> v.vmRotY = x));
        r.add(deg("Rotation Z", () -> v.vmRotZ, x -> v.vmRotZ = x));
        r.add(Row.header("Swing"));
        r.add(f("Swing X", () -> v.vmSwingX, x -> v.vmSwingX = x));
        r.add(f("Swing Y", () -> v.vmSwingY, x -> v.vmSwingY = x));
        r.add(f("Swing Z", () -> v.vmSwingZ, x -> v.vmSwingZ = x));
        return r;
    }

    /** A float shown and stepped in hundredths. */
    private static Row f(String label, Supplier<Float> get, java.util.function.Consumer<Float> set) {
        return Row.num(label, "Steps of 0.05.", -500, 500, 5, () -> Math.round(get.get() * 100), x -> set.accept(x / 100f))
            .fmt(x -> String.format(java.util.Locale.ROOT, "%.2f", x / 100f));
    }

    private static Row deg(String label, Supplier<Float> get, java.util.function.Consumer<Float> set) {
        return Row.num(label, "", -180, 180, 5, () -> Math.round(get.get()), x -> set.accept((float) x)).fmt(x -> x + "°");
    }

    private static List<Row> emojis() {
        Config.ChatCfg c = Config.get().chat;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Emojis", "Discord-style :sob: :skull: :fire: :heart: and emoji characters are drawn as emojis in chat. Only on your screen: others see the text. Pictures: Twemoji (Twitter / jdecked), CC-BY 4.0.",
            () -> c.emojis, x -> c.emojis = x));
        return r;
    }

    private static List<Row> chat() {
        Config.ChatCfg ch = c().chat;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("Chat"));
        r.add(Row.toggle("Longer chat", "Keeps far more than vanilla's 100 messages, to scroll back through.", () -> ch.bigChat, x -> ch.bigChat = x));
        r.add(Row.num("Messages kept", "", 1000, 32768, 1000, () -> ch.chatLimit, x -> ch.chatLimit = x));
        r.add(Row.toggle("Keep chat when you leave", "Leaving a server or world doesn't clear the chat (F3+D still does).", () -> ch.keepChat, x -> ch.keepChat = x));
        r.add(Row.toggle("Count repeated messages", "The same message again: the old one goes and the new one gets (2x), (3x)... Blank lines and dividers are left alone.", () -> ch.compact, x -> ch.compact = x));
        r.add(Row.num("Look back", "How many recent messages it checks for the same one (1 = only right before).", 1, 20, 1, () -> ch.compactLookback, x -> ch.compactLookback = x).fmt(x -> x + (x == 1 ? " message" : " messages")));
        return r;
    }

    private static List<Row> autoMeow() {
        Config.ChatCfg ch = c().chat;
        List<Row> r = new ArrayList<>();
        r.add(Row.toggle("Auto meower", "When someone says meow, mrrp, mrow or nya, you answer with a random meow where they said it. "
            + "It waits a moment, and answers anyone at most every 4 s, so it can't spam.", () -> ch.autoMeow, x -> ch.autoMeow = x));
        r.add(Row.num("Cooldown per person", "Seconds before it answers the same person again.", 1, 120, 1, () -> ch.meowCooldown, x -> ch.meowCooldown = x).fmt(x -> x + "s"));
        r.add(Row.header("Answer in"));
        r.add(Row.toggle("All chat", "", () -> ch.meowAll, x -> ch.meowAll = x));
        r.add(Row.toggle("Party chat", "", () -> ch.meowParty, x -> ch.meowParty = x));
        r.add(Row.toggle("Guild chat", "Officer chat too", () -> ch.meowGuild, x -> ch.meowGuild = x));
        r.add(Row.toggle("Co-op chat", "", () -> ch.meowCoop, x -> ch.meowCoop = x));
        r.add(Row.toggle("Private messages", "Answered with /msg", () -> ch.meowDm, x -> ch.meowDm = x));
        r.add(Row.header("Says (one at random)"));
        r.addAll(inlineList("Meow reply", ch.meowReplies, x -> x.text, x -> List.of(Row.text("Says", "", () -> x.text, v -> x.text = v)),
            Config.MeowReply::new, "+ Add a reply"));
        return r;
    }

    private static List<Row> theme() {
        Config.Misc m = c().misc;
        List<Row> r = new ArrayList<>();
        r.add(Row.cycle("Theme", "How the Meowgard menus and HUD panels look.", new String[]{"Galaxy", "Gray", "Cat", "Custom"}, () -> {
            for (int i = 0; i < THEMES.length; i++) if (THEMES[i] == dev.meowgard.gui.Look.theme()) return i;
            return 0;
        }, x -> m.theme = THEMES[x]));
        r.add(Row.num("Opacity", "How solid the menu windows are. Lower lets the game show through.", 20, 100, 5, () -> m.opacity, x -> m.opacity = x).fmt(x -> x + "%"));
        r.add(Row.toggle("Text shadow", "A shadow under the text in Meowgard HUDs and menus, so it's easier to read.", () -> m.textShadow, x -> m.textShadow = x));
        r.add(Row.num("HUD opacity", "How solid the HUD panels are (every HUD, and the HUD-style tab list and scoreboard). Lower lets the game show through.", 0, 100, 5, () -> m.hudOpacity, x -> m.hudOpacity = x).fmt(x -> x + "%"));
        r.add(Row.num("Brightness", "How bright the menus and HUD panels are. Turn it down if the Cat theme is too bright; text flips to light when it gets dark.", 30, 100, 5, () -> m.brightness, x -> m.brightness = x).fmt(x -> x + "%"));
        if (m.theme == 4) {
            r.add(Row.button("Background colour", "The menu's colour. Text turns dark or light to match.", () -> String.format(java.util.Locale.ROOT, "#%06X", m.customBg),
                () -> go(new ColorPickerScreen(current(), "Background colour", m.customBg, x -> m.customBg = x))).swatch(() -> m.customBg));
            r.add(Row.button("Accent colour", "Switches, sliders, highlights and HUD edges.", () -> String.format(java.util.Locale.ROOT, "#%06X", m.customAccent),
                () -> go(new ColorPickerScreen(current(), "Accent colour", m.customAccent, x -> m.customAccent = x))).swatch(() -> m.customAccent));
        }
        r.add(Row.cycle("Menu font", "Rounded (Fredoka, close to Discord's Monkey Bars), Smooth (Inter), or Pack (whatever font your resource pack has).",
            new String[]{"Rounded", "Smooth", "Pack"}, () -> m.menuFont, x -> m.menuFont = x));
        return r;
    }

    private static List<Row> spotify() {
        Config.Spotify s = c().spotify;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("Spotify HUD"));
        r.add(Row.toggle("Spotify HUD", "Song, time and cover from the Spotify app (Windows), nothing to link or install.", () -> s.enabled, x -> s.enabled = x));
        r.add(Row.cycle("Background", "", new String[]{"Panel", "None"}, () -> s.background == 1 ? 1 : 0, x -> s.background = x));
        r.add(Row.cycle("Text align", "", new String[]{"Left", "Centre", "Right"}, () -> s.textAlign, x -> s.textAlign = x));
        r.add(Row.num("Hide when paused (s, 0 = never)", "", 0, 600, 5, () -> s.hideWhenPausedSec, x -> s.hideWhenPausedSec = x));
        r.add(Row.header("Keys"));
        r.add(Row.combo("Previous song", "", () -> s.prev, x -> s.prev = x));
        r.add(Row.combo("Pause / play", "", () -> s.toggle, x -> s.toggle = x));
        r.add(Row.combo("Next song", "", () -> s.next, x -> s.next = x));
        return r;
    }

    private static List<Row> hud() {
        Config.Misc m = c().misc;
        List<Row> r = new ArrayList<>();
        r.add(Row.header("HUD"));
        r.add(Row.button("Move HUD", "Drag the HUD elements around. Same as /meowgard.gui.", () -> "", () -> go(new HudEditor(current()))));
        r.add(Row.toggle("Mod chat messages", "Status messages like 'Coal Clicker ON'.", () -> m.modMessages, x -> m.modMessages = x));
        r.add(Row.cycle("HUD marker", "What sits at the left of every HUD.", new String[]{"Line", "✦", "Nothing"}, () -> c().misc.hudMarker, x -> c().misc.hudMarker = x));
        r.add(Row.header("Updates"));
        r.add(Row.toggle("Auto-update", "Downloads new Meowgard versions and installs them when you close the game.", () -> m.autoUpdate, x -> m.autoUpdate = x));
        r.add(Row.button("Check now", "You're on " + dev.meowgard.core.Updater.version() + ".", dev.meowgard.core.Updater::status, () -> dev.meowgard.core.Updater.check(true)));
        r.add(Row.key("Open Meowgard key", "Same as /meowgard.", () -> m.keySettings, x -> m.keySettings = x));
        return r;
    }

    private static int idx(String[] arr, String v) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equalsIgnoreCase(v)) return i;
        return 0;
    }

    /** One row per entry (click = edit, right-click = delete) plus an add button, shown right in the page. */
    private static <T> List<Row> inlineList(String what, List<T> items, Function<T, String> label,
                                            Function<T, List<Row>> editor, Supplier<T> factory, String addLabel) {
        List<Row> r = new ArrayList<>();
        for (T item : new ArrayList<>(items)) {
            r.add(Row.button(label.apply(item), "Click to edit. ✕ deletes it.", () -> "edit", () -> go(editScreen(what, item, editor)))
                .onDelete(() -> { items.remove(item); Config.save(); }));
        }
        r.add(Row.button("§a" + addLabel, "", () -> "", () -> {
            T n = factory.get();
            items.add(n);
            Config.save();
            go(editScreen(what, n, editor));
        }));
        return r;
    }

    private static <T> Screen editScreen(String what, T item, Function<T, List<Row>> editor) {
        return new RowScreen(what, current(), List.of(new RowScreen.Tab("Edit", () -> editor.apply(item))));
    }
}
