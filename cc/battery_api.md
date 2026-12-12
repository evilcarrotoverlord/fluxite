# Fluxite battery peripheral

Every Fluxite battery exposes a CC:Tweaked peripheral of type `fluxite:battery`.

```lua
local battery = peripheral.find("fluxite:battery")
if not battery then error("no fluxite battery attached") end
```

The peripheral is **read-only**: it reports the battery's own stored energy plus the totals of the connected battery multiblock. It never writes energy.

## Single block — `getEnergy()`

Returns a table describing this block only.

| Field | Type | Description |
| --- | --- | --- |
| `stored` | number | Energy stored in FE. |
| `capacity` | number | Maximum energy capacity in FE. |
| `fill` | number | Fill fraction, `0`–`1`. |
| `transferRate` | number | Face transfer rate in FE/t. |
| `flow` | number | Last tick's flow in FE/t (positive when charging, negative when discharging). |

Example:

```lua
local e = battery.getEnergy()
print(("stored %d / %d FE (%.1f%%)"):format(e.stored, e.capacity, e.fill * 100))
print(("flow %+d FE/t"):format(e.flow or 0))
```

## Whole multiblock — `getNetwork()`

Returns a table describing every battery in the connected multiblock. Cluster values come from the block entity's synced whole-structure totals, so reading them never forces a scan.

| Field | Type | Description |
| --- | --- | --- |
| `stored` | number | Combined stored energy of the array in FE. |
| `capacity` | number | Combined capacity of the array in FE. |
| `fill` | number | Fill fraction of the array, `0`–`1`. |
| `batteries` | number | Number of battery blocks in the multiblock. |

Example:

```lua
local n = battery.getNetwork()
print(("array: %d blocks, %d / %d FE (%.1f%%)"):format(
    n.batteries, n.stored, n.capacity, n.fill * 100))
```

## Example program

```lua
local battery = peripheral.find("fluxite:battery")
if not battery then error("no fluxite battery attached") end

local e = battery.getEnergy()
local n = battery.getNetwork()

print(("this block: %s / %s FE"):format(e.stored, e.capacity))
print(("array: %d blocks, %s / %s FE"):format(n.batteries, n.stored, n.capacity))
```
