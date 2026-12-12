# Fluxite receiver (collector) peripheral

Every Fluxite receiver exposes a CC:Tweaked peripheral of type `fluxite:collector`. It reports the receiver's own structure stats plus the owner's Dyson-sphere network totals.

```lua
local receiver = peripheral.find("fluxite:collector")
if not receiver then error("no fluxite collector attached") end
```

The peripheral is **read-only**. Values come straight from the block entity, which already refreshes them every 20 ticks, so reading never triggers a grid scan outside that cadence.

## Owner network — `getNetworkInfo()`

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

| Field | Type | Description |
| --- | --- | --- |
| `owner` | string\|nil | Owner's player name. |
| `isMainReceiver` | boolean | Whether this is the main receiver. |
| `charging` | boolean | Whether currently charging. |
| `validLocation` | boolean | Whether the structure is at a valid location. |
| `beamColor` | number | Beam colour (RGB). |
| `usePlayerColour` | boolean | Whether the player colour is used. |
| `ticksUntilWindow` | number\|nil | Ticks until the charging window (server only). |
| `windowRemaining` | number\|nil | Ticks remaining in the charging window (server only). |
