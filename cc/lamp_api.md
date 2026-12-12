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
