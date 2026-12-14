# Forgotten Temple

Turn the Forgotten Temple into a permanent, shared world for your Hytale server.

Download it on [CurseForge](https://www.curseforge.com/hytale/mods/the-forgotten-temple).

## Features

- Persistent, shared Forgotten Temple world
- Optional per-player Goblin Lab progression
- Optional per-player Kweebec merchant stock
- Choice of Chapter I or pre-Chapter I temple layout
- Protection for spawn, stations, portals and temple NPCs
- Configurable PvP, damage, mob spawning, time and weather
- In-game settings page for admins

## Install

Requires Hytale Server 0.8.0 or a later 0.8 release, or 0.9.0-pre.1 or any later 0.9 version. One jar runs on both.

Put `Hytale-ForgottenTemple-1.2.1.jar` in your server's `mods` folder and open the settings with `/ft`.

Commands, settings and the temple are explained on the [wiki](https://wiki.hytalemodding.dev/mod/forgotten-temple).

## Building

Run `./hytale-mvn clean verify` with JDK 27, Maven 3.9+ and curl. It builds against the newest Hytale pre-release and tests against both that and the newest release. The JAR records both in `META-INF/MANIFEST.MF` as `Hytale-Pre-Release` and `Hytale-Release`. To reproduce a build, set `HYTALE_RELEASE` and `HYTALE_PRE_RELEASE` to those versions.

## License

[MIT](LICENSE). The files under `src/main/resources/Server` that replace vanilla Hytale assets are changed copies of Hypixel's originals and stay Hypixel's.
