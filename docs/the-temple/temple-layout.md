---
title: "Temple layout"
order: 1
published: true
---

`TempleLayout` in `config.json` picks the temple a new world is built from. It has no effect on a temple world that exists already.

| `TempleLayout` | Temple |
|---|---|
| `Chapter1` | Default. The Chapter I temple the vanilla portal opens, with the Goblin Lab. |
| `Chapter0` | The temple from before Chapter I, without the Goblin Lab. |

An unknown value logs `Unknown TempleLayout '<value>'. Use Chapter1 or Chapter0. Using Chapter1.` `/ft status` shows the layout of the existing temple as `Temple Layout` and the configured one as `TempleLayout (config, new worlds)`. A temple created by a version before 1.1.0 has no layout marker and shows as `Legacy`.

## Switching layouts

An existing temple world is never rebuilt. When `TempleLayout` names another layout than the existing temple, every start logs a warning that begins `Config TempleLayout is <layout> but the existing temple <path> uses the <layout> layout. The existing world is kept as it is.` A `Legacy` temple logs it at every start, with `was made by a version before 1.1.0 and has no layout marker` in place of `uses the <layout> layout`. To switch:

1. Stop the server.
2. Back up the universe and player data.
3. Move `universe/worlds/ForgottenTemple` out of `worlds`.
4. Start the server.

The mod then builds a new temple from the configured layout and logs `Creating new temple world: ForgottenTemple`. The new temple starts fresh: blocks changed in the old one are not carried over. The moved folder keeps the old temple.
