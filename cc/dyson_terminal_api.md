# Fluxite Dyson Terminal peripheral

Every Fluxite Dyson Terminal exposes a CC:Tweaked peripheral of type `fluxite:dyson_terminal`. It reads Dyson-sphere networks/pixels and controls the owner's target pixel.

```lua
local term = peripheral.find("fluxite:dyson_terminal")
if not term then error("no fluxite dyson terminal attached") end
```

## State ? `getState()`

| Field | Type | Description |
| --- | --- | --- |
| `owner` | string\|nil | Owner player name/UUID. |
| `publicAccess` | boolean | Whether other players may open the terminal. |
| `hasSailTarget` / `hasFrameTarget` / `hasLaserTarget` | boolean | Whether each independent target is set. |
| `sailTargetFace` / `frameTargetFace` / `laserTargetFace` | number | Target face, or `-1` when none. |
| `sailTargetPixel` / `frameTargetPixel` / `laserTargetPixel` | number | Target pixel index. |
| `gridSize` | number | Dyson grid size per face side. |
| `sailsPerPixel` | number | Sails required to complete one pixel. |
| `framesPerPixel` | number | Frames required to complete one pixel. |

## Owner network ? `getNetworkInfo()`

Returns this terminal owner's own network totals.

| Field | Type | Description |
| --- | --- | --- |
| `owner` | string | Owner's player name. |
| `color` | number | Owner's network colour (RGB). |
| `sails` | number | Total sails. |
| `stored` | number | Stored energy in FE. |
| `capacity` | number | Capacity-per-sail config value. |
| `effectiveSails` | number | Effective sails (with bonuses). |
| `completedFrames` | number | Completed frames. |
| `looseSails` | number | Sails without frames. |
| `pixels` | number | Number of non-empty pixels owned. |

## All networks ? `getNetworks()`

Returns every player's network, keyed by player name. Each value has the same fields as `getNetworkInfo()`.

## Pixels ? `getPixels(face, limit)`

Returns non-empty pixels on one face (0?5), or on every face when `face` is `-1`. Rows are capped at 512.

| Parameter | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`?`5`, or `-1` for every face. |
| `limit` | number | Maximum rows to return (capped at 512). |

| Returns | Description |
| --- | --- |
| table | Rows keyed by `1`..`N`, each a pixel table (see below). |

## Pixels of one player ? `getPixelsOf(face, ownerName, limit)`

As `getPixels`, but only pixels belonging to one player.

| Parameter | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`?`5`, or `-1` for every face. |
| `ownerName` | string | Player name (or UUID string). Empty/`nil` means no filter. |
| `limit` | number | Maximum rows to return (capped at 512). |

## One pixel ? `getPixel(face, index)`

| Parameter | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`?`5`. |
| `index` | number | Pixel index on that face. |

| Returns | Description |
| --- | --- |
| table\|nil | The pixel table, or `nil` when out of range or empty. |

## Pixel table

| Field | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`?`5`. |
| `index` | number | Pixel index. |
| `col` | number | Column within the face grid. |
| `row` | number | Row within the face grid. |
| `owner` | string\|nil | Owning player name. |
| `sails` | number | Sails contributed to this pixel. |
| `frames` | number | Frames contributed to this pixel. |
| `sailsMax` | number | Sails required to complete (`sailsPerPixel`). |
| `framesMax` | number | Frames required to complete (`framesPerPixel`). |
| `sailProgress` | number | `sails / sailsMax`, `0`?`1`. |
| `frameProgress` | number | `frames / framesMax`, `0`?`1`. |
| `complete` | boolean | Whether both sails and frames are complete. |
| `moving` | boolean | Whether the pixel is locked by a move. |

## Target pixel ? `targetPixel(face, index)`

Aims at a pixel under the same ownership/frame-lock rules as railgun targeting.

| Parameter | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`?`5`. |
| `index` | number | Pixel index. |

| Returns | Description |
| --- | --- |
| boolean | `true`. Throws when the terminal is not loaded, has no owner, or targeting is refused. |

## Clear target ? `clearTarget()`

| Returns | Description |
| --- | --- |
| boolean | `true`. |
