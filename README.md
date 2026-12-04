# Forgotten Temple

Turn the Forgotten Temple into a permanent, shared world for your Hytale server.

Instead of sending players into throwaway instances, Forgotten Temple gives the whole server one permanent temple and gives admins full control over protection, NPCs, time and weather. With the optional per-player Goblin Lab, everyone still progresses through the lab on their own inside that same temple, so nobody misses out because another player got there first.

## Features

- Persistent, shared Forgotten Temple world
- Optional per-player Goblin Lab progression
- Optional per-player Kweebec merchant stock
- Choice of Chapter I or pre-Chapter I temple layout
- Protection for spawn, stations, portals and temple NPCs
- Configurable PvP, damage, mob spawning, time and weather
- In-game settings page for admins

## Install

Requires Hytale Server 0.7.7 or a later 0.7 release, or 0.8.0-pre.7 or a later 0.8 pre-release. One jar runs on both.

Put `Hytale-ForgottenTemple-1.2.0.jar` in your server's `mods` folder and open the settings with `/ft`.

## Per-player Goblin Lab (phasing)

Turn it on with `/ft phasing lab on`. The temple stays one shared world, but each player has their own Goblin Lab.

- Each player powers and upgrades their own generator, electric fence, teleporter pads, recipe benches and console. Use a station once to see the cost, and again to pay.
- Each player repairs the Ancient Gateway once for themselves. Open breaches stay shared, so anyone can join a breach another player opened.
- Memories work as in vanilla, with one shared pool for the whole server.
- Turning phasing off brings back the shared lab and keeps everyone's progress for later.

## Merchant stock

With `/ft phasing merchant on`, each player gets their own stock at the temple's Kweebec merchant, so one player cannot buy out everyone else.

## Temple layout

`TempleLayout` in `mods/xytronix_Forgotten Temple/config.json` picks the temple a new world is built from.

| `TempleLayout` | Temple |
|---|---|
| `Chapter1` | Default. The Chapter I temple the vanilla portal opens. |
| `Chapter0` | The temple from before Chapter I. |

An existing temple world is never rebuilt. To switch, move `universe/worlds/ForgottenTemple` out of `worlds` while the server is stopped.

## Commands

All commands need `forgottentemple.admin`. `/ft <group>` lists a group's options, and `/ft <group> <option> on|off` changes one.

| Command | What it does | Default |
|---|---|---|
| `/ft protect stations` | Lab stations, teleporters, fragment portal, memory statue and Runebinder's Lattice cannot be broken | on |
| `/ft protect portals` | Entry and exit portals and Electrum teleporters cannot be broken | on |
| `/ft protect templenpcs` | Merchants and temple residents cannot be hurt | on |
| `/ft protect wildlife` | Passive animals cannot be hurt | on |
| `/ft protect hostiles` | Hostile mobs and predators cannot be killed | off |
| `/ft protect build` | Players may break and place blocks | off |
| `/ft protect breakportals` | Players may break temple portals in all worlds | off |
| `/ft spawn blocks` | Blocks in the spawn area cannot be broken or placed | on |
| `/ft spawn safe` | Players in the spawn area take no damage | on |
| `/ft spawn npcs` | NPCs in the spawn area cannot be hurt | on |
| `/ft world pvp` | PvP in the temple | off |
| `/ft world falldamage` | Fall damage in the temple | off |
| `/ft world itemloss` | Players drop their items on death | off |
| `/ft world godmode` | Players cannot be damaged | off |
| `/ft world closed` | Nobody can enter the temple | off |
| `/ft npcs damage` | NPCs outside the protected groups can be hurt | off |
| `/ft npcs mobs` | Mob spawning | off |
| `/ft npcs freeze` | Freeze all NPC movement | off |
| `/ft phasing lab` | Per-player Goblin Lab | off |
| `/ft phasing merchant` | Per-player merchant stock | off |

| Command | What it does |
|---|---|
| `/ft`, `/ft settings` | Open the settings page |
| `/ft weather [preset/asset/none]` | Forced weather |
| `/ft time [instance/day/night/morning/evening/HH:MM/none]` | Frozen time |
| `/ft phasing reset <player>` | Clear one player's Goblin Lab progress |
| `/ft phasing status [player]` | Show Goblin Lab progress |
| `/ft reload`, `/ft status` | Reload `config.json`, show every setting |

| Permission | Grants |
|---|---|
| `forgottentemple.admin` | The `/ft` commands and the settings page |
| `forgottentemple.bypass` | Ignore block protection and enter a closed temple |

### Upgrading from 1.1.1

`config.json` is converted on the first start and each change is logged. If old settings that are now merged into one disagree, the new setting gets its default and the log names the old values.

### Commands from 1.1.1

| 1.1.1 | 1.2.0 |
|---|---|
| `/ft protectmemory`, `/ft protectteleporter`, `/ft protectfragment` | `/ft protect stations` |
| `/ft protectentry`, `/ft protectexit`, `/ft protectelectrum` | `/ft protect portals` |
| `/ft breakentry`, `/ft breakexit` | `/ft protect breakportals` |
| `/ft merchant`, `/ft protectklop`, `/ft residents` | `/ft protect templenpcs` |
| `/ft wildlife`, `/ft hostiles`, `/ft build` | `/ft protect wildlife`, `/ft protect hostiles`, `/ft protect build` |
| `/ft protectspawn` | `/ft spawn blocks` |
| `/ft pvpspawn` | `/ft spawn safe` |
| `/ft spawnnpcprotect` | `/ft spawn npcs` |
| `/ft pvp`, `/ft falldamage`, `/ft itemloss`, `/ft godmode`, `/ft closed` | `/ft world pvp`, `falldamage`, `itemloss`, `godmode`, `closed` |
| `/ft npcdamage`, `/ft mobs`, `/ft freezenpcs` | `/ft npcs damage`, `mobs`, `freeze` |
| `/ft protect on/off` | Removed, set each option on its own |

## License

MIT, see [LICENSE](LICENSE). The files under `src/main/resources/Server` that replace vanilla Hytale assets are changed copies of Hypixel's originals and stay Hypixel's.
