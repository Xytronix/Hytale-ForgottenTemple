---
title: "Settings"
order: 3
published: true
---

Change settings on the in-game settings page that `/ft` opens, or with the [commands](/mod/forgotten-temple/commands#options). Both save to `mods/xytronix_Forgotten Temple/config.json`. To edit that file by hand, save it and run `/ft reload`.

## Options

The spawn area is the land around the temple entrance where players arrive.

| Option | What it does when on | Default | Config key |
|---|---|---|---|
| `protect stations` | The Runebinder's Lattice, the Goblin Lab benches and generator, the lab teleporters, the fragment portal and the memory statue cannot be broken, damaged or blown up | on | `ProtectStations: true` |
| `protect portals` | Entry and exit portals and Electrum teleporters in the temple cannot be broken, damaged or blown up | on | `ProtectPortals: true` |
| `protect templenpcs` | Merchants and temple residents cannot be hurt | on | `ProtectTempleNPCs: true` |
| `protect wildlife` | Passive animals, fish and birds cannot be hurt | on | `ProtectWildlife: true` |
| `protect hostiles` | Hostile mobs and predators cannot be killed | off | `ProtectHostiles: false` |
| `protect build` | Players may break and place blocks in the temple | off | `ProtectWorld: true` |
| `protect breakportals` | Players may break entry and exit portals in all worlds, even with `protect portals` on | off | `AllowBreakPortals: false` |
| `spawn blocks` | Spawn area blocks cannot be broken or placed, even with `protect build` on | on | `ProtectSpawn: true` |
| `spawn safe` | Players in the spawn area take no damage and cannot hurt other players | on | `GodModeAtSpawn: true` |
| `spawn npcs` | Players cannot damage NPCs in the spawn area | on | `ProtectNPCsAtSpawn: true` |
| `world pvp` | PvP in the temple | off | `DisablePvP: true` |
| `world falldamage` | Fall damage in the temple | off | `DisableFallDamage: true` |
| `world itemloss` | Players drop their items when they die | off | `ItemLoss: false` |
| `world godmode` | Players in the temple cannot be damaged | off | `GodMode: false` |
| `world closed` | Nobody can enter the temple without `forgottentemple.bypass` | off | `WorldClosed: false` |
| `npcs damage` | NPCs can be hurt, except the groups the protect options guard and NPCs in the spawn area while `spawn npcs` is on | off | `NPCDamageable: false` |
| `npcs mobs` | Mobs spawn in the temple | off | `DisableMobs: true` |
| `npcs freeze` | All NPC movement stops | off | `FreezeNPCs: false` |
| `phasing lab` | Each player has their own [Goblin Lab](/mod/forgotten-temple/phasing#goblin-lab) | off | `Phasing: false` |
| `phasing merchant` | Each player has their own [merchant stock](/mod/forgotten-temple/phasing#merchant-stock) | off | `PerPlayerMerchantStock: false` |

Lore notes in the temple can always be broken. Killed temple NPCs do not come back while `npcs mobs` is off or time is frozen.

## Time and weather

`/ft time` sets `FreezeTime`. The default is `instance`.

| Preset | Clock |
|---|---|
| `instance` | 08:00, as in the vanilla temple |
| `morning` | 06:00 |
| `day` | 12:00 |
| `evening` | 18:00 |
| `night` | 03:00 |
| `HH:MM` | Any time, such as `14:30` |
| `none` | Time runs |

`config.json` saves `morning` as `6:00`, `evening` as `18:00` and `none` as `null`.

`/ft weather` sets `ForcedWeather`. The default is `temple`, the vanilla temple weather `Forgotten_Temple`. The settings page offers `temple`, `sunny`, `rain`, `storm`, `fog`, `snow`, `void`, `bloodmoon` and `none`. The command also takes presets such as `cloudy`, `blizzard` and `sandstorm`, or any weather asset name such as `Zone3_Snow_Heavy`. `none` lets the weather change on its own. `config.json` saves the asset name, or `null` for `none`.

## Other keys

| Config key | Default | What it does |
|---|---|---|
| `TempleLayout` | `Chapter1` | The [temple](/mod/forgotten-temple/temple-layout) a new world is built from |
| `Debug` | `false` | Verbose logging, also set with `/ft debug` |
