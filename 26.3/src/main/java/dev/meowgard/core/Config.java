package dev.meowgard.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every setting, in config/meowgard/config.json. Missing fields keep the defaults written here, so
 * new options appear on their own after an update. Saved a moment after the last change.
 * First launch: copied from Meowtils' config if it's there (see {@link MeowtilsImport}).
 */
public final class Config {
    public static Gson GSON_PUBLIC;
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    static { GSON_PUBLIC = GSON; }
    public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("meowgard");
    private static final Path FILE = DIR.resolve("config.json");
    private static Root root = new Root();
    private static long saveAt = 0;

    private Config() {}

    public static Root get() { return root; }

    /** Every feature off: what a locked account gets. */
    private static Root clean() {
        Root r = new Root();
        r.chat.chatRules = false; r.chat.commandKeybinds = false; r.chat.visualWords = false;
        r.chat.bigChat = false; r.chat.keepChat = false; r.chat.compact = false; r.chat.emojis = false;
        r.chat.chatFilters = false; r.chat.autoMeow = false;
        r.visual.viewmodel = false;
        r.spotify.enabled = false; r.discord.enabled = false;
        return r;
    }

    /** Before the rename everything lived in config/meowguard with a "ravenguard" section: move it over once. */
    private static void migrate() {
        Path old = DIR.resolveSibling("meow" + "guard");
        if (Files.exists(DIR) || !Files.isDirectory(old)) return;
        try {
            try { Files.move(old, DIR); }
            catch (Exception e) {
                try (var walk = Files.walk(old)) {
                    for (Path p : walk.toList()) {
                        Path to = DIR.resolve(old.relativize(p).toString());
                        if (Files.isDirectory(p)) Files.createDirectories(to); else Files.copy(p, to);
                    }
                }
            }
            if (Files.exists(FILE)) Files.writeString(FILE, Files.readString(FILE).replace("\"raven" + "guard\"", "\"ravengard\""));
        } catch (Exception e) {
            Meow.LOG.error("Meowgard: could not move the old config folder", e);
        }
    }

    public static void load() {
        migrate();
        try {
            Files.createDirectories(DIR);
            if (Files.exists(FILE)) {
                Root r = GSON.fromJson(Files.readString(FILE), Root.class);
                if (r != null) root = r;
                // Kokito: Gray is the default theme; switch everyone still on the old default (Galaxy) once
                if (!root.misc.grayDefault) { root.misc.grayDefault = true; if (root.misc.theme == 0) root.misc.theme = 1; saveNow(); }
            } else {
                root = MeowtilsImport.firstRun();
                saveNow();
            }
        } catch (Exception e) {
            Meow.LOG.error("Meowgard: could not read config, using defaults", e);
        }
    }

    /** Ask for a save; written ~1s later so dragging a slider doesn't hammer the disk. */
    public static void save() { if (!Access.locked) saveAt = System.currentTimeMillis() + 1000; }

    /** This account isn't allowed: every feature off for the session; the saved settings stay as they were. */
    public static void lockDown() {
        root = clean();
        root.misc.autoUpdate = false;
        saveAt = 0;
    }

    public static void tick() {
        if (saveAt != 0 && System.currentTimeMillis() >= saveAt) saveNow();
    }

    public static void saveNow() {
        if (Access.locked) return;
        saveAt = 0;
        try {
            Files.createDirectories(DIR);
            Path tmp = DIR.resolve("config.json.tmp");
            Files.writeString(tmp, GSON.toJson(root));
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Meow.LOG.error("Meowgard: could not save config", e);
        }
    }

    // ------------------------------------------------------------------ the settings

    public static final class Root {
        public ChatCfg chat = new ChatCfg();
        public Visual visual = new Visual();
        public Spotify spotify = new Spotify();
        public Discord discord = new Discord();
        public Misc misc = new Misc();
        public Cosmetics cosmetics = new Cosmetics();
        public Ravengard ravengard = new Ravengard();
        public Map<String, HudPos> hud = new LinkedHashMap<>();
    }

    /** Client-side cosmetics, drawn only on your own player, only on your screen. Speeds and amounts are percentages. */
    public static final class Cosmetics {
        public boolean capeOn = false;
        /** 0 Starry Forest, 1 Sakura, 2 Aurora, 3 your own image. */
        public int capeStyle = 0;
        public String capeFile = "";
        public int capeSpeed = 100;
        public boolean ears = false, tail = false;
        public int earColor = 0, tailColor = 0;
        public boolean earsMatchArmor = false, tailMatchArmor = false;
        public int catSpeed = 100;
        /** Ears: size %, and where on your head (tenths of a skin pixel; tilt in degrees). */
        public int earSize = 100, earSpread = 0, earForward = 0, earHeight = 0, earTilt = 10;
        /** Tail: segments, curl % (negative droops), turn to the side (degrees), height on your back (tenths of a pixel). */
        public int tailLength = 9, tailCurl = 50, tailSide = 0, tailHeight = 0;
        public boolean auraOn = false;
        /** 0 bats, 1 hearts, 2 sparkles, 3 cats. */
        public int auraStyle = 0;
        public int auraSpeed = 100, auraAmount = 75;
        public boolean petOn = false;
        public int petStyle = 0;
        public int petSpeed = 100;
        /** Pet size %, and which shoulder (0 left, 1 right). */
        public int petSize = 100, petSide = 0;
        /** Which pets the preview flips through: 0 cats, 1 slimes. */
        public int petGroup = 0;
        /** Hide the armor (and head items) you wear, on your own screen only. */
        public boolean hideArmor = false;
        public int keyHideArmor = -1;
    }

