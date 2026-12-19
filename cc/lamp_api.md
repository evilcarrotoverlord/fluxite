# Fluxite lamp peripheral

Every Fluxite lamp exposes a CC:Tweaked peripheral of type `fluxite:lamp`.

```lua
local lamp = peripheral.find("fluxite:lamp")
```

## Colours

Colour changes are a **render-only override**. They never replace the block, so breaking the lamp
still drops the colour it was placed as. Use them for status lights and displays.

| Method | Returns | Description |
| --- | --- | --- |
| `getColor()` | string | Colour currently being rendered (override or base). |
| `getBaseColor()` | string | Colour the block was placed as. |
| `hasOverride()` | boolean | `true` while a render override is active. |
| `setColor(name)` | boolean | Sets the rendered dye colour, e.g. `"cyan"`, `"light_blue"`, `"red"`. Returns `false` for an unknown name. |
| `clearColor()` | nil | Removes the override and shows the block's own colour again. |

## Layout state

The lamp has six authored layouts. State is a real block property, so it is saved with the world and
survives breaking/replacing the block entity.

| Method | Returns | Description |
| --- | --- | --- |
| `getState()` | number | Current layout, `1`-`6`. |
| `setState(state)` | boolean | Sets layout `1`-`6`. Returns `false` when out of range. |

## Grids

Lamps connected through a shared block face form a grid. Coordinates are integer offsets from
the lamp you wrapped, so `0, 0, 0` is the base lamp and adding or removing lamps never renumbers
the rest. A grid is capped at 256 lamps.

| Method | Returns | Description |
| --- | --- | --- |
| `getGrid()` | table | `{ base = {x, y, z}, count = n, lamps = { {x, y, z, state, color, base, override}, ... } }`. |
| `getLamp(x, y, z)` | table or nil | One cell at that offset, or `nil` when no lamp is there. |
| `setBatch(changes)` | `true, applied` or `false, reason` | Applies a list of `{x, y, z, state, color, clearColor}` entries. |
| `setGrid(change)` | `true, applied` or `false, reason` | Applies one `{state, color, clearColor}` change to every lamp in the grid. |
| `clearGrid()` | `true, applied` or `false, reason` | Clears the colour override from every lamp in the grid. |

### Batch rules

- Grid writes are **batched only** (`setBatch`, or `setGrid`/`clearGrid` for uniform
  changes); there is no per-cell setter for connected lamps. The single-lamp
  `setColor`/`setState` methods below still work for the lamp itself.
- A batch lands at most **8 times per second** (125 ms). Calls that arrive sooner are merged,
  with the newest entry winning per cell, and flushed on the next free slot. `setGrid` uses
  the same queue, so it cannot race or bypass the cap.
- `state` is a layout `1`-`6`, `color` a dye name, and `clearColor = true` drops the override.
  Omitted fields leave that cell untouched.
- An invalid entry rejects the whole batch, so a typo never half-applies.
- Layout writes only send client updates, so a large panel cannot cascade through neighbours.

```lua
local lamp = peripheral.find("fluxite:lamp")
local panel = lamp.getGrid()

-- paint the whole panel one colour (one call, no per-cell table)
lamp.setGrid({ color = "red" })

-- paint a checkerboard: one batch per frame, at most 8 frames per second
for _, cell in ipairs(panel.lamps) do
  cell.color = ((cell.x + cell.z) % 2 == 0) and "red" or "blue"
end

for frame = 1, 24 do
  lamp.setBatch(panel.lamps)
  sleep(0.125)
end
```

## Example

```lua
local lamp = peripheral.find("fluxite:lamp")
if not lamp then error("no lamp attached") end

print("base colour:", lamp.getBaseColor())
print("state:", lamp.getState())

lamp.setColor("green")
lamp.setState(4)

sleep(2)

lamp.clearColor()
lamp.setState(1)
```
