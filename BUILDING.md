# Build it yourself

Don't trust the jar? Good. Build it from this source and check it's the same.

## 1. Get Java 25
Download a **JDK 25** (for example Temurin: https://adoptium.net). Check it in a terminal:
```
java -version
```
It should say 25.

## 2. Get the source
Click **Code → Download ZIP** on this repo and unzip it (or `git clone` it).
To check a release, download the source of that release's tag (Releases → the version → "Source code (zip)").

## 3. Build
- **Windows:** double-click `build.bat`.
- **Mac / Linux:** run `./build.sh` in a terminal.

The first build downloads Minecraft and Gradle files, so it takes a few minutes. When it's done, the jars are in
the `out` folder and the window prints each jar's **SHA-256**.

## 4. Compare
Every GitHub release lists the SHA-256 of its jars. If yours match, the release jar was built from exactly this
source: nothing added, nothing hidden. You can also just use the jar you built.
(Use a Java 25 JDK; a very different Java version can compile slightly different bytes even from the same source.)

Releases are built by GitHub Actions from this repo (`.github/workflows/release.yml`); every build log is public in the
**Actions** tab.

## What the mod sends over the internet
Nothing about your account: it never touches your login/session token, and this public version has no update checker
and no reports. The only download it makes is skin pictures from Minecraft's own skin server (textures.minecraft.net),
to colour armor previews. Discord status talks only to the Discord app on your own PC. The Spotify HUD (Windows) runs a small PowerShell
script, written in the source, that reads the playing song from Windows.
Search the source for `http` yourself to check.
