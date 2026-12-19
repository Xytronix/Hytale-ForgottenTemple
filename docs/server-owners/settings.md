---
title: "Settings"
order: 3
published: true
---

Change settings on the in-game settings page that `/ft` opens, or with the [commands](/mod/forgotten-temple/commands#options). Both save to `mods/xytronix_Forgotten Temple/config.json`. To edit that file by hand, save it and run `/ft reload`.

If the file is empty or damaged, check the log for a `config.json.unreadable-` copy in the same folder. A value of the wrong type uses its default without resetting valid settings. A file that cannot be parsed uses defaults for all settings. If the mod cannot safely read or back up the file, or detects an edit during startup, saving is disabled. Fix the file and run `/ft reload` before reapplying any changes made in game. The reload reply alone does not confirm that the file was saved.

## Options

The spawn area is the land around the temple entrance where players arrive. It covers every block from x 4881 to 5113 and z 4902 to 5086 at any height. Players arrive at 5095, 169, 4983.5.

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
| `world closed` | Walking into a Forgotten Temple Gateway does nothing for players without `forgottentemple.bypass`. Players already in the temple stay. | off | `WorldClosed: false` |
| `npcs damage` | NPCs can be hurt, except the groups the protect options guard and NPCs in the spawn area while `spawn npcs` is on | off | `NPCDamageable: false` |
| `npcs mobs` | Mobs spawn in the temple | off | `DisableMobs: true` |
| `npcs freeze` | All NPC movement stops | off | `FreezeNPCs: false` |
| `phasing lab` | Each player has their own [Goblin Lab](/mod/forgotten-temple/phasing#goblin-lab) | off | `Phasing: false` |
| `phasing merchant` | Each player has their own [merchant stock](/mod/forgotten-temple/phasing#merchant-stock) | off | `PerPlayerMerchantStock: false` |

Players with `forgottentemple.bypass` can break and place blocks whatever the protect and spawn options say. Operators have every permission, so protection and a closed temple do not stop them either. Lore notes in the temple can always be broken.

Killed temple NPCs do not come back while `npcs mobs` is off or time is frozen. Both are the default.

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

`/ft weather` shows the current selection. Changes from a command, the settings page or `/ft reload` apply to the running temple. The default is `temple`, the vanilla temple weather `Forgotten_Temple`. The settings page offers `temple`, `sunny`, `rain`, `storm`, `fog`, `snow`, `void`, `bloodmoon` and `none`. The command takes these presets and `none`:

| Preset | Weather asset |
|---|---|
| `temple` | `Forgotten_Temple` |
| `sunny` | `Zone1_Sunny` |
| `rain` | `Zone1_Rain` |
| `storm` | `Zone1_Storm` |
| `fog` | `Zone1_Foggy_Light` |
| `snow` | `Zone3_Snow` |
| `void` | `Void` |
| `bloodmoon` | `Blood_Moon` |
| `cloudy` | `Zone1_Cloudy_Medium` |
| `blizzard`, `snowstorm` | `Zone3_Snow_Storm` |
| `sandstorm` | `Zone2_Sand_Storm` |
| `desert` | `Zone2_Sunny` |
| `haze` | `Zone2_Desert_Haze` |
| `ash` | `Zone4_AshWastes` |
| `volcanic` | `Zone4_Lava_Fields` |
| `spooky` | `Zone4_Spooky` |
| `creative` | `Creative_Hub` |
| `skylands` | `Skylands_Sunny` |
| `mystic` | `Skylands_Mystic_Forest_Cloudy` |

You can also enter a weather asset name such as `Zone3_Snow_Heavy`. The command rejects an unknown name. When the weather assets load successfully, the mod can repair an invalid `ForcedWeather` in the saved temple before the world opens. Check the log for the replacement and backup. If an asset pack fails to load, the mod can skip the repair and preserve the unavailable selection. Restore the pack and restart the server. If the temple is offline, back up its files before editing them.

`none` hands the weather back to the temple's own forecast. That forecast is `Forgotten_Temple` at every hour, so `none` and `temple` can look the same. `config.json` saves the asset name, or `null` for `none`. If the default weather asset was missing, saving another setting can also save `null`. After restoring the pack, run `/ft weather temple` to select the default explicitly.

## Other keys

| Config key | Default | What it does |
|---|---|---|
| `TempleLayout` | `Chapter1` | The [temple](/mod/forgotten-temple/temple-layout) a new world is built from |
| `Debug` | `false` | Verbose logging, also set with `/ft debug` |
