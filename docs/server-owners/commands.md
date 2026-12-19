---
title: "Commands"
order: 2
published: true
---

## Permissions

| Permission | Grants |
|---|---|
| `forgottentemple.admin` | Every `/ft` command and the settings page. A player without it gets `You do not have permission to use this command.` |
| `forgottentemple.bypass` | Break and place blocks that protection guards, and enter a closed temple |

## Settings page

`/ft` or `/ft settings` opens the settings page in game. Each switch or choice runs the matching `/ft` command. The **Reload config.json** button runs `/ft reload`. If the log says saving is disabled, [check the settings file](/mod/forgotten-temple/settings) before making more changes.

## Options

Each on or off setting belongs to one group.

- `/ft <group>` lists the group's options with their current values.
- `/ft <group> <option> on` or `off` sets one option. `enable`, `true`, `disable` and `false` also work.
- `/ft <group> <option>` without a state flips the option.

| Group | Options |
|---|---|
| `/ft protect` | `stations`, `portals`, `templenpcs`, `wildlife`, `hostiles`, `build`, `breakportals` |
| `/ft spawn` | `blocks`, `safe`, `npcs` |
| `/ft world` | `pvp`, `falldamage`, `itemloss`, `godmode`, `closed` |
| `/ft npcs` | `damage`, `mobs`, `freeze` |
| `/ft phasing` | `lab`, `merchant` |

After a change the reply describes the new state. For example `/ft world pvp on` replies `PvP is on in the temple (in the spawn area only with /ft spawn safe off).` Other replies:

| You see | Meaning |
|---|---|
| `/ft world pvp is already on.` | Nothing changed. |
| `Usage: /ft world pvp [on\|off]` | The word after the option is not a state. |
| `Unknown option: <word>` and then the group's list | The option name is wrong. |

What each option does and its default are in [Settings](/mod/forgotten-temple/settings#options).

## Other commands

| Command | What it does | Reply |
|---|---|---|
| `/ft weather [preset or asset]` | Change the running temple's weather. Without an argument it shows the current selection or an unavailable weather notice. | `Forced weather set to: <asset>`, or `Forced weather disabled - weather is now dynamic.` for `none`. A valid custom name first gets `Using weather asset: <word>`. Unknown names are rejected. |
| `/ft time [preset or HH:MM]` | Freeze the temple clock. Without an argument it shows the current setting. | `Time frozen to: <time>`, or `Time unfrozen - time is now dynamic.` for `none`. Anything else gets `Invalid time format: <word>`. |
| `/ft phasing reset <player>` | Clear one player's Goblin Lab progress. Takes a name or UUID. Merchant stock and memories stay as they are. | `Reset the Goblin Lab progress of <name> (<uuid>).` or `<name> (<uuid>) had no Goblin Lab progress.` |
| `/ft phasing status [player]` | Show Goblin Lab progress for one player, or for everyone with progress. | One line per player, such as `Alice (<uuid>): goblin_lab_power=1, goblin_lab_recipe_a=1`. Without a player the first line is `Phasing is on; 2 player(s) with Goblin Lab progress.` |
| `/ft status` | Show every setting, the weather, the frozen time, the layout of the existing temple and the layout in `config.json`. | Starts with `=== Forgotten Temple Settings ===`. |
| `/ft reload` | Load `config.json` again after editing it by hand. | `Forgotten Temple configuration reloaded!` |
| `/ft debug [on or off]` | Turn verbose logging on or off. Without an argument it flips. | `Debug mode enabled - verbose logging active.` or `Debug mode disabled.` |

`/ft phasing reset` and `/ft phasing status` find a player by the full name of an online player, then by UUID, then by a name the mod saw while phasing was on. Upper and lower case do not matter. Otherwise they reply `Unknown player '<name>' (not online and never seen by Forgotten Temple).`

The presets for weather and time are in [Settings](/mod/forgotten-temple/settings#time-and-weather). Only `/ft phasing reset` and `/ft phasing status` work from the server console. Every other subcommand typed in the console replies `Sender must be a player or provide the --player option!` and does nothing. `/ft` has no `--player` option, so run those commands in game. `/ft` alone in the console lists the subcommands.
