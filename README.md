# Meowgard

A Fabric client mod for Hypixel's **Ravengard**, for Minecraft **26.2** and **26.3**.

## Install
1. Install [Fabric Loader](https://fabricmc.net/use/) for your Minecraft version, plus Fabric API.
2. Download the jar for your version from **Releases** (`Meowgard-mc26.2-...jar` or `Meowgard-mc26.3-...jar`).
3. Put it in your `mods` folder. Needs Java 25.

Open the menu with `/meowgard` or `/mg` (you can bind a key in Misc). Move HUD things with `/mg gui`.

## Ravengard features
- **Vanilla Bars**: health as 10 hearts and stamina as the hunger bar (your texture pack's pictures).
- **Run Profit**: Crowns you brought into a run vs. what you leave with. `/mg profit reset`.
- **Highlights**: outlines loot, chests, sleeping mimics and (optional) mobs in dungeons.
- **Ability Timers**: your R and F abilities with how long they're active (blue) and their cooldown (grey).
- **Attack Helper**: your crosshair changes colour when your hit is fully charged.
- **Parry Helper** (testing): learns each mob's attack sounds and timing while you play, then shows PARRY (or HEAVY)
  with a bar that runs out when to press. `/mg parry` lists what it learned, `/mg parry reset` forgets it.
- **Dungeon Map** (testing): hold Tab in a dungeon, the mouse moves a cursor, scroll zooms, click a spot to get the
  fastest path on the map, a small HUD map and a particle trail on the ground. Right click clears it. Optional
  minimap (Hypixel's frame) that replaces Hypixel's own.

Plus: Spotify HUD, Discord status, command keybinds, chat tweaks, chat rules, emojis, viewmodel, visual words,
hide armor, cat ears/tail, capes, auras and pets (cosmetics are only on your own screen).

## Helping test the Parry Helper
Play a few dungeons with it on, then send these three files from your `.minecraft/config/meowgard/` folder:
- `parry.json` (what it learned)
- `parry-log.txt` (every attack sound, hit and warning, with times)
- `parry-rec.txt` (how the mob that hit you moved in the 2.5 seconds before the hit; up to 30 MB)

Also say what felt wrong (too early, too late, wrong HEAVY, etc.).

## Privacy
Meowgard never sends anything anywhere and changes nothing you send to the server. The only internet use is
Spotify (local, on your PC) and Discord status (local Discord app), both only if you turn them on, and Minecraft's own skin server for player-head pictures.
Some features (highlights, parry helper, map) can count as "gray zone": use them at your own risk.

## Building
Each version has its own folder. `cd 26.2` (or `26.3`) and run `./gradlew build` (Java 25). The jar is in `build/libs`.

## License
GPL-3.0-or-later (see `LICENSE`). Credits: see `src/main/resources/CREDITS.txt` in each version folder.

## Is it safe?
The whole source is here. You can build the jar yourself and check it matches the release: see [BUILDING.md](BUILDING.md).
