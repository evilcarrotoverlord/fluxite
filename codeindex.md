# Fluxite Mod Code Index

## Project Overview
**Fluxite** is a Minecraft NeoForge mod (1.21.1) adding energy generation, storage, transportation, and automation blocks with advanced abilities and Dyson sphere mechanics.

**Key Details:**
- **Mod ID:** `fluxite`
- **Minecraft Version:** 1.21.1
- **NeoForge Version:** Defined in gradle.properties
- **Java Version:** 21
- **Build System:** Gradle with NeoForge ModDev plugin

---

## Package Structure

```
com.fluxite
├── FluxiteMod.java                    # Main mod entry point
├── FluxiteCommands.java               # Command registration
├── ability/                           # Player abilities system
├── block/                             # Block and BlockEntity implementations
├── client/                            # Client-side rendering, screens, handlers
├── compat/                            # Compatibility layers (JEI, Jade, Curios, Draconic Evolution)
├── config/                            # Configuration classes
├── data/                              # Data classes and saved data
├── energy/                            # Custom energy storage implementations
├── entity/                            # Custom entities
├── event/                             # Event handlers
├── inventory/                         # Item handlers and storage
├── network/                           # Networking/packets
├── registry/                          # Registry classes for all game objects
└── util/                              # Utility classes
```

---

## Core Systems

### Energy System (`com.fluxite.energy`)
- **`IEnergyStorageLong`** - Long-based energy storage interface
- **`BaseEnergyStorage`** - Abstract base for energy storage (long stored/max suppliers)
- **`GeneratorEnergyStorage`** - Output-only view shared by the fuel AND solar generators
- **`BatteryEnergyStorage`** - Block battery storage
- **`BatteryItemEnergyStorage`** - Item battery storage
- **`AssemblerEnergyStorage`** - Assembler machine storage
- **`AbilityCoreEnergyStorage`** - Ability core storage
- **`FeFormat`** - Formatting utilities

### Block System (`com.fluxite.block`)
**Base Classes:**
- `BaseGeneratorBlock` / `BaseGeneratorBlockEntity` - Generator base
- `BaseCapacitorBlock` / `BaseCapacitorBlockEntity` - Capacitor base
- `BlockEntitySync` - Sync utilities
- `CableFaceMode`, `BatteryFaceMode`, `AssemblerFaceMode` - Face connection enums

**Blocks:**
| Block | BlockEntity | Description |
|-------|-------------|-------------|
| `FluxiteCableBlock` | `FluxiteCableBlockEntity` | Energy transportation |
| `FluxiteBatteryBlock` | `FluxiteBatteryBlockEntity` | Energy storage |
| `FluxiteAssemblerBlock` | `FluxiteAssemblerBlockEntity` | Crafting machine |
| `FluxiteLampBlock` | `FluxiteLampBlockEntity` | Light source |
| `GeneratorBlock` | `GeneratorBlockEntity` | Fuel-based generator |
| `SolarGeneratorBlock` | `SolarGeneratorBlockEntity` | Solar power generator |
| `SynapticCapacitorBlock` | `SynapticCapacitorBlockEntity` | Advanced capacitor |
| `InfusedCapacitorBlock` | `InfusedCapacitorBlockEntity` | DE-infused capacitor |
| `TransformerBlock` | `TransformerBlockEntity` | Voltage conversion |
| `ReceiverBlock` | `ReceiverBlockEntity` | Wireless energy receiver |
| `RailgunBlock` | `RailgunBlockEntity` | Projectile weapon |
| `CollectorExtenderBlock` | `CollectorExtenderBlockEntity` | Range extender |

### Ability System (`com.fluxite.ability`)
- **`Ability`** - Base ability interface
- **`AbilityRegistry`** - Registry for abilities
- **`AbilitySlotResolver`** - Slot resolution logic
- **`AbilityCoreData`** - Core data storage
- **`AbilityModuleData`** - Module data

**Abilities:**
- `FluxiteDroneAbility` - Drone deployment
- `FluxiteWarpAbility` - Teleportation
- `FluxiteBlinkStrikeAbility` - Blink strike attack

