# Fluxite railgun peripheral

Every Fluxite railgun exposes a CC:Tweaked peripheral of type `fluxite:railgun`. It reads the Dyson-sphere grid and every player's network, and drives mode + pixel targeting.

```lua
local railgun = peripheral.find("fluxite:railgun")
if not railgun then error("no fluxite railgun attached") end
```

The peripheral acts strictly as the railgun's own owner (bound at placement or on first menu open). A computer has no player identity, so it never claims or redirects anything on another player's behalf. Targeting goes through `RailgunBlockEntity#tryTargetPixel`, the same routine the GUI's pixel click uses.

Pixel tables only include non-empty pixels: a full grid is 6 x 32^2 = 6144 cells, so returning every cell would be unusable in Lua.

## State — `getState()`

| Field | Type | Description |
| --- | --- | --- |
| `mode` | string | Raw selection: `"auto"`, `"sail"`, `"frame"` or `"laser"`. |
| `effectiveMode` | string | What `auto` currently resolves to from the ammunition slot. |
| `frameMode` | boolean | Whether frame mode is active. |
| `owner` | string\|nil | Railgun's owner player name. |
| `hasTarget` | boolean | Whether a pixel is targeted. |
| `targetFace` | number | Targeted face, or `-1` when none. |
| `targetPixel` | number | Targeted pixel index. |
| `obstructed` | boolean | `true` when line of sight to the sun is blocked. |
| `canShoot` | boolean | Whether the railgun can fire. |
| `loaded` | boolean | Same as `canShoot`. |
| `charged` | boolean | Whether stored energy covers `costPerShot`. |
| `energy` | number | Stored energy in FE. |
| `capacity` | number | Capacity in FE. |
| `costPerShot` | number | FE cost per shot. |
| `validLocation` | boolean | Whether the railgun is at a valid location. |
| `gridSize` | number | Dyson grid size per face side. |
| `sailsPerPixel` | number | Sails required to complete one pixel. |
| `framesPerPixel` | number | Frames required to complete one pixel. |

## Owner network — `getNetworkInfo()`

Returns this railgun's owner's own network totals.

| Field | Type | Description |
| --- | --- | --- |
| `owner` | string | Owner's player name. |
| `color` | number | Owner's network colour (RGB). |
| `sails` | number | Total sails. |
| `stored` | number | Stored energy in FE. |
| `capacity` | number | Capacity in FE. |
| `generation` | number | Generation in FE/t. |
| `effectiveSails` | number | Effective sails (with bonuses). |
| `completedFrames` | number | Completed frames. |
| `looseSails` | number | Sails without frames. |
| `pixels` | number | Number of non-empty pixels owned. |

## All networks — `getNetworks()`

Returns every player's network, keyed by player name. Each value has the same fields as `getNetworkInfo()`.

## Pixels — `getPixels(face, limit)`

Returns non-empty pixels on one face (0–5), or on every face when `face` is `-1`. Rows are capped at 512.

| Parameter | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`–`5`, or `-1` for every face. |
| `limit` | number | Maximum rows to return (capped at 512). |

| Returns | Description |
| --- | --- |
| table | Rows keyed by `1`..`N`, each a pixel table (see below). |

## Pixels of one player — `getPixelsOf(face, ownerName, limit)`

As `getPixels`, but only pixels belonging to one player.

| Parameter | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`–`5`, or `-1` for every face. |
| `ownerName` | string | Player name (or UUID string). Empty/`nil` means no filter. |
| `limit` | number | Maximum rows to return (capped at 512). |

## One pixel — `getPixel(face, index)`

| Parameter | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`–`5`. |
| `index` | number | Pixel index on that face. |

| Returns | Description |
| --- | --- |
| table\|nil | The pixel table, or `nil` when out of range or empty. |

## Pixel table

| Field | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`–`5`. |
| `index` | number | Pixel index. |
| `col` | number | Column within the face grid. |
| `row` | number | Row within the face grid. |
| `owner` | string\|nil | Owning player name. |
| `sails` | number | Sails contributed to this pixel. |
| `frames` | number | Frames contributed to this pixel. |
| `sailsMax` | number | Sails required to complete (`sailsPerPixel`). |
| `framesMax` | number | Frames required to complete (`framesPerPixel`). |
| `sailProgress` | number | `sails / sailsMax`, `0`–`1`. |
| `frameProgress` | number | `frames / framesMax`, `0`–`1`. |
| `complete` | boolean | Whether both sails and frames are complete. |
| `moving` | boolean | Whether the pixel is locked by a move. |

## Set mode — `setMode(mode)`

| Parameter | Type | Description |
| --- | --- | --- |
| `mode` | string | `"auto"`, `"sail"`, `"frame"` or `"laser"`. |

| Returns | Description |
| --- | --- |
| boolean | `true`. Throws on an unknown mode. |

## Target pixel — `targetPixel(face, index)`

Aims at a pixel under the same rules as the GUI's click, including refusing to redirect while the owner already has an unfinished pixel targeted.

| Parameter | Type | Description |
| --- | --- | --- |
| `face` | number | Face `0`–`5`. |
| `index` | number | Pixel index. |

| Returns | Description |
| --- | --- |
| boolean | `true`. Throws when the railgun is not loaded, has no owner, or targeting is refused. |

## Clear target — `clearTarget()`

| Returns | Description |
| --- | --- |
| boolean | `true`. |