    public static final class HudPos {
        public int x, y;
        public float scale = 1f;
        public HudPos() {}
        public HudPos(int x, int y) { this.x = x; this.y = y; }
    }

    public static final class ChatCfg {
        /** Discord emojis (:sob:) drawn in chat. */
        public boolean emojis = true;
        public boolean chatRules = true;
        public boolean chatFilters = true;
        public boolean autoMeow = true, meowAll = true, meowParty = true, meowGuild = true, meowCoop = true, meowDm = true;
        /** Seconds before the auto meower answers the same person again. */
        public int meowCooldown = 10;
        /** What the auto meower says (one picked at random). */
        public java.util.List<MeowReply> meowReplies = new java.util.ArrayList<>(java.util.stream.Stream.of("meow", "mrrp", "mrow", "meow :3", "mrrrp", "meoww", "mrreow")
            .map(MeowReply::new).toList());
        public List<ChatRule> rules = new ArrayList<>();
        public boolean commandKeybinds = true;
        public List<CommandBind> binds = new ArrayList<>();
        public boolean visualWords = true;
        public List<WordRule> words = new ArrayList<>();
        /** Chat Patches-style: keep this many messages (not 100), keep chat when you leave, count repeats "(2x)". */
        public boolean bigChat = true, keepChat = true, compact = true;
        public int chatLimit = 16384, compactLookback = 5;
    }

    public static final class MeowReply {
        public String text = "meow";
        public MeowReply() {}
        public MeowReply(String text) { this.text = text; }
    }

    public static final class ChatRule {
        public String name = "New rule";
        public boolean enabled = true;
        public String match = "";
        /** EQUALS, CONTAINS, STARTS_WITH, ENDS_WITH, REGEX */
        public String matchType = "CONTAINS";
        public boolean caseSensitive = false;
        public boolean cancel = false;
        public String island = "";
        public String title = "";
        public int titleStay = 30;
        public String sound = "";
        public float soundVolume = 1f, soundPitch = 1f;
    }

    public static final class CommandBind {
        public String name = "New bind";
        public boolean enabled = true;
        public int key = -1;
        /** ANY, NONE, SHIFT, CTRL, ALT */
        public String modifier = "ANY";
        public String command = "";
        public boolean allowInGui = false;
        public String island = "";
    }

    public static final class WordRule {
        public String phrase = "";
        public String replacement = "";
        public boolean enabled = true;
        public boolean caseSensitive = false;
    }

    public static final class Spotify {
        public boolean enabled = true;
        /** 0 theme panel, 1 none, 2 solid dark */
        public int background = 0;
        /** 0 left, 1 centre, 2 right */
        public int textAlign = 0;
        public int hideWhenPausedSec = 20;
        public String prev = "CTRL+RIGHT_CLICK";
        public String toggle = "CTRL+MOUSE_5";
        public String next = "CTRL+LEFT_CLICK";
    }

    public static final class Craft { public String name = ""; public java.util.List<Mat> mats = new java.util.ArrayList<>(); }
    public static final class Mat { public String name = ""; public int need = 1; }

    public static final class Discord {
        public boolean enabled = true;
        /** NOTHING, CUSTOM, ITEM */
        public String line1 = "CUSTOM";
        public String line1Text = "Meowing :3c";
        public String line2 = "PLACE";
        public String line2Text = "";
        public boolean showTime = true;
        /** Your Discord application's id (its name is what Discord shows), and the picture's key from its Rich Presence art. */
        public String appId = "";
        public String picture = "logo";
        /** Picture by place: crypt / ruins / town (uploaded under those names). */
        public boolean placePictures = false;
    }

    public static final class Visual {
        /** Your own name tag in third person. */
        public boolean ownNameTag2 = true;
        public boolean viewmodel = true;
        public boolean vmNoHaste = true, vmNoEquipAnim = true, vmNoBowSwing = false, vmApplyToHand = false;
        public int vmSwingSpeed = 20;   // 0 = vanilla, otherwise swing length in ticks
        public float vmOffsetX = 0, vmOffsetY = 0, vmOffsetZ = 0;
        public float vmScaleX = 0.5f, vmScaleY = 0.5f, vmScaleZ = 0.5f;
        public float vmRotX = 0, vmRotY = 0, vmRotZ = 0;
        /** How far the swing moves the item (1 = vanilla, 0 = no swing movement). */
        public float vmSwingX = 1, vmSwingY = 1, vmSwingZ = 1;
    }