**Player States:**
- `WarpPlayerState`, `TotemPlayerState`, `BlinkStrikePlayerState`

### Dyson Sphere System (`com.fluxite.data`)
- `DysonSphereSavedData` - World-saved sphere data
- `DysonConfig` / `DysonConfigScreen` - Configuration
- `CubeGrid`, `SpherePixel`, `SailMoveTask` - Sphere mechanics
- `PlayerNetworkData` - Player network sync

### Client Rendering (`com.fluxite.client`)
- **Models:** GeoJSON models for blocks/items (GeckoLib)
  - **`FluxiteBlockGeoModel`** - Shared base for every block model. Holds the single
    `fluxiteblock.png` atlas, the `CUTOUT` / `TRANSLUCENT` render types, and derives the geo path
    from a constructor arg (the asset id and geo filename differ for e.g. the battery).
    Subclass only to add `setCustomAnimations`; a static model can be used directly.
  - **`FluxiteItemGeoModel`** - Separate base for geo *items* (needs `getAnimationResource`);
    shared by every `FluxiteGeoBlockItem` via `FluxiteGeoBlockItemRenderer`.
- **Renderers:** `DroneRenderer`, `DysonSphereRenderer`, `TotemEffectRenderer`
- **`GlowingBlockEntityRenderer`** - Base for the 6 glow renderers (ramp update + `drawBone` /
  `drawGlow` hooks)
- **`RenderSupport`** - Package-private renderer plumbing: `ATLAS`, `FULL_BRIGHT`, `V_SHIFT`,
  `EMISSIVE`, and `lightFromCellAbove` for the full-blocking collector-style blocks
- **`UVShiftVertexConsumer`** - Shared UV-shifted vertex consumer (10 usages)
- **Handlers:** `MarkerRenderHandler`, `SunBeamRenderHandler`, `ReceiverBeamClientHandler`
- **Input:** `ClientAbilityInput`, `ModKeyMappings`

### Compatibility (`com.fluxite.compat`)
All compat packages are guarded by `ModList.isLoaded(...)`; the mod loads fine without any of them.
| Module | Purpose | Entry point |
|--------|---------|-------------|
| `jei` | Recipe categories for Generator Fuel & Assembling | `FluxiteJeiPlugin` (`@JeiPlugin`) |
| `jade` | Energy overlay display | `FluxiteJadePlugin` (`@WailaPlugin`) |
| `curios` | Ability Core as wearable | `FluxiteCuriosCompat` |
| `draconicevolution` | Infusion Bridge reactor automation | `DraconicEvolutionCompat` |
| `computercraft` | Railgun + collector peripherals for CC:Tweaked | `ComputerCraftCompat` |

NOTE: `draconicevolution` is guarded in code but is NOT declared as an optional dependency in
`neoforge.mods.toml`, and `data/fluxite/recipe/infusion_bridge.json` references `draconicevolution:`
items, so that one recipe logs a datapack parse error when DE is absent. Worth fixing separately.

### Registry Classes (`com.fluxite.registry`)
- `ModItems` - All items
- `ModBlocks` - All blocks
- `ModBlockEntities` - All block entities
- `ModEntityTypes` - Custom entities (Drone)
- `ModMenus` - Screen handlers
- `ModRecipes` - Recipe types
- `ModSounds` - Sound events
- `ModCapabilities` - Capability registration
- `ModAttachments` - Data attachments
- `ModDataComponents` - Data components
- `ModCreativeTabs` - Creative tabs

### Inventory (`com.fluxite.inventory`)
- **`FixedSizeStackHandler`** - Base for all machine handlers: slot count that can't drift on
  NBT load, plus the shared `acceptsChargeItem` capability test
- `AssemblerItemHandler` - Assembler inventory
- `GeneratorItemHandler` - Generator fuel/input
- `SolarGeneratorItemHandler` - Solar generator
- `BatteryItemHandler` / `BatteryItemStackHandler` - Battery storage
- `AbilityItemStackHandler` - Ability core modules

