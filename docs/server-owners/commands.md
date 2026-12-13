---
title: "Commands"
order: 2
published: true
---

## Permissions

| Permission | Grants |
|---|---|
| `forgottentemple.admin` | Every `/ft` command and the settings page |
| `forgottentemple.bypass` | Break and place blocks that protection guards, and enter a closed temple |

## Settings page

`/ft` or `/ft settings` opens the settings page in game. Every change there applies at once, is saved to `config.json` and runs the matching `/ft` command. The page also has a button that reloads `config.json`.

## Options

Each on or off setting belongs to one group. `/ft <group>` lists the group's options with their current values. `/ft <group> <option> on` or `off` changes one. Leaving out `on` or `off` flips the option.

| Group | Options |
|---|---|
| `/ft protect` | `stations`, `portals`, `templenpcs`, `wildlife`, `hostiles`, `build`, `breakportals` |
| `/ft spawn` | `blocks`, `safe`, `npcs` |
| `/ft world` | `pvp`, `falldamage`, `itemloss`, `godmode`, `closed` |
| `/ft npcs` | `damage`, `mobs`, `freeze` |
| `/ft phasing` | `lab`, `merchant` |

What each option does and its default are in [Settings](/mod/forgotten-temple/settings#options).

## Other commands

| Command | What it does |
|---|---|
| `/ft weather <preset or asset>` | Force the temple weather. `none` lets the weather change on its own. Without an argument it shows the current weather. |
| `/ft time <preset or HH:MM>` | Freeze the temple clock. `none` lets time run. Without an argument it shows the current time setting. |
| `/ft phasing reset <player>` | Clear one player's Goblin Lab progress. Takes a name or UUID. Merchant stock and memories stay as they are. |
| `/ft phasing status [player]` | Show Goblin Lab progress for one player, or for everyone with progress. |
| `/ft status` | Show every setting. |
| `/ft reload` | Load `config.json` again after editing it by hand. |
| `/ft debug [on or off]` | Turn verbose logging on or off. |

The presets for weather and time are in [Settings](/mod/forgotten-temple/settings#time-and-weather). `/ft phasing reset` and `/ft phasing status` also work from the server console.
