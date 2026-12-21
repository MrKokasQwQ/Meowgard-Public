package dev.meowgard.test;

import dev.meowgard.core.Config;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** Loads a world with the cosmetics and viewmodel on, opens a few menu pages, takes screenshots. */
public class MeowgardGameTest implements FabricClientGameTest {
    private static void page(ClientGameTestContext ctx, String name) {
        ctx.setScreen(() -> { var sc = (dev.meowgard.gui.MenuScreen) dev.meowgard.gui.ConfigScreen.create(null); sc.showPage(name); return sc; });
        ctx.waitTicks(3);
        ctx.takeScreenshot("page_" + name.replace(' ', '_').toLowerCase());
    }

    /** First launch with Meowtils' settings there: the shared ones are copied, the rest isn't. */
    private static void importCheck() throws Exception {
        var cfg = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir();
        var mt = cfg.resolve("meowtils");
        java.nio.file.Files.createDirectories(mt.resolve("capes"));
        java.nio.file.Files.writeString(mt.resolve("capes/mine.png"), "png");
        java.nio.file.Files.writeString(mt.resolve("config.json"), """
            {"cosmetics":{"ears":true,"earColor":3,"petStyle":8},"chat":{"words":[{"phrase":"hi","replacement":"&dhello"}],"binds":[{"command":"/pc meow"}]},
             "visual":{"vmOffsetX":0.5},"spotify":{"next":"CTRL+MOUSE_4"},"hud":{"spotify":{"x":7,"y":9,"scale":1.5}},
             "discord":{"line1":"ISLAND","line2":"CUSTOM","line2Text":"meow","appId":"123"},"misc":{"theme":3,"keySettings":344}}""");
        java.nio.file.Files.deleteIfExists(Config.DIR.resolve("config.json"));
        Config.load();
        var r = Config.get();
        boolean ok = r.cosmetics.ears && r.cosmetics.earColor == 3 && r.cosmetics.petStyle == 8 && r.chat.words.isEmpty() && r.chat.binds.size() == 1
            && r.visual.vmOffsetX == 0.5f && "CTRL+MOUSE_4".equals(r.spotify.next) && r.hud.get("spotify").x == 7
            && "NOTHING".equals(r.discord.line2) && r.misc.theme == 0 && r.misc.keySettings == -1
            && java.nio.file.Files.exists(Config.DIR.resolve("capes/mine.png"));
        if (!ok) throw new AssertionError("Meowtils import wrong: " + java.nio.file.Files.readString(Config.DIR.resolve("config.json")));
        System.out.println("MEOWGARD IMPORT OK");
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> { try { importCheck(); } catch (Exception e) { throw new RuntimeException(e); } });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.runOnClient(mc -> {
                var c = Config.get().cosmetics;
                c.ears = c.tail = c.capeOn = c.auraOn = c.petOn = true;
            });
            ctx.waitTicks(20);
            ctx.waitTicks(15);
            ctx.takeScreenshot("01_world");
            ctx.runOnClient(mc -> dev.meowgard.debug.SoundLog.toggle());
            ctx.runOnClient(mc -> dev.meowgard.debug.TabDump.run());
            sp.getServer().runCommand("execute at @p run playsound minecraft:block.chest.open block @a ~2 ~ ~2");
            sp.getServer().runCommand("tellraw @a \"The game starts in 20 seconds!\"");  // loot outlines only in a run
            // loot: an item display + clickable box on one block (outlined), a lone display (decoration, not outlined)
            sp.getServer().runCommand("execute at @p run summon item_display ~2 ~1 ~3 {item:{id:\"gold_ingot\"}}");
            sp.getServer().runCommand("execute at @p run summon interaction ~2 ~1 ~3 {width:1f,height:1f}");
            sp.getServer().runCommand("execute at @p run summon item_display ~-2 ~1 ~3 {item:{id:\"shield\"}}");
            // a mob (entity model, no outline) and a sleeping mimic (red outline)
            sp.getServer().runCommand("execute at @p run summon item_display ~3 ~1 ~6 {item:{id:\"leather_boots\",components:{\"minecraft:item_model\":\"hypixel_ravengard:entity/goblin/body\"}}}");
            sp.getServer().runCommand("execute at @p run summon interaction ~3 ~1 ~6 {width:1f,height:1f}");
            sp.getServer().runCommand("execute at @p run summon item_display ~-1 ~1 ~4 {item:{id:\"leather_boots\",components:{\"minecraft:item_model\":\"hypixel_ravengard:entity/bottle_mimic_tall_pink/bottom\"}}}");
            sp.getServer().runCommand("execute at @p run summon interaction ~-1 ~1 ~4 {width:0.5f,height:0.875f}");
            ctx.waitTicks(15);
            ctx.runOnClient(mc -> dev.meowgard.core.Config.get().ravengard.attackHelper = true);
            ctx.waitTicks(30);
            sp.getServer().runCommand("execute at @p run data merge entity @e[type=item_display,limit=1,sort=nearest,nbt={item:{id:\"minecraft:leather_boots\"}}] {item:{id:\"leather_boots\",components:{\"minecraft:item_model\":\"hypixel_ravengard:entity/goblin/body\",\"minecraft:dyed_color\":11141290}}}");
            sp.getServer().runCommand("execute as @e[type=item_display,nbt={item:{components:{\"minecraft:item_model\":\"hypixel_ravengard:entity/goblin/body\"}}}] run data merge entity @s {transformation:{scale:[0.002f,0.002f,0.002f],translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}");
            sp.getServer().runCommand("execute as @e[type=item_display,nbt={item:{components:{\"minecraft:item_model\":\"hypixel_ravengard:entity/goblin/body\"}}}] run data merge entity @s {brightness:{sky:15,block:15}}");
            sp.getServer().runCommand("execute at @p run particle minecraft:dust{color:[0.6,0.2,1.0],scale:1} ~2 ~1 ~2 0 0 0 0 3 force");
            ctx.waitTicks(5);
            ctx.takeScreenshot("01b_loot");
            ctx.runOnClient(mc -> dev.meowgard.ravengard.DungeonMap.testForce = "crypt");
            ctx.waitTicks(45);
            ctx.getInput().holdKey(com.mojang.blaze3d.platform.InputConstants.KEY_TAB);
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> { dev.meowgard.ravengard.DungeonMap.mouseMove(-200, -160); dev.meowgard.ravengard.DungeonMap.click(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT); });
            ctx.waitTicks(15);
            ctx.takeScreenshot("01c_map");
            ctx.runOnClient(mc -> dev.meowgard.ravengard.DungeonMap.scroll(1));
            ctx.runOnClient(mc -> dev.meowgard.ravengard.DungeonMap.scroll(1));
            ctx.waitTicks(3);
            ctx.takeScreenshot("01d_map_zoom");
            ctx.getInput().releaseKey(com.mojang.blaze3d.platform.InputConstants.KEY_TAB);
            ctx.runOnClient(mc -> dev.meowgard.core.Config.get().ravengard.miniMap = true);
            ctx.waitTicks(5);
            ctx.takeScreenshot("01e_path_world");
            // parry helper: a goblin sound followed by a hit on you, 3 times -> learned; 4th time shows PARRY
            for (int i = 0; i < 4; i++) {
                sp.getServer().runCommand("execute at @p run playsound minecraft:entity.zombie.attack_wooden_door hostile @a ~3 ~1 ~6");
                if (i == 3) { ctx.waitTicks(6); ctx.takeScreenshot("01f_parry"); break; }
                ctx.waitTicks(16);
                sp.getServer().runCommand("execute at @p run playsound minecraft:entity.player.hurt player @a ~ ~ ~");
                ctx.waitTicks(20);
            }
            ctx.waitTicks(30);
            ctx.waitTicks(30);
            sp.getServer().runCommand("execute at @p run summon text_display ~3 ~2 ~6 {text:{text:\"++\",color:\"light_purple\"}}");
            ctx.waitTicks(5);
            ctx.setScreen(() -> new InventoryScreen(ctx.computeOnClient(mc -> mc.player)));
            ctx.waitTicks(5);
            ctx.takeScreenshot("02_inventory_cosmetics");
            ctx.setScreen(() -> dev.meowgard.gui.ConfigScreen.create(null));
            ctx.waitTicks(3);
            ctx.takeScreenshot("03_menu");
            page(ctx, "Pets");
            page(ctx, "Discord Status");
            page(ctx, "Visual Words");
            ctx.setScreen(() -> null);
            // a fake Ravengard HUD line: health 130/312, stamina 55/100, then the clock (must stay)
            for (String cmd : new String[]{"scoreboard objectives add hud dummy {text:\"PROTOTYPE\"}", "scoreboard objectives setdisplay sidebar hud",
                    "team add rg", "team modify rg prefix {text:\"\",extra:[{text:\"130/312\",color:\"#FEFD04\"},{text:\"55/100\",color:\"#FEFD06\"},{text:\" 00:40 Ravenport\",color:\"#FEFD08\"}]}",
                    "team join rg fake", "scoreboard players set fake hud 1", "gamemode adventure @a"})
                sp.getServer().runCommand(cmd);
            ctx.waitTicks(10);
            ctx.takeScreenshot("06_ravengard_bars_off");
            ctx.runOnClient(mc -> Config.get().ravengard.vanillaBars = true);
            ctx.waitTicks(15);
            ctx.takeScreenshot("07_ravengard_bars_on");
            // run profit: 3 looted sticks worth 5 Crowns each, then the start message
            sp.getServer().runCommand("give @a stick[lore=[{text:\"5 Crowns\",color:\"gold\"}]] 3");
            ctx.waitTicks(5);
            sp.getServer().runCommand("tellraw @a \"The game starts in 20 seconds!\"");
            ctx.waitTicks(25);
            ctx.takeScreenshot("08_run_profit");
        }
    }
}