    public static final class Ravengard {
        /** Your class, read from the class tag on your R/F ability items (ClassCheck). */
        public String myClass = "";
        /** Materials picked in /mg materials: items that salvage into them get outlined. */
        public java.util.Set<String> wantedMats = new java.util.TreeSet<>();
        /** /mg salvagemode: outline items you never salvaged. */
        public boolean salvageMode = false;
        /** Ravengard's health and stamina bars drawn as hearts and a hunger bar; their numbers in small text above. */
        public boolean vanillaBars = false, barNumbers = true;
        /** Run Profit: Crowns brought into a run vs. what you leave with (HUD + a chat line when it ends). */
        public boolean runProfit = true;
        /** Ability HUD: R/F ability icons, blue while active, grey while cooling down. */
        public boolean abilityHud = true;
        /** Loot Highlight: outlines loot and chests you can pick up/open; through walls only if turned on. */
        public boolean lootHighlight = true, lootThroughWalls = false, mobHighlight = false, bossPortal = true;
        public int lootColor = 0xFFD700, mimicColor = 0xFF3030, mobColor = 0x55FFFF;
        /** Highlight look per kind: 0 box outline, 1 box + fill, 2 glow (outline of the model), 3 glow + filled box. */
        public int lootStyle = 0, mobStyle = 0, mimicStyle = 0;
        /** Attack Helper: crosshair grey while the attack bar loads, attackReadyColor when it's full. */
        public boolean attackHelper = false;
        public int attackReadyColor = 0x55FF55, attackLoadingColor = 0x808080;
        /** Dungeon Map: hold Tab in a dungeon, click a spot, get the fastest path (map + small HUD map + world line). */
        public boolean map = true, mapWorldLine = true, miniMap = false;
        public int mapPathColor = 0x00E5FF;
        /** Trail look: 0 dust, 1 fewer dust, 2 line, 3 off (mapWorldLine false). Cursor key: hold or toggle it while
         *  the Tab map is open to move a cursor; without it the camera moves as usual. */
        public boolean teammateGlow = true, stormTimer = true, weaponDps = true, bowCharge = true, upgrades = true, mobBars = true, matchSummary = true;
        public int mapTrail = 0, mapCursorKey = 351;   // middle mouse button (alt + Tab would switch windows)
        public boolean mapCursorToggle = false;
        /** Item value on slots (crown + number at the top), and an outline on items worth valuableMin+ crowns. */
        public boolean itemValue = true, valuable = true;
        public int valuableMin = 20, valuableColor = 0xFFD54A;
        /** Tracked crafts (Crafts): hover a blueprint in the Crafting menu and press craftKey (default C). */
        public java.util.List<Craft> crafts = new java.util.ArrayList<>();
        /** Ravengard's Materials bag: item name -> count (from the Materials menu / blueprint tooltips). */
        public java.util.Map<String, Integer> matBag = new java.util.HashMap<>();
        /** Hide Hypixel's own R/F ability icons while Ability Timers is on. */
        public boolean hideHypixelAbilities = true;
        public int craftKey = 67, craftColor = 0x5EE85E;
        /** Parry Helper: learns each mob's attack sounds and timing, shows PARRY / HEAVY with a countdown. */
        public boolean parryHelper = true;
        public int parryEarlyMs = 100;
    }

    public static final class Misc {
        /** The mod's keybinds (key codes; mouse buttons are GLFW_KEY_LAST + 1 + button; -1 = none). */
        public int keySettings = -1;
        /** Item protection: on, the star, the key, and the uuids of protected items. */
        public boolean protection = true, protectStar = true;
        public int keyProtect = -1;
        public java.util.Set<String> protectedItems = new java.util.LinkedHashSet<>();
        public java.util.Set<String> craftUnprotected = new java.util.LinkedHashSet<>();
        public boolean modMessages = true;
        /** Menu theme: 0 Galaxy, 1 Gray, 3 Cat, 4 Custom. */
        public int theme = 1;
        public boolean grayDefault = false;   // set once the Galaxy -> Gray switch ran
        public int brightness = 100;
        public int hudOpacity = 100;
        public boolean textShadow = true;
        /** What sits at the left of every HUD panel: 0 a line, 1 a ✦, 2 nothing. */
        public int hudMarker = 0;
        public int opacity = 100, customBg = 0x1E1B2E, customAccent = 0xE58CFF;
        /** Menu font: 0 rounded (Fredoka), 1 smooth (Inter), 2 Minecraft's. */
        public int menuFont = 0;
        /** Download new versions from the updates repository and install them when the game closes. */
        public boolean autoUpdate = true;
        public java.util.Set<String> openSections = new java.util.LinkedHashSet<>();
    }
}
