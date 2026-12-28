package dev.meowgard.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.meowgard.chat.ChatRules;
import dev.meowgard.chat.CommandKeybinds;
import dev.meowgard.gui.ConfigScreen;
import dev.meowgard.gui.HudEditor;
import dev.meowgard.spotify.SpotifyHud;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** Meowgard: Kokito's mod for Hypixel's Ravengard. This class only wires things up: ticks, chat, keys, commands. */
public final class Meow implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("Meowgard");

    @Override
    public void onInitializeClient() {
        Config.load();
        dev.meowgard.gui.Look.palette();
        Hud.register();
        SpotifyHud.init();
        dev.meowgard.ravengard.VanillaBars.init();
        dev.meowgard.ravengard.RunTracker.init();
        dev.meowgard.ravengard.AbilityHud.init();
        dev.meowgard.ravengard.StormTimer.register();
        dev.meowgard.ravengard.ChargeBar.register();
        dev.meowgard.ravengard.Crafts.init();
        dev.meowgard.ravengard.LootHighlight.init();
        dev.meowgard.ravengard.DungeonMap.init();
        dev.meowgard.ravengard.ParryHelper.init();
        dev.meowgard.discord.DiscordStatus.init();
        Access.init();
        Updater.init();

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (Access.locked) { Keys.endTick(); return; }   // not on the list: nothing runs
            Config.tick();
            keybinds(mc);
            dev.meowgard.ravengard.VanillaBars.tick(mc);
            dev.meowgard.ravengard.RunTracker.tick(mc);
            dev.meowgard.ravengard.AbilityHud.tick(mc);
            dev.meowgard.ravengard.Crafts.tick(mc);
            dev.meowgard.ravengard.Salvage.tick(mc);
            dev.meowgard.ravengard.LootHighlight.tick(mc);
            dev.meowgard.ravengard.DungeonMap.tick(mc);
            dev.meowgard.ravengard.ParryHelper.tick(mc);
            dev.meowgard.debug.SoundLog.tick(mc);
            dev.meowgard.chat.AutoMeow.tick(mc);
            dev.meowgard.ravengard.TeammateGlow.tick(mc);
            dev.meowgard.ravengard.StormTimer.tick(mc);
            CommandKeybinds.tick();
            Updater.tick();
            SpotifyHud.tick();
            Keys.endTick();   // last: presses are handed out once
        });

        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) ->
            overlay || (dev.meowgard.chat.ChatFilters.allow(message) && ChatRules.allow(message)));
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message : dev.meowgard.chat.Emoji.apply(message));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String plain = Chat.strip(message.getString());
            dev.meowgard.chat.AutoMeow.onChat(plain);
            dev.meowgard.ravengard.RunTracker.onChat(plain);
            dev.meowgard.ravengard.StormTimer.onChat(plain);
            dev.meowgard.ravengard.AbilityHud.onChat(plain);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> { dev.meowgard.ravengard.RunTracker.onLeave(); Config.saveNow(); });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> dev.meowgard.ravengard.RunTracker.onLeave());

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> commands(dispatcher));
        LOG.info("Meowgard loaded");
    }

    /** The mod's own keybinds. Only while no menu or chat is open. */
    private static void keybinds(Minecraft mc) {
        Config.Misc k = Config.get().misc;
        boolean free = mc.player != null && mc.gui.screen() == null;
        // always polled so a key held while closing a menu doesn't fire on its own
        boolean settings = Keys.edge("settings", k.keySettings), hideArmor = Keys.edge("hideArmor", Config.get().cosmetics.keyHideArmor);
        if (k.keyProtect >= 0 && Keys.pressedMods(k.keyProtect) >= 0 && mc.player != null) {
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> cs) {
                var slot = ((dev.meowgard.mixin.ContainerScreenAccessor) cs).meowgard$hoveredSlot();
                if (slot != null && slot.hasItem()) dev.meowgard.items.ItemProtection.toggle(slot.getItem());
            } else if (mc.gui.screen() == null) dev.meowgard.items.ItemProtection.toggle(mc.player.getMainHandItem());
        }
        if (!free) return;
        if (settings) ConfigScreen.open();
        if (hideArmor) {
            var c = Config.get().cosmetics;
            c.hideArmor = !c.hideArmor;
            Config.save();
            Chat.info("Armor " + (c.hideArmor ? "§chidden" : "§ashown") + " §7(only on your screen)");
        }
    }

    private static void commands(CommandDispatcher<FabricClientCommandSource> d) {
        // /meowgard (/mg for short): not /meow, so it doesn't clash with Meowtils
        for (String name : new String[]{"meowgard", "mg"}) {
            LiteralArgumentBuilder<FabricClientCommandSource> root = literal(name).executes(c -> { ConfigScreen.open(); return 1; });
            root.then(literal("gui").executes(c -> {
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> mc.gui.setScreen(new HudEditor(null)));
                return 1;
            }));
            root.then(literal("words").executes(c -> { ConfigScreen.openPage("Visual Words"); return 1; }));
            root.then(literal("parry").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.ravengard.ParryHelper::list); return 1; })
                .then(literal("reset").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.ravengard.ParryHelper::reset); return 1; })));
            root.then(literal("look").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.debug.LookDump::run); return 1; }));
            root.then(literal("profit").then(literal("reset").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.ravengard.RunTracker::reset); return 1; })));
            root.then(literal("pos").executes(c -> { Minecraft.getInstance().execute(() -> {
                var pl = Minecraft.getInstance().player;   // Hypixel hides F3 coords; your game still knows them (nothing is sent)
                if (pl != null) dev.meowgard.core.Chat.info(String.format(java.util.Locale.ROOT, "You're at X %.1f  Y %.1f  Z %.1f  (map: %s)", pl.getX(), pl.getY(), pl.getZ(),
                    dev.meowgard.ravengard.DungeonMap.loaded() == null ? "none" : dev.meowgard.ravengard.DungeonMap.loaded()));
            }); return 1; }));
            root.then(literal("salvagemode").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.ravengard.Salvage::toggleMode); return 1; }));
            root.then(literal("materials").executes(c -> { dev.meowgard.gui.MaterialsScreen.open(); return 1; }));
            root.then(literal("abilities").executes(c -> { Minecraft.getInstance().execute(() -> {
                for (String l : dev.meowgard.ravengard.AbilityHud.report().split("\n")) dev.meowgard.core.Chat.info(l);
            }); return 1; }));
            root.then(literal("menuexport").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.debug.MapExport::menus); return 1; }));
            root.then(literal("mapexport").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.debug.MapExport::run); return 1; }));
            root.then(literal("tab").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.debug.TabDump::run); return 1; }));
            root.then(literal("sounds").executes(c -> { Minecraft.getInstance().execute(dev.meowgard.debug.SoundLog::toggle); return 1; }));
            d.register(root);
        }
    }
}
