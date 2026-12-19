# Forgotten Temple

Turn the Forgotten Temple into one saved world that the whole server shares. In vanilla Hytale the Forgotten Temple Gateway opens a temporary copy that is deleted when its last player leaves. With this mod every player walks into the same `ForgottenTemple` world, and its blocks, NPCs and Goblin Lab upgrades stay across visits and restarts.

Download it on [CurseForge](https://www.curseforge.com/hytale/mods/the-forgotten-temple).

## Features

- One saved Forgotten Temple world for the whole server
- Optional per-player Goblin Lab progression
- Optional per-player Kweebec merchant stock
- Choice of the Chapter I or the pre-Chapter I temple layout
- Protection for the spawn area, stations, portals and temple NPCs
- Settings for PvP, fall damage, item loss, mob spawning, time and weather, on an in-game page for admins

## Install

Forgotten Temple 1.2.2 runs on Hytale 0.8.3 and 0.9.0-pre.2. One JAR runs on both.

Put `Hytale-ForgottenTemple-1.2.2.jar` in your server's `mods` folder and restart the server. Players with `forgottentemple.admin` open the settings with `/ft`. The settings are saved in `mods/xytronix_Forgotten Temple/config.json`.

Commands, settings and the temple are explained on the [wiki](https://wiki.hytalemodding.dev/mod/forgotten-temple).

## Building

Run `./hytale-mvn clean verify` with JDK 27, Maven 3.9+ and curl. It builds against the newest Hytale pre-release and tests against both that and the newest release. The JAR records both in `META-INF/MANIFEST.MF` as `Hytale-Pre-Release` and `Hytale-Release`. To reproduce a build, set `HYTALE_RELEASE` and `HYTALE_PRE_RELEASE` to those versions.

## License

[MIT](LICENSE). The files under `src/main/resources/Server` that replace vanilla Hytale assets are changed copies of Hypixel's originals and stay Hypixel's.
