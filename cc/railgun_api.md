# Fluxite railgun peripheral

Every Fluxite railgun exposes a CC:Tweaked peripheral of type `fluxite:railgun`. It reports railgun state/mode and firing readiness.

```lua
local railgun = peripheral.find("fluxite:railgun")
if not railgun then error("no fluxite railgun attached") end
```

## State ? `getState()`

| Field | Type | Description |
| --- | --- | --- |
| `mode` | string | Current mode (`auto`, `sail`, `frame`, `laser`). |
| `effectiveMode` | string | Effective mode AUTO resolves to. |
| `frameMode` | boolean | Whether frame mode is active. |
| `owner` | string\|nil | Owner player name/UUID. |
| `hasTarget` | boolean | Whether a pixel is targeted. |
| `targetFace` | number | Targeted face, or `-1` when none. |
| `targetPixel` | number | Targeted pixel index. |
| `obstructed` | boolean | Whether sun line-of-sight is blocked. |
| `canShoot` / `loaded` | boolean | Whether the railgun can fire. |
| `charged` | boolean | Whether it has enough energy for a shot. |
| `energy` | number | Stored FE. |
| `capacity` | number | FE capacity. |
| `costPerShot` | number | FE cost per shot. |
| `validLocation` | boolean | Whether location is valid. |
| `gridSize` | number | Dyson grid size per face side. |
| `sailsPerPixel` | number | Sails required to complete one pixel. |
| `framesPerPixel` | number | Frames required to complete one pixel. |

## Mode ? `setMode(mode)`

| Parameter | Type | Description |
| --- | --- | --- |
| `mode` | string | `"auto"`, `"sail"`, `"frame"`, or `"laser"`. |

| Returns | Description |
| --- | --- |
| boolean | `true`. Throws on invalid mode. |

> Dyson network/pixel/target methods moved to the Dyson Terminal peripheral (`cc/dyson_terminal_api.md`).
