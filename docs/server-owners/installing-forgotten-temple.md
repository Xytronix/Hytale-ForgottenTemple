---
title: "Installing Forgotten Temple"
order: 1
published: true
---

## Requirements

Forgotten Temple 1.2.2 runs on Hytale 0.8.3 and 0.9.0-pre.2. One JAR runs on both. If Hytale warns that the server version is outside the mod's declared range, check for an update. The mod needs no other mods.

## Install

1. Stop the server.
2. Put `Hytale-ForgottenTemple-1.2.2.jar` in the server's `mods` folder.
3. Start the server.

On the first start the log shows `Creating new temple world: ForgottenTemple` and then `Temple layout in use: Chapter1 (new world from Forgotten_Temple_Goblins)`. The world is saved in `universe/worlds/ForgottenTemple`. To start with the other layout, create `mods/xytronix_Forgotten Temple/config.json` with the content `{ "TempleLayout": "Chapter0" }` before this first start. The mod adds the other settings itself. [Temple layout](/mod/forgotten-temple/temple-layout) describes both layouts. Players enter the world by walking into a Forgotten Temple Gateway.

Players need `forgottentemple.admin` to use `/ft` and its settings page. Operators added with `/op add` have it already. Give it to someone else with `/perm user add <uuid> forgottentemple.admin`. Every setting also has a [command](/mod/forgotten-temple/commands).

## Files

The mod keeps its files in `mods/xytronix_Forgotten Temple`.

| File | Holds |
|---|---|
| `config.json` | Every [setting](/mod/forgotten-temple/settings) |
| `phasing.json` | Each player's [Goblin Lab](/mod/forgotten-temple/phasing#goblin-lab) progress |
| `merchant_stock.json` | Each player's [merchant stock](/mod/forgotten-temple/phasing#merchant-stock) |
