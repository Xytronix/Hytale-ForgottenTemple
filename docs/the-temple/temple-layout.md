---
title: "Temple layout"
order: 1
published: true
---

`TempleLayout` in `config.json` picks the temple a new world is built from.

| `TempleLayout` | Temple |
|---|---|
| `Chapter1` | Default. The Chapter I temple the vanilla portal opens, with the Goblin Lab. |
| `Chapter0` | The temple from before Chapter I, without the Goblin Lab. |

An unknown value falls back to `Chapter1` and logs a warning. `/ft status` shows the layout of the existing temple and the one in the config. A temple without a layout marker shows as `Legacy`.

## Switching layouts

An existing temple world is never rebuilt. When the config names another layout, the server logs a warning and keeps the existing temple.

1. Stop the server.
2. Back up the universe and player data.
3. Move `universe/worlds/ForgottenTemple` out of `worlds`.
4. Start the server.

The mod then builds a new temple from the configured layout. The moved folder keeps the old temple.
