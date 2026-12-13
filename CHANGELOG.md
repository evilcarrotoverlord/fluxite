# Changelog

## [0.46.27] - Unreleased

### Added
- New Fluxite Lamp model with six layouts and sixteen dye-coloured variants. Cyan is the base colour; the standard recipe makes cyan and the other fifteen colours are dye recolours (right-click with a dye or craft eight lamps around one). Wrench, Configurator and Fluxite Core cycle the layout instead of rotating it.
- Fluxite lamps expose a CC:Tweaked peripheral for the render-only colour (`getColor`, `getBaseColor`, `hasOverride`, `setColor`, `clearColor`) and the layout (`getState`, `setState(1-6)`). The colour never changes the block, data or drops. Notes in `cc/lamp_api.md`.
- Assembler, Ore Assembler and Solar Generator now drop as one item carrying their stored slots and FE; placing that item restores the contents.
- Optional Industrial Foregoing compat: the cyan laser lens can now drill fluxite ore (stone and deepslate) through the new `c:ores/fluxite` tag.
- Fluxmeter monitor label: a per-meter caption shown half-size under the RF/t readout, clipped to the monitor plane minus one pixel. It is set from the GUI (under the title bar, above the throughput readout), capped at 9 characters, stored and synced with the meter, and readable/writable over CC with `getLabel()` / `setLabel(text)`.

### Fixed
- Fluxite ore and deepslate fluxite ore render from the refreshed GeckoLib geo export again: the shell uses the real stone/deepslate texture and the core the emissive fluxite atlas, so the authored UVs survive. The shell is lit from the brightest neighbouring cell, so it no longer turns brown in world.
- Fluxmeter inventory slots are now visible, the screen title is centred in its title bar, and switching a face OFF/PULL/PUSH reconnects adjacent cables immediately.
- Dyson laser shots are paid from the laser-pixel focus bank instead of the Fluxite Core, so a charged core no longer refuses a shot the network can afford.
- Closing the game no longer hangs at "Stopping!" - the totem skin downloader's shutdown hook is gone and its downloads run on daemon threads.
- Leaving a world no longer freezes silently: a fluxmeter in a chunk that was being unloaded asked the level for its own block again, which reloaded that same chunk, so world shutdown never ran out of chunk work.
- Cables drop their cached hitbox/collision shape immediately on neighbour changes.
- Orbital laser audio no longer points at missing samples; the loop is crossfaded into its head so it repeats without a dropout.
- Assembler, ore assembler and solar generator drops are now server-only, and breaking them in creative no longer drops an item, so the client cannot spawn a duplicate of a carried machine.
- Assembler and ore assembler status updates no longer resend their whole inventory every tick while running.
- Orbital laser shots at the same coordinates in different dimensions no longer cancel each other.
- Fluxite drones keep their remaining lifetime, fire cooldown and owner across chunk reloads.
- FTB Chunks protection results are cached per dimension, so separate dimensions can no longer share a claim verdict.
- Upgrade item tooltips no longer pull client-only classes into the common item package, removing a dedicated-server class-loading risk.
- The assembler now includes the recipe result count in its output-room check, so a multi-item result can no longer push the output slot past its stack limit.

### Changed
- Orbital laser audio is a per-shot start -> loop -> end set (`orbital_laser_start/loop/end`), so overlapping beams keep their own sound.
- Battery flow limit confirmed at 1% of capacity after storage upgrades, across blocks, multiblocks and the item form.
- Refreshed the assembler, collector, lamp, fluxmeter item and generator geo models; the generator animates both four-piston banks and the battery ships only the new `geo/battery.geo.json`.
- Fluxite Plate Block now has its proper display name.
