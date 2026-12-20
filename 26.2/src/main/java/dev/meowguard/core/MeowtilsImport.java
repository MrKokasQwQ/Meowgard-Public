package dev.meowguard.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/**
 * First launch only: if Meowtils' settings (config/meowtils/config.json) are there, these are copied over: HUD positions
 * and sizes, command keybinds, viewmodel, Spotify (incl. its keys) and all cosmetics, plus the custom cape pictures.
 * Read-only: Meowtils' files are never changed. After this the two mods' settings are separate.
 */
final class MeowtilsImport {
    private MeowtilsImport() {}

    private static final Path FROM = FabricLoader.getInstance().getConfigDir().resolve("meowtils");

    /** Settings sections copied whole (fields Meowguard doesn't have are skipped on their own). */
    private static final List<String> WHOLE = List.of("cosmetics", "visual", "spotify", "hud");
    /** From chat: only the command keybinds. */
    private static final List<String> CHAT = List.of("commandKeybinds", "binds");

    static Config.Root firstRun() {
        Path file = FROM.resolve("config.json");
        if (!Files.exists(file)) return new Config.Root();
        try {
            JsonObject old = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            JsonObject out = new JsonObject();
            for (String k : WHOLE) if (old.has(k)) out.add(k, old.get(k));
            JsonObject chat = new JsonObject();
            if (old.has("chat") && old.get("chat").isJsonObject()) {
                JsonObject c = old.getAsJsonObject("chat");
                for (String k : CHAT) if (c.has(k)) chat.add(k, c.get(k));
            }
            out.add("chat", chat);

            Config.Root r = Config.GSON.fromJson(out, Config.Root.class);
            copyCapes();
            Meow.LOG.info("Meowguard: first launch, settings copied from Meowtils");
            return r != null ? r : new Config.Root();
        } catch (Exception e) {
            Meow.LOG.info("Meowguard: couldn't copy Meowtils' settings ({})", e.toString());
            return new Config.Root();
        }
    }

    /** Your own cape pictures (config/meowtils/capes). */
    private static void copyCapes() {
        Path from = FROM.resolve("capes"), to = Config.DIR.resolve("capes");
        if (!Files.isDirectory(from)) return;
        try (Stream<Path> files = Files.list(from)) {
            Files.createDirectories(to);
            for (Path p : (Iterable<Path>) files::iterator) {
                if (Files.isRegularFile(p)) Files.copy(p, to.resolve(p.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            Meow.LOG.info("Meowguard: couldn't copy cape pictures ({})", e.toString());
        }
    }
}
