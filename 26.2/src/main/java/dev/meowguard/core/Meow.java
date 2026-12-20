package dev.meowguard.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.meowguard.chat.ChatRules;
import dev.meowguard.chat.CommandKeybinds;
import dev.meowguard.gui.ConfigScreen;
import dev.meowguard.gui.HudEditor;
import dev.meowguard.spotify.SpotifyHud;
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

/** Meowguard: Kokito's mod for Hypixel's Ravenguard. This class only wires things up: ticks, chat, keys, commands. */
public final class Meow implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("Meowguard");

    @Override
    public void onInitializeClient() {
        Config.load();
        dev.meowguard.gui.Look.palette();
        Hud.register();
        SpotifyHud.init();
        dev.meowguard.ravenguard.VanillaBars.init();
        dev.meowguard.ravenguard.RunTracker.init();
        dev.meowguard.ravenguard.LootHighlight.init();
        dev.meowguard.ravenguard.DungeonMap.init();
        dev.meowguard.ravenguard.ParryHelper.init();
        dev.meowguard.discord.DiscordStatus.init();
        Access.init();
        Updater.init();

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (Access.locked) { Keys.endTick(); return; }   // not on the list: nothing runs
            Config.tick();
            keybinds(mc);
            dev.meowguard.ravenguard.VanillaBars.tick(mc);
            dev.meowguard.ravenguard.RunTracker.tick(mc);
            dev.meowguard.ravenguard.LootHighlight.tick(mc);
            dev.meowguard.ravenguard.DungeonMap.tick(mc);
            dev.meowguard.ravenguard.ParryHelper.tick(mc);
            dev.meowguard.debug.SoundLog.tick(mc);
            dev.meowguard.chat.AutoMeow.tick(mc);
            CommandKeybinds.tick();
            Updater.tick();
            SpotifyHud.tick();
            Keys.endTick();   // last: presses are handed out once
        });

        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) ->
            overlay || (dev.meowguard.chat.ChatFilters.allow(message) && ChatRules.allow(message)));
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message : dev.meowguard.chat.Emoji.apply(message));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String plain = Chat.strip(message.getString());
            dev.meowguard.chat.AutoMeow.onChat(plain);
            dev.meowguard.ravenguard.RunTracker.onChat(plain);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> { dev.meowguard.ravenguard.RunTracker.onLeave(); Config.saveNow(); });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> dev.meowguard.ravenguard.RunTracker.onLeave());

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> commands(dispatcher));
        LOG.info("Meowguard loaded");
    }

    /** The mod's own keybinds. Only while no menu or chat is open. */
    private static void keybinds(Minecraft mc) {
        Config.Misc k = Config.get().misc;
        boolean free = mc.player != null && mc.gui.screen() == null;
        // always polled so a key held while closing a menu doesn't fire on its own
        boolean settings = Keys.edge("settings", k.keySettings), hideArmor = Keys.edge("hideArmor", Config.get().cosmetics.keyHideArmor);
        if (k.keyProtect >= 0 && Keys.pressedMods(k.keyProtect) >= 0 && mc.player != null) {
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> cs) {
                var slot = ((dev.meowguard.mixin.ContainerScreenAccessor) cs).meowguard$hoveredSlot();
                if (slot != null && slot.hasItem()) dev.meowguard.items.ItemProtection.toggle(slot.getItem());
            } else if (mc.gui.screen() == null) dev.meowguard.items.ItemProtection.toggle(mc.player.getMainHandItem());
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
        // /meowguard (/mg for short): not /meow, so it doesn't clash with Meowtils
        for (String name : new String[]{"meowguard", "mg"}) {
            LiteralArgumentBuilder<FabricClientCommandSource> root = literal(name).executes(c -> { ConfigScreen.open(); return 1; });
            root.then(literal("gui").executes(c -> {
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> mc.gui.setScreen(new HudEditor(null)));
                return 1;
            }));
            root.then(literal("words").executes(c -> { ConfigScreen.openPage("Visual Words"); return 1; }));
            root.then(literal("parry").executes(c -> { Minecraft.getInstance().execute(dev.meowguard.ravenguard.ParryHelper::list); return 1; })
                .then(literal("reset").executes(c -> { Minecraft.getInstance().execute(dev.meowguard.ravenguard.ParryHelper::reset); return 1; })));
            root.then(literal("look").executes(c -> { Minecraft.getInstance().execute(dev.meowguard.debug.LookDump::run); return 1; }));
            root.then(literal("profit").then(literal("reset").executes(c -> { Minecraft.getInstance().execute(dev.meowguard.ravenguard.RunTracker::reset); return 1; })));
            root.then(literal("pos").executes(c -> { Minecraft.getInstance().execute(() -> {
                var pl = Minecraft.getInstance().player;   // Hypixel hides F3 coords; your game still knows them (nothing is sent)
                if (pl != null) dev.meowguard.core.Chat.info(String.format(java.util.Locale.ROOT, "You're at X %.1f  Y %.1f  Z %.1f", pl.getX(), pl.getY(), pl.getZ()));
            }); return 1; }));
            root.then(literal("mapexport").executes(c -> { Minecraft.getInstance().execute(dev.meowguard.debug.MapExport::run); return 1; }));
            root.then(literal("tab").executes(c -> { Minecraft.getInstance().execute(dev.meowguard.debug.TabDump::run); return 1; }));
            root.then(literal("sounds").executes(c -> { Minecraft.getInstance().execute(dev.meowguard.debug.SoundLog::toggle); return 1; }));
            d.register(root);
        }
    }
}