### Screens (`com.fluxite.menu` + `com.fluxite.client`)
- **`FluxiteScreen`** - Shared base for ALL Fluxite container screens: guarantees vanilla slot
  tooltips, and owns title-bar dragging (`beginTitleBarDrag` / `endTitleBarDrag`). Screens opt
  into dragging by calling `beginTitleBarDrag` from their own `mouseClicked`.
- **`AdvancedModularMachineScreen`** - Static draw helpers (nine-slice, slots, bars, buttons,
  `inTitleBar`, `inRect`) consumed by 7 screens
- **`SidePopup`** - Shared face-config popup (battery + assembler)
- Screens: `BatteryScreen`, `AbilityCoreScreen`, `FluxiteAssemblerScreen`, `ReceiverScreen`,
  `GeneratorScreen`, `RailgunScreen`, `DysonConfigScreen`

### Networking (`com.fluxite.network`)
- `ModNetworking` - Packet registration

### Events (`com.fluxite.event`)
- `ModEvents` - Common game events
- `RailgunServerEvents` - Railgun server logic

---

## Resources

### Data (`src/main/resources/data/fluxite/`)
- **recipes/** - 50+ JSON recipes for all machines
- **loot_table/blocks/** - Block loot tables

### Assets (`src/main/resources/assets/fluxite/`)
- **blockstates/** - Block state definitions
- **geo/** - GeckoLib model definitions (.geo.json)
- **animations/** - Animation definitions
- **textures/** - Block/item textures
- **sounds/** - Custom sounds
- **lang/en_us.json** - English translations

---

## Dependencies (from build.gradle)

**Required:**
- GeckoLib (GeoJSON rendering for railgun)

**Optional (Soft Dependencies):**
- JEI (Recipe viewing)
- Jade/WTHIT (Energy overlays)
- Curios API (Wearable ability core)
- Draconic Evolution + BrandonsCore (Infusion Bridge)
- CC:Tweaked (railgun + collector peripherals)

---

## Key Entry Points

1. **Mod Initialization:** `FluxiteMod` constructor
2. **Registry Registration:** All `Mod*.register(modBus)` calls
3. **Capability Registration:** `ModCapabilities::register` via `RegisterCapabilitiesEvent`
4. **Networking:** `ModNetworking::register` via `RegisterPayloadHandlersEvent`
5. **Event Bus:** `NeoForge.EVENT_BUS.register(ModEvents.class)`
6. **Ability Registration:** In `FMLCommonSetupEvent` listener
7. **Client Setup:** `ClientSetup` (`@EventBusSubscriber(Dist.CLIENT)`)
8. **Renderers/Screens:** registered in `ClientSetup` via `registerBlockEntityRenderer` /
   `registerScreen`

---

## Repo Safety Notes (read before editing)
- This repo has **ONE commit** (`0df183d`) and a large uncommitted working tree.
  **The working tree IS the source of truth** - there is no history to restore from.
  NEVER bulk-overwrite a file; use targeted `edit` hunks with a unique `oldString`.
- `./gradlew compileJava` has reported UP-TO-DATE right after real edits (a killed
  `ChildProcess` poisoned the incremental state). Use `--rerun-tasks` when in doubt.

---

## Build Commands
```bash
./gradlew build                    # Build mod jar
./gradlew runClient               # Run client
./gradlew runServer               # Run server
./gradlew runData                 # Run data generators
./gradlew jar                     # Compile only
./gradlew build --rerun-tasks --offline   # Trustworthy offline rebuild
```

---

## Change Log — v0.43.5 (dead code + duplication sweep, no behaviour change)

**Removed dead code (provably unreferenced):**
- `AbilityCoreEnergyStorage.chargeOneTick(long)` — 0 call sites; the same capped logic was
  already inlined in `receiveEnergy`/`extractEnergy`.
- `CubeGrid.neighborsOf(int,int)` — 0 call sites. The `neighbors` table it read is still live
  (`buildCrossFace`, `reachableCells`); only the accessor was dead.
- `FluxiteAssemblerScreen.ENERGY_BAR_HEIGHT` — `private`, 0 references.
- 35 unused imports across 22 files (verified with a compile after each batch).
- 11 orphan resources (23,029 B): `textures/gui/1.html` (a stray Three.js preview page),
  `models/block/fluxite_generator_base.json` + `fluxite_solar_generator_base.json` (MD5-identical
  duplicates of the live models, never referenced), `models/item/damage_upgrade_t{1,2,3}.json` +
  their 3 PNGs (`DamageUpgradeItem` is registered as `power_upgrade_t*`, so the `damage_upgrade_*`
  paths can never resolve), `textures/item/tendril.png` + `fluxite_tendril.png` (0 references).

**Collapsed duplication:**
- `client/model/*`: 12 near-identical `DefaultedBlockGeoModel` subclasses -> one
  `FluxiteBlockGeoModel` base. Verified all 12 still resolve to the **exact same** asset id, geo
  file and render type. (-9,990 B)
- Title-bar dragging hoisted from 7 screens into `FluxiteScreen`. `RailgunScreen` keeps its own
  `mouseReleased` (it short-circuits `handled ||`, so it calls `endTitleBarDrag()` explicitly)
  and its own `mouseDragged` (RGB picker + cube widget must run first). (-3,624 B)
- Deleted `SolarGeneratorEnergyStorage` — byte-identical to `GeneratorEnergyStorage`;
  `GeneratorEnergyStorage` now takes the shared supertype `BaseGeneratorBlockEntity`.
- `inventory/`: added `FixedSizeStackHandler` (slot-count guard that stops `deserializeNBT`
  resizing itself + shared `acceptsChargeItem`); 5 handlers now extend it.
- `client/renderer/`: added `RenderSupport` (was 4 constants copy-pasted into 4 files) and
  `lightFromCellAbove` (was copy-pasted into 3).

**Result:** java 998,817 -> 980,587 B; resources 520,800 -> 497,771 B;
`fluxite-1.0.0.jar` 711,750 -> **695,164 bytes** (-16,586 B).

**Deliberately NOT changed** (flagged as intentional / already optimal):
- `compat/` — no dead classes, no cross-package overlap. `FluxiteEnergyStorageProvider` being
  instantiated twice in `FluxiteJadePlugin` is required by Jade's API, not redundancy.
- `assets/minecraft/textures/environment/sun.png` — a 126 B namespace override of the vanilla
  sun. Deleting it would **restore the vanilla sun**, a visible change. Needs an owner decision.
- `lang/en_us.json` — 38 of 39 grep-negative keys are consumed implicitly by vanilla
  `getDescriptionId()`. Pruning risks silent `translation.unknown.key`.
- `FluxiteAssemblerModel`'s translucent comment, `AbilityItemStackHandler`'s module-mirror block,
  `RailgunFireBeamRenderer`, `UVShiftVertexConsumer`, `GlowRamp` — already shared/optimised.

**Not yet done:** `pack.mcmeta` is missing from `src/main/resources/assets/fluxite/`
(add `{"pack":{"pack_format":34,"description":"Fluxite"}}`), and `fluxite_battery`,
`synaptic_capacitor` and `infusion_bridge` have no `loot_table/blocks/*.json`, so those blocks
drop nothing.

---

## Change Log — v0.43.6 (transformer hitbox + sunbeam)

**`TransformerBlock` hitbox:** dropped the 4x4 glass stem from all four facings. The javadoc
had documented it as "glass stem [-2,6,-8]/[4,4,9]"; it was the middle box of every `Shapes.or`
(`Block.box(6,6,7,10,10,16)` NORTH, `Block.box(6,6,0,10,10,9)` SOUTH, and the two rotated
`9x4x4` forms WEST/EAST). Body + connection plate remain, and in every facing the plate still
touches the body (they share a face at z=1 / z=15 / x=1 / x=15), so the shape stays connected.
`geo/transformer.geo.json` is deliberately UNCHANGED - the model still draws the stem, only the
hitbox stops reporting it.

**`SunBeamRenderHandler`:** added `BASE_SINK = 0.3F`, subtracted from the receiver column's near
anchor (`pos.getY() + (13.5f/16f - BASE_SINK)`). The column is a square section of radius
`GLOW_RADIUS` (0.25) around its axis, so starting it at the emitter cap put its top edge at
0.84 + 0.25 = 1.09 - just above the block's top face, and the beam clipped out of the collector's
silhouette when viewed from the side or below. Only the NEAR end moves: the far end is
`base + top` == the scaled sun offset, so the column still reaches the sun unchanged and simply
gets 0.3 blocks longer.

---

## Change Log — v0.43.7 (beam width now follows real throughput)

**Bug:** `tierScale` implemented the requested thickness table exactly (1 k->0.1, 10 k->0.25,
100 k->0.5, 1 M->1, 10 M->2 ... 1000 T->10, where 1.0 = the vanilla beacon beam this was forked
from), but it was fed `ReceiverBlockEntity.transferRatePerTick` — the structure's rated
extraction CEILING, computed purely from transformer count and ring count
(`(BASE_TRANSFER_PER_TICK + transformers * TRANSFER_PER_TRANSFORMER) << rings`). Real energy flow
had zero influence, so the beam looked identical at 4 kRF/t and 64 MRF/t.

Worse, `BASE_TRANSFER_PER_TICK = 10_000_000` put a hard floor of 10 MRF/t under that value, so the
table's 0.1 / 0.25 / 0.5 / 1.0 / 2.0 steps were unreachable dead code - the beam could only ever
be scale 3.0-10.0, and a bare collector and a 4-transformer one both sat at 3.0.

**Fix:** the width now uses `ReceiverBlockEntity.lastChargedPerTick` ("FE actually pulled out of
the owner's network into this collector on its last charge tick"), which is exactly what the old
comment there always said the beam should use. Chain:
`ReceiverBlockEntity.lastChargedPerTick` -> `ReceiverBeamPacket.throughputPerTick` (renamed from
`transferRatePerTick`) -> `ReceiverBeamClientHandler` -> `SunBeamClientState.ReceiverBeam` ->
`tierScale` -> `CORE_RADIUS * scale` / `GLOW_RADIUS * scale`.

Kept packet-driven rather than reading the client block entity, because that is the whole point
of `SunBeamClientState`: the beam keeps drawing when the receiver is frustum-culled or its chunk
unloaded. `transferRatePerTick` is still sent to the client via the BE tag and still drives the
GUI readout and the CC peripheral - it is only the beam WIDTH that now follows throughput.

`chargeFromNetwork` returns early (before assigning `lastChargedPerTick`) when the collector bank
is full or the network is empty, so the width holds at its last value instead of snapping to the
0.1 floor - a full bank just keeps the beam at its previous thickness.

---

## Change Log — v0.43.9 (block mining speed / drops fix)

**Bug:** all 13 blocks in `ModBlocks` (plus the DE-only `infusion_bridge`) declared
`.requiresCorrectToolForDrops()`, but the mod shipped **no block tags at all** - no
`data/*/tags/` directory existed. Vanilla checks mining speed with

```java
if (state.requiresCorrectToolForDrops() && !correctToolDrops(tool, state)) speed *= 0.3f;
```

and `correctToolDrops` only passes when the block is in a matching `minecraft:mineable/*` tag.
With no tag, EVERY tool counted as incorrect, so all blocks mined at 0.3x speed no matter what
was held - effective hardness 6.67 for the cable (2.0) and 16.7 for the railgun (5.0). The same
predicate gates `Block.getDrops`, so the blocks were very likely dropping nothing either.

**Fix:** added `data/minecraft/tags/block/mineable/pickaxe.json` (`"replace": false`, so it
merges into the vanilla tag) listing all 14 blocks. Every entry was cross-checked against
`ModBlocks` / `DraconicEvolutionCompat` so nothing references a nonexistent block, and no
registered block is left out.

**Not done - deliberate:** no `minecraft:needs_*_tool` tier tag was added. Without one, any
pickaxe tier breaks and drops these blocks; adding e.g. `needs_stone_tool` (matching their
hardness 2-5 / resistance 6, comparable to iron blocks) would require stone or better. That is a
balance decision, not a bug fix.

---

## Change Log — v0.43.10 (reactor fuel gate, quieter sounds, git tracking fix)

**Infusion Bridge exploit fixed.** `canExchange` only checked `convertedFuel.get() >= value`, but a
cold / stopped / warming reactor keeps whatever `convertedFuel` was left from its last run. That
meant a dead reactor could still be fed endless awakened draconium and pay out a chaos fragment
per item while producing nothing. Now also requires
`core.reactorState.get() == TileReactorCore.ReactorState.RUNNING` (enum verified against the DE jar:
INVALID, COLD, WARMING_UP, RUNNING, STOPPING, COOLING, BEYOND_HOPE; `ManagedEnum.get()` returns T).
Only a live reactor converts fuel back into chaos, so only a live reactor may pay out.

**Sounds quieter and shorter-range.** Both the fixed-range SoundEvent and the sounds.json
attenuation were changed together so they cannot drift:
- railgun shot 64 -> 32
- receiver beam 96 -> 48
- both entries gained `"volume": 0.75` in sounds.json (single-sourced; the per-sound code volumes
  of 0.7 railgun / 1.0 beam stay untouched and multiply through it)

**Git tracking fixed.** `build/` and `.gradle/` are in `.gitignore` but still had 478 tracked files
(461 + 17) left over from the initial commit, so every build dirtied the working tree. Now
`git rm -r --cached build .gradle` - the files stay on disk, they are just no longer tracked.
`git status` now only shows real source changes plus the known dev scratch files.

**Still untracked / needs an owner decision:** `dyson_lasermodule.png` (367 B) is an orphaned
texture - no Java reference, no item model, no lang key; and `src.zip`, `build_output.log`,
`fluxite_railgun.lua`, `fluxite_reciever.lua` are dev scratch.

---

**The receiver now exports energy directly**, like the transformer, hard-capped at
`DIRECT_OUTPUT_PER_TICK = 20_000_000` (20 MRF/t). Two paths share that ONE budget, so together
they still total 20 MRF/t:
1. **Bottom-side active push** (pre-existing, kept) into whatever sits directly below.
2. **New `Capabilities.EnergyStorage.BLOCK` registration** for `RECEIVER_BE` on every side
   (it previously registered only the read-only `ENERGY_STORAGE_LONG`), so a cable plugged into
   the receiver pulls power with no transformer needed. Verified the cable already pulls on its
   own tick through `pullIn` -> `source.extractEnergy(...)`, so no active push is required for
   that path. `canReceive()` stays false and `receiveEnergy` still returns 0 - output only.

**Bug found and fixed while doing it (this is the "capping all stuff under it" suspicion, and it
was real).** The old bottom-side output did a REAL `pullEnergy(20_000_000L, false)` every tick
*before* checking whether anything below could accept, then refunded the unaccepted amount to
`storedEnergy`. The refund restored storage but **never restored `transferredThisTick`**, so the
per-tick budget was consumed by a push that usually went nowhere - starving the transformers
every single tick. It now simulates first and only really pulls what the target accepted, so a
foreign/empty block below costs nothing.

Also note the direct budget is deliberately NOT the shared structure budget
(`transferRatePerTick`, min 10 MRF/t): sharing it would have silently clamped a bare receiver
below its own advertised 20 MRF/t cap. Consequence to be aware of: a structure with transformers
can now drain up to `transferRatePerTick` (via transformers) **plus** 20 MRF/t (direct).

**Balance observation, not changed (needs an owner decision):** charge-in is
`CHARGE_RATE_FRACTION = 0.01` of structure capacity per tick, so a bare 100 MRF receiver charges
at ~1 MRF/t while it can discharge 10 MRF/t via transformers and 20 MRF/t directly. Sustained
full-rate draw will therefore drain a bare receiver much faster than it refills. This imbalance
predates v0.43.8.