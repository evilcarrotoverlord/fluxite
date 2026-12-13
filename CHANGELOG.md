# Changelog

## [0.46.27] - 2026-12-13

### Added
- New Fluxite Lamp model with six layouts and sixteen dye-coloured variants; cyan is the base colour, the other fifteen are dye recolours, and the wrench, Configurator and Fluxite Core cycle the layout instead of rotating it.
- Fluxite lamps have a CC:Tweaked peripheral for the render-only colour and the layout (`cc/lamp_api.md`).
- Assembler, Ore Assembler and Solar Generator drop as one item carrying their stored slots and FE, and placing it restores the contents.
- Fluxmeter monitor label: a 9-character caption under the RF/t readout, set from the GUI or over CC with `getLabel()` / `setLabel(text)`.
- Optional Industrial Foregoing compat: the cyan laser lens can drill fluxite ore (stone and deepslate) through the new `c:ores/fluxite` tag.

### Fixed
- Fluxite ore and deepslate fluxite ore render from the refreshed GeckoLib geo export again, with the real shell texture and emissive core, and no longer turn brown in world.
- Fluxmeter inventory slots are visible, the title is centred in its title bar, and switching a face OFF/PULL/PUSH reconnects adjacent cables immediately.
- Dyson laser shots are paid from the laser-pixel focus bank instead of the Fluxite Core, so a charged core no longer refuses a shot the network can afford.
- Closing the game no longer hangs at "Stopping!", and leaving a world no longer freezes silently.
- Cables drop their cached hitbox/collision shape immediately on neighbour changes.
- Orbital laser audio no longer points at missing samples and repeats without a dropout, and shots at the same coordinates in different dimensions no longer cancel each other.
- Machine drops are server-only and creative breaks no longer drop an item, so a carried machine cannot be duplicated; assembler status updates no longer resend the whole inventory every tick.
- Fluxite drones keep their lifetime, fire cooldown and owner across chunk reloads, and FTB Chunks protection verdicts are cached per dimension.
- Upgrade item tooltips no longer load client-only classes on a dedicated server.
- The assembler includes the recipe result count in its output-room check, so a multi-item result cannot overflow the output slot.

### Changed
- Orbital laser audio is a per-shot start -> loop -> end set (`orbital_laser_start/loop/end`), so overlapping beams keep their own sound.
- Battery flow limit confirmed at 1% of capacity after storage upgrades, across blocks, multiblocks and the item form.
- Refreshed the assembler, collector, lamp, fluxmeter item and generator geo models; the generator animates both four-piston banks and the battery ships only the new `geo/battery.geo.json`.
- Fluxite Plate Block now has its proper display name.
