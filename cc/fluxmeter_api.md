# Fluxite fluxmeter peripheral

Every Fluxite fluxmeter exposes a CC:Tweaked peripheral of type `fluxite:fluxmeter`. It reads the measured throughput and lets a computer drive the same controls as the GUI: per-face roles plus the optional per-tick cap.

```lua
local meter = peripheral.find("fluxite:fluxmeter")
if not meter then error("no fluxite fluxmeter attached") end
```

## Throughput — `getThroughput()`

| Field | Type | Description |
| --- | --- | --- |
| `throughput` | number | Energy that crossed the output faces during the last tick, in FE/t. |
| `value` | string | Formatted value line (matches the monitor display). |
| `unit` | string | Formatted unit line (e.g. `FE/t`). |

## Limit — `getLimit()`

| Field | Type | Description |
| --- | --- | --- |
| `limit` | number | Current per-tick cap in FE/t. |
| `enabled` | boolean | Whether the cap is enforced. |

## Set limit — `setLimit(value)`

| Parameter | Type | Description |
| --- | --- | --- |
| `value` | number | New per-tick cap in FE/t, clamped to `0`–`FluxmeterBlockEntity.MAX_LIMIT`. |

Does not enable the cap by itself; use `setLimitEnabled` or `toggleLimit`.

## Enable/disable limit — `setLimitEnabled(enabled)`

| Parameter | Type | Description |
| --- | --- | --- |
| `enabled` | boolean | Whether to enforce the per-tick cap. |

## Toggle limit — `toggleLimit()`

| Returns | Description |
| --- | --- |
| boolean | The new enabled state. |

## Label — `getLabel()` / `setLabel(text)`

The caption shown half-size under the RF/t readout. It is stored trimmed and capped at 9 characters.

| `setLabel` parameter | Type | Description |
| --- | --- | --- |
| `text` | string | New caption; empty string clears it. Longer text is truncated to 9 characters. |

| Returns | Description |
| --- | --- |
| string | `getLabel()` returns the current caption (`""` when unset). |

## Sides — `getSides()`

Returns every face and its role. The monitor (front) face is reported read-only.

| Field | Type | Description |
| --- | --- | --- |
| `<side>` | string | Face role: `"input"`, `"output"` or `"disabled"`. One entry per side name (`down`, `up`, `north`, `south`, `west`, `east`). |
| `front` | string | The monitor face name. |
| `configurable` | table | Maps each side name to a boolean: whether that face's role can be changed. |

## Set side role — `setSide(side, mode)`

| Parameter | Type | Description |
| --- | --- | --- |
| `side` | string | Face name, e.g. `"north"`, `"down"` (case-insensitive). |
| `mode` | string | `"input"`, `"output"` or `"disabled"` (case-insensitive). |

| Returns | Description |
| --- | --- |
| boolean | `true` when the role was set; `false` for a bad side/mode name or the monitor face. |
