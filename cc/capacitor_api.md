# Fluxite capacitor peripheral

Every Fluxite capacitor (base/infused/synaptic) exposes a CC:Tweaked peripheral of type `fluxite:capacitor`. A capacitor is chained to a receiver structure; through it you can read that receiver's network and collector-structure stats.

```lua
local capacitor = peripheral.find("fluxite:capacitor")
if not capacitor then error("no fluxite capacitor attached") end
```

The peripheral is **read-only**: it reads the receiver structure the capacitor belongs to, but never modifies it.

## Connection — `isConnected()`

| Returns | Description |
| --- | --- |
| boolean | `true` when this capacitor is chained to a receiver structure. |

## Owner network — `getNetworkInfo()`

Returns the owner's Dyson-sphere network totals, or `nil` when not connected.

| Field | Type | Description |
| --- | --- | --- |
| `owner` | string\|nil | Owner's player name. |
| `stored` | number | Combined stored energy of the array in FE. |
| `capacity` | number | Combined capacity of the array in FE. |
| `generation` | number | Generation in FE/t. |
| `sails` | number | Total sails. |
| `completedFrames` | number | Completed frames. |
| `looseSails` | number | Sails without frames. |

## Collector structure — `getStructure()`

Returns this collector structure's build stats, or `nil` when not connected.

| Field | Type | Description |
| --- | --- | --- |
| `storedEnergy` | number | Banked energy in FE. |
| `capacity` | number | Structure capacity in FE. |
| `transferRate` | number | Transfer rate in FE/t. |
| `output` | number | Last output per tick. |
| `chargedPerTick` | number | Last charged per tick. |
| `completedRings` | number | Completed rings count. |
| `capacitors` | number | Linked capacitor count. |
| `infusedCapacitors` | number | Linked infused capacitor count. |
| `synapticCapacitors` | number | Linked synaptic capacitor count. |
| `transformers` | number | Transformer count. |

## State — `getState()`

Returns ownership, main-receiver flag, charging state and the charging window. When not connected, returns `{ connected = false }`.

| Field | Type | Description |
| --- | --- | --- |
| `connected` | boolean | Whether chained to a receiver. |
| `owner` | string\|nil | Owner's player name. |
| `isMainReceiver` | boolean | Whether this is the main receiver. |
| `charging` | boolean | Whether currently charging. |
| `validLocation` | boolean | Whether the structure is at a valid location. |
| `beamColor` | number | Beam colour (RGB). |
| `usePlayerColour` | boolean | Whether the player colour is used. |
| `ticksUntilWindow` | number\|nil | Ticks until the charging window (server only). |
| `windowRemaining` | number\|nil | Ticks remaining in the charging window (server only). |
