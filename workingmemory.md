# Working Memory

## Status: TASK COMPLETE (v0.43.5)

Goal was: audit all of `src/` for dead code, duplicates and bloat; reduce size without
removing or breaking any function. Done. `./gradlew build --rerun-tasks --offline` is green
(only the 2 pre-existing JEI deprecation warnings), the jar is at the project root, and
`codeindex.md` has been refreshed with the new shared classes and a full change log.

No open questions and no pending work. This file is intentionally empty of task state; it
exists only because `.clinerules` requires it to be present during a task and cleaned up after.

## If you continue this work later
- The one-commit / dirty-working-tree warning at the top of `codeindex.md` still applies: the
  working tree is the source of truth, never bulk-overwrite.
- A pre-session backup of the whole `src` tree (406 files) is at
  `C:\Users\Carrot\AppData\Local\Temp\opencode\fluxite_backup_20261004\src` if any of these
  refactors need to be walked back. It will not survive a temp cleanup.
- Four items were deliberately left alone and are documented in `codeindex.md`; the two that
  need an owner decision rather than a mechanical fix are:
  1. `assets/minecraft/textures/environment/sun.png` (126 B) overrides the vanilla sun.
     Deleting it restores the vanilla sun - a visible change, so it was not touched.
  2. `pack.mcmeta` is missing, and `fluxite_battery` / `synaptic_capacitor` / `infusion_bridge`
     have no block loot tables, so those blocks currently drop nothing.