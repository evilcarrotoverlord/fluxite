# CodeIndex — Fluxite

> Auto-generated index of the source tree.
> **Mod ID:** `fluxite` | **MC Version:** 1.21.1 | **Loader:** NeoForge (21.1.249)

---

## Fast Navigation
* [1. Overview](#1-overview)
* [2. Package Directory](#2-package-directory)
* [3. Subsystems & Features](#3-subsystems--features)
* [4. Resource Files](#4-resource-files)
* [5. Architecture Notes & Critical Bugs](#5-architecture-notes--critical-bugs)
* [6. Tracked Files](#6-tracked-files)

---

## 1. Overview
Sci-fi power-generation/transmission mod: Dyson-sphere solar sails fired by railguns, receivers/transformers,
cables, capacitor banks, a big-buffer Fluxite Battery (geo model + per-face side configurator GUI), a solar
generator, an assembler for upgrades, ability cores, drones/warp items. All energy is stored/passed as
`long` FE (`IEnergyStorageLong`).

* **Main Mod Class:** `FluxiteMod` — Wires registration (DeferredRegistries), networking, events, mod buses.
* **Layout:** `src/main/java/com/fluxite/`, `src/main/resources/` (assets/data), Gradle build files.
* **Clientside dispatcher:** `client/ClientSetup.java` (screens, BERs, key mappings, HUD handlers).

---

## 2. Package Directory

### `com.fluxite`
* **FluxiteMod.java** — Main `@Mod`; init registry DeferredHolders, capability attach (ModCapabilities), events.

### `com.fluxite.registry` (DeferredRegistries)
* **ModBlocks.java** — All blocks incl. `FLUXITE_BATTERY` (`MapColor.COLOR_PURPLE`, strength 4/6, `noOcclusion`)
  and (Round #38) `GENERATOR` (full 16³ shape, `noOcclusion`, `RenderShape.ENTITYBLOCK_ANIMATED`, BURNING prop).
* **ModBlockEntities.java** — BE types incl. `FLUXITE_BATTERY` and (Round #38) `GENERATOR`.
* **ModItems.java** — All items incl. `FLUXITE_BATTERY` (`DeferredItem<FluxiteBatteryItem>`); geo-item helpers
  (Round #38) `GENERATOR` as `FluxiteGeoBlockItem` w/ `geo("fluxite_generator.geo.json")`,
  `blockTexture("fluxiteblock")`, `itemAnimation("fluxite_generator")`.
* **ModMenus.java** — `BATTERY_MENU` via `IMenuTypeExtension.create(BatteryMenu::fromNetwork)`; (Round #38) `GENERATOR_MENU`.
* **ModDataComponents.java** — `BATTERY_DATA` (+ ABILITY_CORE_DATA), `ABILITY_MODULE_DATA` (on the ability
  module items: their 3 save/restore expansion slots), `WARP_TARGET_DATA` (now on the warp MODULE item),
  wire `Codec`/`StreamCodec`.
* **ModCapabilities.java** — Attach handlers: battery BE gets ENERGY_STORAGE_LONG + EnergyStorage.BLOCK +
  ItemHandler.BLOCK; battery item gets EnergyStorage.ITEM (`BatteryItemEnergyStorage`). (Round #38)
  generator BE gets ENERGY_STORAGE_LONG (GeneratorEnergyStorage) + ItemHandler.BLOCK (GeneratorItemHandler).
* **ModCreativeTabs.java**, **ModSounds.java**, **ModRecipes.java**, **ModEntityTypes.java**, **ModAttachments.java**.

### `com.fluxite.compat.draconicevolution` (DE-gated, Round #52)
* **DraconicEvolutionCompat.java** — own DeferredRegisters (block/item/BE) for the Infusion Bridge;
  `init()`/`registerCapabilities()` are called ONLY when `ModList.isLoaded("draconicevolution")`
  (FluxiteMod/ModCapabilities/ModCreativeTabs/ClientSetup guard every use, so no DE class loads without DE).
* **InfusionBridgeBlock.java** — clings to a DE reactor stabilizer (`TileReactorStabilizer`) with its
  BOTTOM stuck to any stabilizer face: FLOOR (on top, FACING = player horizontal opposite),
  CEILING (hangs under it, click DOWN; FACING = player horizontal opposite), WALL (click a side ->
  FACING = the ⊥ of BASE closest to pointer heading, so it yaws ALONG the wall to face the player,
  2 orientations/side). Properties: `FACING` + `BASE` (both horizontal, `DirectionProperty.create(
  "base", HORIZONTAL)`, = direction of the stabilizer from the bridge, meaningful on WALL only) +
  `ATTACH_FACE` → **48 blockstate variants** (4×4×3). `canSurvive` = exact support cell only
  (below/above/pos.relative(BASE) instanceof stabilizer, breaks like a plant). Shared
  `mountRotation(facing, face, base)`: pitchTo(anchor DOWN/M−UP/…) then yaw = atan2((front×want)·axis,
  front·want) (front = model −Z after pitch; want = dirToVec(facing)) → reproduces the old floor yaw
  for floor mounts; consumed by `shapeFor` (hitbox BASE px {5,0,5,11,6,11}/{11,5,5,16,11,11}/
  {0,5,5,5,11,11}/{2,2,5,5,5,11}/{11,2,5,14,5,11}, rotated about px (8,8,8), corners clamped 0..16),
  the renderer, and the BE ports.
* **InfusionBridgeBlockEntity.java** — ONE atomic exchange per injected item (no queue, no ticker,
  no stored state): `IntakeHandler.insertItem` checks the reactor holds that much chaos
  (`canExchange` = `core().convertedFuel >= value`), simulate-inserts the matching fragment into
  the output neighbour (refuses the item untouched if the output can't take all of it), then
  subtracts `convertedFuel`, credits `reactableFuel` (fuel accepted), and consumes one item — so
  refueling works while the reactor runs any tick it holds enough chaos. Fragment tiers per DE's own
  lang naming (small_chaos_frag = "Tiny", medium = "Small", large = "Large"): nugget(16) →
  CHAOS_FRAG_SMALL, ingot(144) → CHAOS_FRAG_MEDIUM, block(1296) → CHAOS_FRAG_LARGE. NO saturation
  drain (zeroing saturation stalled the reactor's conversion gate `saturation/maxSaturation >= 0.99`).
  Ports always opposite sides via `mountRotation · {model EAST / model WEST}`→cardinal (intake only,
  output face exposes nothing — fragments go straight into the output tile's handler).

### `com.fluxite.block`
* **AssemblerFaceMode.java** — `OFF→NEUTRAL→PUSH` per-face item-mode enum for the assembler
  (no Pull; next/previous cycle). **BatteryFaceMode.java** — `DISABLED→NEUTRAL→PUSH→PULL`
  face-mode enum (mirrors `CableFaceMode`).
* **BlockEntitySync.java** — shared `syncToClients(BE)` (single `sendBlockUpdated`, tracking-only); used by battery + cable.
* **(Round #38/#44) GeneratorBlock/GeneratorBlockEntity.java** — fuel-burning "Fluxite Generator":
  furnace fuels (burn ticks via the NeoForge `IItemStackExtension.getBurnTime(RecipeType.SMELTING)` —
  the deprecated `getFuel()` map is NOT used: it misses extension-registered fuels) → base 40 FE/t ×
  speed-slot multiplier (Round #44: `SPEED_UPGRADE_SLOT` accepts any `SpeedUpgradeItem`,
  multiplier = `1 + speedPercentForStack(tier,count)/100`; the old power/damage-multiplier path
  was removed, SolarGenerator keeps its own POWER_UPGRADE_SLOT); burn countdown is UNSCALED units
  decremented by the multiplier per tick, so the total FE per fuel is constant whatever the
  upgrade. 3 slots (SPEED_UPGRADE 0 / FUEL 1 / CHARGE 2), 250k buffer, extract-only, charges held
  item + pushes neighbours. `BURNING` blockstate drives the block-model variant swap AND (via
  `isBurning()`, synced) the client piston animation.
* **FluxiteBatteryBlock.java** — Double-right-click opens GUI; face config, neighbors; `onRemove` pops one
  data-carrying item; `setPlacedBy` restores `BatteryData`; `getCloneItemStack` = pick w/ contents.
* **FluxiteBatteryBlockEntity.java** — Holds `BatteryData` in `BATTERY_DATA` component; ticking transfer
  (0.1% capacity/face/tick via `TRANSFER_FRACTION=0.001`, per-face rate no shared budget;
  `getTransferRatePerTick()`); `getStorageTier()` from slot 0 upgrade; item handler bridge.
  `shareWithNeighbors()` every 10 ticks equalizes NEUTRAL<->NEUTRAL linked clusters (one shared cell);
  `lastTickFlow` net FE/tick (persisted "Flow") drives the GUI transfer line.
  `toData()` forces all 6 faces to NEUTRAL so face config does NOT survive on drop (energy+slots kept).
  (Round #10) `getClusterEnergyStats()` — BFS over mutually-NEUTRAL-linked batteries (same grouping as
  `shareWithNeighbors`) returns `long[]{totalStored,totalCapacity}` for Jade.
* **FluxiteCableBlock/Entity.java**, **SolarGeneratorBlock/Entity.java**, **FluxiteAssemblerBlock/Entity.java**
  (per-face item IO: PUSH exports output slot, PULL imports into inputs 0-7, EAST/WEST/UP/DOWN only via
  `sideModes[6]`, NBT int[] "SideModes", menu ids 0-5 fwd / 100-105 rev), **CableFaceMode.java**.

### `com.fluxite.data`
* **BatteryData.java** — record `(long energy, List<ItemStack> items, int[] faces)`; CODEC (faces via
  `Codec.INT.listOf()` xmap, NOT `Codec.INT_LIST` - absent) + STREAM_CODEC (faces via custom
  `StreamCodec<RegistryFriendlyByteBuf,int[]>` using `FriendlyByteBuf.readVarInt/writeVarInt`, NOT
  `ByteBufCodecs.INT_ARRAY` - absent).
* **AbilityCoreData.java**, **AbilityModuleData.java** (record `(List<ItemStack> items)`, CODEC +
  STREAM_CODEC + `empty()`/`isEmpty()`; the 3-fold upgrade storage on each module item),
  **WarpTargetData.java**, **UpgradeTiers.java** (STORAGE_BASE {1k,10k,100k},
  STORAGE_MULT {2,4,8}; `batteryCapacityFor(base,tier·count)` = base x MULT^count — battery upgrade
  multiplies base capacity, never replaces it).
* **CubeGrid.java** (`data` package, no client deps) — shared cube-surface adjacency + BFS + cross-edge table: neighbours
  derived geometrically (two cells adjacent iff their corner sets share exactly two corner points; face
  constants mirror DysonSphereRenderer FACE_ORIGIN/U/V, so server + GUI cube can never disagree).
   `reachableCells(srcFace,srcIndex,free)` = packed ids (face·area+index) reachable through free cells;
   `isReachable(...)` = dst free AND path exists. Cached per gridSize. Client `structurePath(task)`
   memoizes routes per sync (grid only changes via sync). This is the single validation for
  dyson-frame moves: server `startSailMove` + client `RailgunScreen` both go through it.

### `com.fluxite.inventory`
* **BatteryItemHandler.java** / **BatteryItemStackHandler.java** — 2 slots: 0 = storage-cell upgrade
  (`StorageUpgradeItem`, max 8), 1 = charge slot (item canReceive, max 1).
* **SolarGeneratorItemHandler.java**, **AssemblerItemHandler.java**, **AbilityItemStackHandler.java**
  (ability slot setStackInSlot/insertItem/extractItem intercepts: on module place restore its
  `ABILITY_MODULE_DATA` into the row's 3 expansion slots, on remove sync them onto the module THEN clear
  the row; expansion `isItemValid`/`getSlotLimit` (limit 0) gated on a module in the parent ability slot;
  onContentsChanged mirrors expansion changes to the module component).
* **(Round #38/#42) GeneratorItemHandler.java** — 3 slots (upgrade/fuel/charge); fuel slot accepts
  anything with a furnace burn time: `stack.getBurnTime(RecipeType.SMELTING) > 0` (the NeoForge
  `IItemStackExtension` burn-time hook — NOT `AbstractFurnaceBlockEntity.isFuel`, which is still
  vanilla-map based and rejects modded fuels).

### `com.fluxite.energy`
* **IEnergyStorageLong.java** — long-variant energy interface used everywhere.
* **BatteryEnergyStorage.java** (+ item variant **BatteryItemEnergyStorage.java**), base `BASE_CAPACITY =
  10_000_000L`; capacity = base x upgrade multiplier (`UpgradeTiers.batteryCapacityFor`); transfer =
  `max(1L, round(maxEnergy * 0.001))`.
* **SolarGeneratorEnergyStorage.java**, **AssemblerEnergyStorage.java**, **AbilityCoreEnergyStorage.java**, **FeFormat.java**.
* **(Round #38) GeneratorEnergyStorage.java** — extract-only mirror of the generator's buffer (fuel
  produces, upgrades cannot draw FE out via UI).

### `com.fluxite.menu`
* **BatteryMenu.java** — Dual ctor (block `BlockPos` vs held hand); `fromNetwork` reads flavor byte
  (0=block, 1=hand); `clickMenuButton` ids 0-5 fwd / 100-105 rev (`id % 100 == Direction#get3DDataValue`).
* **SolarGeneratorMenu.java**, **FluxiteAssemblerMenu.java**, **AbilityCoreMenu.java**, **AdvancedModularMachineScreen.java**, **RegenMenu.java** (TEMP slotless) + **RegenScreen.java** (TEMP sliders: 1-20 ticks/shift, 1-16 levels/step).
* **FluxiteScreen.java** — shared container-screen base: `render()` = vanilla + `renderCustomTooltips()` hook + guaranteed `renderTooltip()`; all 7 screens extend it.
* **drawInfoBackground** (sheet 24,0 info 9-slice, same layout as window frame) backs the railgun cube widget.
* **Energy bar** art moved to (25,24) empty / (25,30) filled, same 8px cap/mid/end + 3+1+3 rows; helpers take v-rows as params.
* **drawButton** via per-state `drawButtonBox`: normal (48,0,20x20,8px corners), pressed (68,2,19x18,top 8x6 — face drops 2px, right/bottom land as before).
  Solar screen (instance inside AdvancedModularMachineScreen) restyled to battery layout: bar (8,46) w160
  white + stored/max on bar, generation line y=57, slots (8,24)/(70,24), imageHeight 200 inv 106/164.
  (Round #43) AdvancedModularMachineScreen now owns all SLOT ICONS from the master sheet as tight sprites
  (ICON_CHARGE=(56,1) 8x14, ICON_POWER=(83,4) 8x6, ICON_UPGRADE=(90,1) 12x12, ICON_ABILITY=(101,0) 14x14,
  ICON_DEFENSE=(116,0) 12x14, ICON_FUEL=(108,14) 13x16 (Round #44 resize, was 14x17)) with `drawSlotIcon(g,sx,sy,u,v,w,h)` centering each
  in the 18x18 cell (offsets `sx+(18-w)/2`, `sy+(18-h)/2` - icons ship WITHOUT slot padding) + per-icon
  `public static draw{Charge,Power,Upgrade,Ability,Defense,Fuel}Icon` one-liners; all five screens (solar
  instance, generator, battery, assembler, ability core) now draw slot icons from the sheet instead of the
  old per-slot PNGs (chargeslot/powerslot/upgradeslot/abilityslot/defense), which are no longer referenced.
* **(Round #38/#42/#44) GeneratorMenu.java / GeneratorScreen.java** — same chrome as the solar/assembler family;
  slot layout speed-upgrade (8,24) / fuel (39,24) / charge (70,24); the upgrade slot has carried
  `GeneratorBlockEntity.SPEED_UPGRADE_SLOT` since Round #44 (was POWER_UPGRADE_SLOT, gens now via Speed
  chips - see GeneratorBlockEntity); fuel slot carries the sheet's FUEL icon
  (108,14 13x16, centered) as its background (replaces the Round #42 vanilla `furnace.png` flame); slot icons
  drawn via `AdvancedModularMachineScreen.draw{Upgrade,Charge,Fuel}Icon`;
  vertical burn bar (fuel REMAINING, drains, empty while idle) tint `0xFFFF7A32` sits in the 13px gap
  between the fuel + charge slots at screen x+58..x+65 / y+23..y+41 (Round #44 raised 1px:
  BURN_BAR_BOTTOM_Y 42->41). It's drawn via
  `drawVerticalProgressBar`'s ROTATION-BASE coords (x+40, y+41, len 18): the -90deg transform renders
  left edge at (x+length) and bottom at y, so the old literal (58,24) painted x+76..x+83 OVER the
  charge slot (Round #42 fix); energy bar (8,46) w160; gen line y=57 flips between `"+X FE/t"` (cyan)
  and `"No fuel"` (grey). `fromNetwork` mirrors the generator BE's sync.

### `com.fluxite.client`
* **BatteryScreen.java** — 176x200 GUI (AdvancedModularMachineScreen chrome): slots (8,24) upgrade
  (power icon) / (70,24) charge (charge icon) via `draw{Power,Charge}Icon`; energy bar x=8 y=46 w=160 white (no upgrade) or
  tier-tinted w/ "stored / max FE" text on bar; single "Transfer: ±net / max FE/t" line y=57
  (net = blockEntity.getLastTickFlow(), item = 0; max = transferRate x enabledFaces);
  toggle (150,72) w/ master-sheet gear icon (drawButtonIcon (24,26) 8x8) opens the SHARED `SidePopup`
  face grid (left fwd / right rev via `handleInventoryButtonClick(containerId, id)`,
  id%100==Direction#get3DDataValue); resolves roles against NORTH (no FACING); MODE_CELL_COLOR subtle
  {0xFF3A3F45, 0xFFD0D0D0, 0xFFA9C3E8, 0xFFE8B0A9} matching renderer tints; Escape + click-outside close.
* **SidePopup.java** — SHARED side-config popup used by both battery + assembler screens: 3x3 role grid
  (CELL 18/GAP 2/PAD 6/GRID_X 59/GRID_Y -68/SIZE 70), `resolve(role, facing)`, `roleAt`, `inBounds`,
  `render(g,font,x,y,facing,level,pos,enabled,cellColor,mx,my)` draws panel + enabled-cell THUMBNAIL of
  the neighbor block (`graphics.renderItem(stack, cx+1, cy+1)`) + mouse-pinned hover tooltip
  ("`Side\n<neighbor name>`", null level/pos → "-"). Callers pass an `enabled` Predicate to grey out
  sides they don't offer (battery `r -> true`; assembler UP/DOWN/LEFT/RIGHT only). Fills role of the
  removed per-screen dupes (Role enum, POPUP_GRID, POPUP_* consts).
* **ClientSetup.java** — `BatteryScreen::new`, `FluxiteBatteryBlockEntityRenderer::new`, keys, HUD.
* **model/FluxiteBatteryModel.java** — geo model for `geo/battery.geo.json`; PUSH/PULL plates always
  visible, NEUTRAL only when connectable, DISABLED hidden; `getRenderType` = `entityTranslucent`
  (the 1.6 glass corners inside `frame` keep their texture alpha).
* **renderer/FluxiteBatteryBlockEntityRenderer.java** — charge bar drawn ONCE on the model render
  type (railgun.png) via `UvShiftVertexConsumer` (adds `clamp(fill)*0.25` to every U, so the bar
  samples 16 at empty -> 32 at full; no alpha mask, no UV window, no gradient), tinted by the
  storage-cell tier (`tierColorFor`, white when no upgrade); plates re-drawn OPAQUE
  via `RenderType.entitySolid(TEXTURE)` FULL_BRIGHT tinted by mode (blue push / red pull),
  NEUTRAL falls through to the base pass uncoloured; `FULL_BRIGHT = 15728880`,
  COLOR_PUSH=0xA9C3E8, COLOR_PULL=0xE8B0A9. The 1.6 glass corners are inside `frame` (there is NO
  `corners` bone) and get translucency from the model render type (see FluxiteBatteryModel).
  (Round #10) The renderer overrides **`renderCubesOfBone`**: it re-draws ONLY the 8x1x1 charge-bar
  cubes inside the bar bones {bone..bone6} (they also carry 1.2x1.2x1.2 brackets / 2x2x1.2 pads which
  must stay untinted) — cubes with `size()==(8,1,1)` get the tier tint + UvShift, all others fall
  through to the normal `renderCube`. bars live inside `charge bar`'s sub-bones `bone..bone6`;
  identifier `geometry.battery`.
* **FluxiteAssemblerScreen.java** — 176x222 GUI, AdvancedModularMachineScreen chrome; popup = shared
  SidePopup with UP/DOWN/FRONT/BACK/LEFT/RIGHT enabled (6 cells), mode colours MODE_CELL_COLOR
  {0xFF3A3F45,0xFFD0D0D0,0xFFA9C3E8,0xFFE8B0A9}; left-click cycles forward / right-click reverse via
  menu ids BUTTON_SIDE_MODE_BASE=0 / REVERSE=100 (+dir.ordinal()); toggle (150,80) 18x18 w/ gear icon +
  sides summary tooltip ("E Push W Pull Up Off Down Off"); battery slot power icon, upgrades
  upgrade icon (both `AdvancedModularMachineScreen.draw{Power,Upgrade}Icon`, centered in the cells);
  (Round #44) craft-time progress bar relocated left of the upgrade column via
  `drawVerticalProgressBar` ROTATION-BASE coords (PROGRESS_BAR_X=76, PROGRESS_BAR_Y=75, len 56) →
  visible x+132..x+138 / y+19..y+75, top level with the battery slot's backing top (y+19); the
  FE/t readout under it is centered on the VISIBLE bar (barX+HEIGHT+W/2-textW/2, barY+4) - the old
  (119,46) constants put the bar off-screen (x+175) and the label mid-panel.
* **model/AssemblerModel.java** — geo model for `geo/assembler.geo.json` (bones bb_main,frame,top,west,
  east,bottom,south,north,walls,slots; `north` plate bone added); hides plate bones
  {top,west,east,bottom,south,north} when their face mode == OFF; spins the `slots` fan bone
  continuously: `setRotZ(t * FAN_SPIN_PER_TICK)` (0.05 rad/tick, positive Rz = CCW seen from front).
* **renderer/FluxiteAssemblerBlockEntityRenderer.java** — furnace-style rotateBlock (NORTH 0/SOUTH 180/
  EAST 270/WEST 90); static item icons per slot at baked SLOT_POSITIONS (z=0.035, scale 0.14, yaw 180,
  FULL_BRIGHT); plates OVERLAY: `renderRecursively` re-draws the 6 plate bones {top,west,east,bottom,
  south,north} via RenderType.entitySolid FULL_BRIGHT (model default entityTranslucent made them blend
  into the frame) — PUSH = muted blue 0xA9C3E8, NEUTRAL = falls through to the normal textured base
  pass (no tint), OFF = model hides it; geo walls verified NOT to occlude the plates
  (plates sit at the block's outer edges: top y15-16, west x7-8, north z -9, etc.); `renderCubesOfBone`
  override keeps the fan grill UPRIGHT: for bone "slots" each cube is counter-rotated about its own
  bbox centre (from the 6 quads' absolute vertex positions — GeoCube has NO origin() accessor: record
  = quads,pivot,rotation,size,inflate,mirror) by -getRotZ().
* **FluxiteAssemblerBlockEntity.java** — `CONFIGURABLE_SIDES` = {NORTH,SOUTH,EAST,WEST,UP,DOWN} (all 6);
  `sideModes[6]` indexed by `Direction#get3DDataValue`; NBT int[] "SideModes".
  (Round #44) `BASE_ENERGY_PER_CRAFT` 400L → 160_000L (= 800 FE/t × 200 base ticks) so the base
  per-tick draw = ceil(160000/200) = 800 (was 2); efficiency chips still cut the per-tick draw below
  that. Recipes default costs to the constant (energy_cost/processing_ticks optional in JSON).
* Other screens/models/renderers: AbilityCoreScreen, SolarGeneratorModel, FluxiteCableModel, more.
* **(Round #38) model/GeneratorModel.java** — geo model for `geo/fluxite_generator.geo.json` (bones
  `bb_main`; `pistons` pivot (1.5,13.1,1.5); `piston_1..4` with `bar` 3.7x1.6x1.6 rot [0,0,90] + `rod`
  2x0.5x2). `setCustomAnimations` slides each piston DOWN while `animatable.isBurning()`:
  `depth = sin²(θ_i) * 3px` with per-piston quarter-cycle phase offsets (θ_i = (t + i*halfCycle) mod
  cycle) over a 20-tick cycle — cam-dwell at fully-out. Sign follows the (javap-verified) geckolib
  `translateMatrixToBone` = `translate(-posX/16, +posY/16, +posZ/16)` — ONLY X is negated, so a
  negative `setPosY` moves down (matches working TransformerModel `setPosZ(-6)` slide-toward-front).
  Render type `entityTranslucent`, texture `fluxiteblock.png`.
* **(Round #38) renderer registration** in ClientSetup: `GeneratorModel` via `GeoBlockRenderer`.
  **CollectorModel / CollectorExtenderModel** (`geo/collector.geo.json` = Receiver, `geo/collector_extender.geo.json`)
  were replaced with the user's new exports; both now declare `format_version "1.12.0"` (geckolib
  only supports 1.12.0 — the old `1.21.110` triggered an "Unsupported geometry json version" warning).
  Textures unchanged (both sample `railgun.png`); `CollectorExtenderModel` still hides the
  straight vs corner bone sets by `CollectorExtenderBlock.CORNER`.
  **TransformerModel** now owns the `energy` bone: (Round #10) `setCustomAnimations` NEVER hides it —
  an ANIMATED rod slide eases a per-instance 0..1 factor (System.nanoTime dt, smoothstep) and
  `setPosZ(-6f * eased)` (6 geo px model-front; local offset so it rotates with the block) — out only
  while `getCableLink()!=null`. `TransformerBlockEntity.getCableLink()` checks ONLY the model-front
  neighbour = `FACING.getOpposite()` (FACING points toward the connected device; model +Z lands there):
  a `FluxiteCableBlock`, an adjacent `FluxiteBatteryBlockEntity`, or any block-side
  `Capabilities.EnergyStorage.BLOCK` that `canReceive()` (the old N/S/E/W/U/D any-energy scan was
  removed). The renderer only applies the Y180 flip + radiator emissive glow. geckolib 4.8.4 block
  rendering has **NO X-mirror** (confirmed via `RenderUtil` bytecode), so no mirror compensation is applied.
  `FluxiteCableBlockEntityRenderer` Basepass collar bones + (Round #10) per-face-mode DYE: a
  `renderRecursively` override re-draws collar bones {main4,main5,main2,main,main6,main3} on the same
  render type with `0xFF000000|tint` — OUTPUT/PUSH = blue 0xA9C3E8, INPUT/PULL = red 0xE8B0A9,
  NEUTRAL/non-collar bones fall through untinted.
  **FLAG (Round #7/10):** the collar DYE is a per-vertex alpha-layered tint over the railgun.png art —
  if the user still wants each section's main bone solidly dyed per mode this is the applied behaviour.
  **FluxiteCableModel** hides the Blockbench `hitboxes` group (geo/cable.geo.json = user's
  Downloads version, sha1 43E41A... — only adds those collision-proxy cubes; main-bone UVs unchanged).
  **item/FluxiteBatteryItem extends FluxiteGeoBlockItem**
  (stacksTo(1), shift-right-click opens held-hand menu, tier-bar colors 0x158528/0x845216/0x157985,
  tooltip key `fluxite.tooltip.fe_stored`).

### `com.fluxite.command`
* **FluxiteCommands.java** — `/fluxite {solar {color|set|sunsize} | movescomplete}`; `completeAllMoves`
  finishes queued sail moves. Note: `.executes(... )) );` count must close `literal("fluxite")` (fixed
  `)));` → `))));`).

### `com.fluxite` Dyson/railgun systems (merged: ex-`railgun.*` flattened into the main tree)
* **block/** RailgunBlock(Entity), CollectorExtender, BaseCapacitor, Receiver, Transformer.
  (Round #30) **InfusedCapacitorBlock/InfusedCapacitorBlockEntity**: extends BaseCapacitor(+Entity)
  under its own `INFUSED_CAPACITOR_BE`; own capacity = 10x; ReceiverBlockEntity counts
  `{plain,infused}` columns (linkedInfusedCapacitorCount, NBT "LinkedInfusedCapacitorCount");
  renderer `InfusedCapacitorBlockEntityRenderer` = fins glow like base + `emmisive` bone always
  glows (alpha max(clientGlow,0.35), no V-shift).
* **menu/** RailgunMenu/Screen, ReceiverMenu/Screen — **network/** all payloads + Client/ServerPayloadHandler;
  **util/SunPosition.java** (technical-coordinate sun calc).
  (Round #31) **client/DysonConfigScreenFactory.java**: static `WITH_CONFIG_SCREEN` IConfigScreenFactory
  holder so FluxiteMod's class file never references client-only types directly (dedicated-server safe —
  inline lambda caused RuntimeDistCleaner "Screen for invalid dist DEDICATED_SERVER").
  (Round #31c) **client/ReceiverBeamClientHandler.java**: holds the Minecraft.getInstance().level logic so
  network/ClientPayloadHandler keeps ZERO client-dist bytecode (playToClient method refs must link
  on the server to register the channels; NeoForge's dist-cleaner force-validates the whole class then).
* **Receiver beam colour (Round #6→#10):** ReceiverBlockEntity `beamColor` (0xRRGGBB, default 0xFFF299,
  NBT "BeamColor") + (Round #10) `usePlayerColour` flag (NBT "UsePlayerColour", default false),
  `applyBeamColour()` (owner's PlayerNetworkData.color via DysonSphereSavedData when toggled, else
  yellow) and `toggleBeamColour()` (setChanged + re-sync). ReceiverBeamPacket carries `color`;
  SunBeamClientState.ReceiverBeam stores it; SunBeamRenderHandler tints the beacon-style sky column
  via addBeaconColumn r/g/b floats. C2S `ReceiverBeamColourPacket(pos)` (registered in ModNetworking;
  handled by ServerPayloadHandler::handleReceiverBeamColour — claims unowned, then TOGGLES) is fired by
  the receiver screen's colour button (one line under Set-Main-Receiver, with an 8px swatch box); the
  button label flips: `[ Player beam ]` / `[ Yellow beam ]`.
(Round #coldfix) **multiplayer beam broadcast scoped:** tick() sends ReceiverBeamPacket ONLY to the
   receiver's owner (ServerPlayer via owner UUID, so they always see their beam from anywhere) plus
   `sendToPlayersTrackingChunk` (nearby players / fresh joiners), NOT sendToAllPlayers — every client
   was rendering every player's receivers, so strangers' beams appeared to "randomly move" across the
   world. Renderer anchors verified per-client correct (level stages get a camera rotation-only
   model-view, so base = pos - camera is exact; sun contact matches the cube's near face).
   (Round #beampassfix) **SunBeamRenderHandler stage-matrix fix:** ground-truthed from the
   LevelRenderer + GameRenderer sources: RenderLevelStageEvent.getModelViewMatrix() is the pure
   camera-rotation frustum matrix at BOTH AFTER_SKY and AFTER_ENTITIES (no -camera translation in
   the event or on the pose stack; LevelRenderer.renderLevel muls frustumMatrix into the
   RenderSystem model-view stack right before the entity pass). The old handler mul'd the event
   matrix onto that already-frustum-loaded AFTER_ENTITIES stack → double rotation = the MP "wrong
   angles / slides with movement" report; the intermediate "absolute world coords" change (base =
   world pos, top = sunOffset + camera - base) was WRONG for a rotation-only view and put the beam
   high in the sky east of the receiver. Fix: SunBeamRenderHandler multiplies the event matrix only
   in the AFTER_SKY pass (pushMatrix().mul(event matrix), exactly like DysonSphereRenderer); the
   AFTER_ENTITIES pass leaves the RenderSystem model-view stack COMPLETELY untouched - LevelRenderer
   already has the frustum matrix applied there (muls it in right before the entity pass), so the
   receiver beam draws camera-relative vertices (base = pos - camera, top = sunOffset - base,
   addVertex with the identity pose) into that state, the same recipe entities/block entities use.
That places the beam foot exactly on the
   receiver. (Round #beamsun) `sunlightContact()` returns the SUN CENTRE (sunDirection *
   SUN_DISTANCE) instead of the near face (which was SUN_DISTANCE - HALF_SIZE * sunSizeMultiplier *
   DRAW_SCALE): a large saved sun-size multiplier shrank the apex toward the receiver, so the beam
   stopped short ("needs to be way higher"). (Round #beamlong) On user request the receiver beam's
   apex is now doubled (sunOffset * 2 = 768, twice the sun distance) so it visibly pierces past the
   sun disc; this only works because the pass switched to a custom BEAM_RENDER_TYPE with
   NO_DEPTH_TEST (RenderType.create, DefaultVertexFormat.NEW_ENTITY, QUADS, mirroring
   entityTranslucentEmissive's shader/texture/TRANSLUCENT_TRANSPARENCY/NO_CULL/OVERLAY/COLOR_WRITE;
   NB this NeoForge build has pre-rename vertex formats, POSITION_COLOR_TEX_LIGHTMAP_NORMAL does
   not exist, must use NEW_ENTITY). The old depth-tested beam stopped dead at the cube's opaque
   near face no matter how far the apex went. Far-plane caveat: the raw doubled apex 768 == far =
   rdist*64 at the default 12-chunk render distance, so the tip lay ON the far plane and got
   clipped (that is why the receiver beam could not reach while the railgun shot - aimed at the
   sun centre, 384, half the far plane - always did); SunBeamRenderHandler clamps apexDist = ... (Round #beamsunend) The "doubled apex" was REMOVED: at low sun elevation the twice-as-long apex (752 along the sun's line = only Y~187 tall with the sun near the horizon) overshot the disc and ended mid-sky, which read as "the beam stops at height ~187 and doesn't reach the sun". The receiver beam's apex is now the SUN CENTRE (sunOffset = sunDirection*384) guarded by k = min(1, effectiveFar*0.9/384) (effectiveFar = effectiveRenderDistance*64 = GameRenderer getDepthFar = (effective rdist settings *16)*4), so the tip = sun centre at default render distance (far 768) and only pulls in if the sun centre would sit beyond 90% of far (e.g. effective render distance 6 => far 384 => sun centre exactly on the far plane => beam tip would clip before the disc -> user reported "ends short of visible sun" at rdist 12 but reach at 23, i.e. their effective far is being capped, likely by the server view-distance). Full beam keeps BEAM_RENDER_TYPE's NO_DEPTH_TEST so tall terrain never truncates it. Evidence trail: "beam stops at height 185/187" = depth-tested hill-truncation and doubled-apex-at-low-sun, "ends short of visible sun" at rdist 12 = effective-far-plane clip.
   (Round #beambeacon) **Receiver ray = vanilla beacon replication.** User: "replicate what the
   beacon does - it's not perfect but it does go further" (they disliked both stopping at the sun
   centre AND the flat translucent prism "being in front of other blocks"). Ground-truth from
   extracted BeaconRenderer.java: the beacon draws TWO layers via RenderType.beaconBeam(location,
   flag) - core flag=false (NO_TRANSPARENCY + COLOR_DEPTH_WRITE, full alpha) + glow flag=true
   (TRANSLUCENT_TRANSPARENCY + COLOR_WRITE, alpha 32), DefaultVertexFormat.BLOCK QUADS, texture
   minecraft:textures/entity/beacon_beam.png, 4 side quads around radius 0.2/0.25 from the block up
   to 1024 tall; UV v scrolls via floorMod(gameTime,40)-frac (core maxV = height*textureScale*
   (0.5/beamRadius), glow maxV = height*textureScale), u 0..1 across the face. User polish: the
   collector ray uses the mod's OWN texture fluxite:textures/gui/sunbeam.png (NOT the vanilla
   beacon_beam.png) and the v-scroll phase is NEGATED so the beam texture crawls DOWN toward the
   receiver instead of up toward the sun. SunBeamRenderHandler
   now mirrors it for the RECEIVER ray but SUN-AIMED: base = receiver emitter cap (camera-relative,
   AFTER_ENTITIES identity pose), direction = sunOffset line, far end reach = max(SUN_DISTANCE,
   effectiveFar*0.95) so it passes the disc and continues ~to the far plane like the beacon's 1024
   shaft. Cross-section 4 corners via perpendicularFrame(axis) (a = up×axis, b = axis×a); CORE_RADIUS
   0.2 / GLOW_RADIUS 0.25 × tierScale. BEAM_RENDER_TYPE/BEAM_TEXTURE/BEAM_HALF/BEAM_OPACITY/
   addPrism/addFace/rotate deleted; Quaternionf import dropped; class + sunlightContact javadocs
   reworded. Jar 681,984. Awaiting retest at rdist 12.
* **Railgun screen colour selector (Round #6→#10):** preset swatches were REMOVED; a single WIDE
  button (CUSTOM_BTN_W=200/CUSTOM_BTN_H=8 at CUSTOM_BTN_Y=COLOUR_LABEL_Y+11, y=250 — clears the
  Inventory label row at 260) reads
  "Custom colour: #RRGGBB" with a current-colour preview swatch on its right edge and opens a modal
  popup (120x88 at PICKER_X=70/PICKER_Y=62): 3 R/G/B sliders (0..255, knob + "R 128" label), live
  preview swatch + #RRGGBB text, "x" close. Modal: click slider → drag updates pickerRgb +
  DysonSphereClientCache.setColor (live preview), release commits via UpdatePlayerColorPacket; click
  outside closes. (Round #10) The popup background is fully opaque (0xFF1E1E26) so the 3D sun cube
  widget underneath never bleeds through, and `renderPicker` is drawn LAST in the `render()` override
  (after super.render + hover tooltips) so the popup is on top of every other UI element.
  Download/verification: receiver beam + sun colours all keyed off PlayerNetworkData.color (default 0xFFFFFF).

### Other packages
* **entity/** DroneEntity, RegenEntity (TEMP reveal-calibration dummy); **recipe/** AssemblingRecipe(+Input); **event/** ModEvents, RailgunServerEvents;
  **network/** ModNetworking, MarkedEntityPayload, AbilitySlotPressPayload; **compat/jade|jei|curios/**;
  (Round #40/#41) **compat/jei/GeneratorFuel{Category,Recipe}.java** - runtime JEI category listing every
  furnace-burnable fuel the generator accepts (every item with `stack.getBurnTime(RecipeType.SMELTING) > 0`,
  NOT the deprecated `getFuel()` map), showing
  FE/t (40 base), burn time in seconds and total FE per fuel; generator registered as catalyst and
  `IRecipeSlotsView` lives in `mezz.jei.api.gui.ingredient` (NOT `mezz.jei.api.recipe`).
  JEI deps in build.gradle are pinned to `files("libs/jei-1.21.1-neoforge-19.51.0.417.jar")` for
  compileOnly + localRuntime (matches the tested runtime jar; the maven `jei_version=19.21.0.247`
  no longer used).
   **item/** upgrades (Speed/Efficiency/Damage/Storage/Resistor/AbilityCore), geo items,
   warp/drone, SolarSailItem; **item/AbilityModuleItem.java** (abstract base for Drone/Warp/
   BlinkStrike items: carries `ABILITY_MODULE_DATA`, hover line `fluxite.tooltip.module_saved`,
   `appendModuleHoverText` hook; 2-arg ctor sets the module's max stack, Warp/Drone use
   `UpgradeTiers.ABILITY_MODULE_MAX_STACK` so a full 16-stack warp unlocks cross-dimension).
* **Fluxite-totem (core as unconsumed Totem of Undying):** **event/ModEvents.onLivingDeath** cancels lethal
  damage when a carried core (inv/Curios via findAbilityCore) covers the cost: level = resistor tier + 1
  (0..3), cost = 1000 + 1000*level RF via AbilityCoreEnergyStorage.consumeEnergy (no trigger when short),
  cooldown = 2400 - 400*level ticks in transient **ability/TotemPlayerState** (**registry/ModAttachments.TOTEM_STATE**);
  victim set to 1 HP, then granted the 5s (100-tick) grace effects — Absorption V, Regeneration V,
  DamageResistance V (MobEffectInstance amplifier 4) — right there in onLivingDeath; S2C **network/TotemTriggerPacket(entityId, uuid)** (registered in ModNetworking,
  handled by ClientPayloadHandler -> **client/TotemEffectTracker**). Tracker: 22 reveal + 8 wait + 10/20/20
  glow = 80 ticks, prunes missing entities. REVEAL wears the bundled regen skin (map-ordered, group 12,
  threshold 256-step*12, shared `fluxite:totem_regen_reveal` texture, wide model — instantly available, no
  network wait). **client/TotemSkinFetcher** pulls the victim's Mojang skin by UUID off-thread (sessionserver
  profile -> textures property -> SKIN url, slim flag from metadata; legacy 64x32 padded; Steve/Alex fallback)
  and **client/TotemEffectRenderer** (GAME bus) shows it only after the reveal: Pre cancels the player render
  during REVEAL and draws the regen copy; Post draws the player-skin copy fullbright (0xF000F0) with the Quick
  alpha ramp over the normal render. The copy mirrors LivingEntityRenderer exactly (entity scale, yaw via
  rotLerp/wrapDegrees, Y-flip, -1.501 offset, prepareMobModel/setupAnim with shouldSit riding, young=isBaby,
  guarded walk anim) so it sits on the real body at full player size.
* **compat/jade/** (Round #10) `FluxiteEnergyStorageProvider.getGroups` special-cases `FluxiteBatteryBlockEntity`
  → uses `getClusterEnergyStats()` (whole chained-cluster stored/capacity, not the single block);
  `FluxiteJadePlugin` now registers `FluxiteBatteryBlock` (priority 800 + EnergyStorage) so the battery
  shows cluster totals instead of Jade's default per-block reading.
* **Fluxite Blink Strike (DBZ flash-step):** **ability/FluxiteBlinkStrikeAbility.java** + **item/FluxiteBlinkStrikeItem.java**
  (registry `ModItems.FLUXITE_BLINK_STRIKE`, creative tab, `models/item/fluxite_blink_strike.json` →
  `fluxite:item/fluxite_warpunch`). Keybind press 1 = lock onto the looked-at player/mob (32 blocks,
  reuse `MarkedEntityPayload` cone; MarkerRenderHandler now resolves range for this ability too); press 2 =
  teleport 1 block off the target, orbit-lock 1s (20 ticks): each tick place the player at
  `target.position() - forward(yRot)*1.0` so turning orbits them around the target and they always face
  it (rotation is never touched; authoritative move via `ServerPlayer.connection.teleport`). Pressing again
  re-teleports (`teleportsPerLock = 2 + Math.max(-1, powerTier)`: none=1, I=2, II=3, III=4). Attacking during the lock (NeoForge `AttackEntityEvent`
  in ModEvents) knocks the marked target back `2 + powerTier` (on top of vanilla swing damage) and does NOT
  drop the lock - the combo keeps running through all N teleports so you can teleport->hit->teleport->hit.
  Lock drops at >32 blocks / target death / combo spent. Cooldown presses show an action-bar
  `%ss cooldown remaining` message (`fluxite.tooltip.blink_cooldown`, `(readyTick-now+19)/20`).
**60s cooldown** (`COOLDOWN_TICKS=1200`, transient `readyTick`) gates STARTING a new chain; in-chain
   teleports stay usable; shift+press breaks a lock early (never starts the cooldown). Resistor Node fully
   refuses the mark (`powerTier <= resistorTier`). State: **ability/BlinkStrikePlayerState.java**
   (attachment `ModAttachments.BLINK_STRIKE_STATE`). Mark range is the Blink-only constant
   `BASE_MARK_RANGE` (MarkerRenderHandler is blink-only now). Cost BASE 6000 FE per teleport
   (<AbilityContext.tryActivate>).
  Expansion upgrades persist on the module item (see AbilityItemStackHandler above); the Ability Core GUI
  dims expansion slots (AdvancedModularMachineScreen.drawSlotDisabled) when no module sits in the parent
  ability slot.
* **Fluxite Warp bookmark on module item:** **ability/FluxiteWarpAbility.java** writes `WARP_TARGET_DATA`
  on the warp item found via `coreData.items().get(abilitySlotIndex)` (the core-data copy is the single
  source of truth while the menu is closed), not on the core stack; `liveTooltipLines(stats, moduleItem,
  viewer)` reads it from the module item; **client/AbilityCoreScreen** passes the hovered ability stack.

---

## 3. Subsystems & Features

### Dyson sphere (sails) — merged main-tree packages (ex-`railgun.*`) + `FluxiteCommands`
Solar sails shot by railguns paint a Dyson sphere face; dots move (2-at-a-time streaming) after
`/fluxite movescomplete`. `DysonSphereSavedData`/`DysonConfig`/`DysonSphereSavedData` referenced from
`FluxiteCommands` (`gridSize`, `sailsPerPixel`, `MIN/MAX_SUN_SIZE_MULTIPLIER`). Railguns carry a
per-BE `frameMode` flag (Round #24): off = fire sails, on = fire dyson_frames into the owner's own
sail-COMPLETE pixels to fill `frameCount` (validation in `handleShootSail` + `RailgunBlockEntity.tick`,
toggle from the GUI's MODE button via `ToggleRailgunModePacket`).
**Completed dyson frames move ANYWHERE path-reachable (Round #33):** right-click a complete owned
frame in the cube GUI enters move mode; the cube widget flood-fills every pixel reachable through
unoccupied cells (translucent dark-green, same- and cross-face) and a click slides the frame there.
Server validation + client gate are both `CubeGrid.isReachable` (unoccupied = no sails/frames/owner).
The sun renderer no longer outlines the destination; the highlight lives only in the GUI cube.
(Round #36) The client now ANIMATES the cross-face slide: `emitStructureMove` folds the moving cell
across the shared cube edge (`cellQuadUnit`/`movingCellQuad` per-corner lerp), and structure-move
duration is constant 5 s per pixel (`solarMoveTicksPerPixel`, DysonConfig, applied in
`startSailMove` as `(path.length-1)*ticks`), replacing the old eased same-face-only interpolation.

### Energy network
Cable face modes (NEUTRAL/PUSH/PULL + DISABLED); Battery buffers long FE; output 10% of stored/tick across
assigned faces.

### Battery GUI
Per-face side config (DISABLED/NEUTRAL/PUSH/PULL), storage-upgrade slot feeding `BatteryData.items[0]`,
charge slot `[1]`; contents persist on pickup via data component.

---

## 4. Resource Files (highlights)
* **Geo/model:** `assets/fluxite/geo/battery.geo.json` (MUST be all-lowercase - ResourceLocation paths reject uppercase), `animations/item/battery.animation.json`; block/item
  models `fluxite_battery.json` (item = builtin/entity, particle railgun tex); blockstate
  `blockstates/fluxite_battery.json`.
* **Textures:** `textures/block/railgun.png` (battery uses railgun png - no Battery.png), `block/white.png`
  (plate emissive source + FLAT battery charge-bar overlay source), gui/master_machine_sheet.png, item/*.png.
* **Shaders (Round #51 updated):** the custom `rendertype_fluxite_emissive` core shader is DELETED
  (Iris does not render custom core shaders - they go invisible under shader packs). DysonSphereRenderer
  SUN_CUBE + cellFill now use `DefaultVertexFormat.NEW_ENTITY` + the VANILLA
  `RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER` (iris-native); textured vertices carry dummy
  overlay (0,0) / fullbright lightmap (240,240) / normal elements the program ignores.
* **Data:** `data/fluxite/loot_table/blocks/*` (NO loot table for battery - onRemove data-carrying item),
  `data/fluxite/recipe/*` (assembler recipes for upgrades/machines). Round #16 added `fluxite_battery.json`
  (fpf/pcp/fpf: fe_storage_upgrade_t1 + fluxite_plate + fluxite_circuit) and `fluxite_cable.json`
  (single row prp: fluxite_plate + redstone -> 8). Round #17 FIXED the bug that silently dropped the
  capacitor/railgun recipes: `minecraft:crafting_shaped` patterns may only use spaces/known keys - the
  former `-` empty cells invalidated the recipe codec (capacitor.json now " p "/"pbp"/" p ",
  railgun.json "il "/" h "/"ici").
  Added `capacitor_assembling.json` + `railgun_assembling.json` (`fluxite:assembling`, exact-ingredient-count
  match, 5 and 8 inputs respectively) so both machines craft on the table AND in the assembler.
  Round #24 added `dyson_frame_assembling.json` (2 sail + 2 observer + 4 infused plate -> dyson_frame),
  `echo_shard_assembling.json` (2 amethyst + 4 sculk + 2 ender_pearl -> 2 echo_shard) and
  `sculk_catalyst_assembling.json` (3 end_stone + 1 echo_shard + 4 sculk -> sculk_catalyst), plus the
  `dyson_frame` item (`ModItems.DYSON_FRAME`, model `models/item/dyson_frame.json`, texture already present).
  Round #30 added `infused_capacitor.json` (crafting_shaped: " p "/"pcp"/" p ", 4 fluxite_plate_infused around
  a capacitor) + `infused_capacitor_assembling.json` (`fluxite:assembling`), loot
  `infused_capacitor.json` (survives_explosion -> infused_capacitor), geo item model `models/item/infused_capacitor.json`.
* **Lang:** `assets/fluxite/lang/en_us.json` — incl. `block.fluxite.fluxite_battery`,
  `container.fluxite.battery`, `fluxite.tooltip.fe_stored`.
* **(Round #38) generator:** `geo/geo/fluxite_generator.geo.json` (from repo-root
  `generator.geo.json`); `blockstates/fluxite_generator.json` (burning true/false);
  `models/block/fluxite_generator{,_base,_off}.json` (engine_body 0-11, plate 11-12.4,
  piston_tower 12.4-16); `models/item/fluxite_generator.json` (builtin/entity);
  `animations/item/fluxite_generator.animation.json` (empty 1.8.0);
  `data/fluxite/loot_table/blocks/fluxite_generator.json` (self-drop);
  `data/fluxite/recipe/fluxite_generator.json` (iron_ingot / fluxite_plate / fluxite_circuit /
  fluxite_solar_generator).
* **Sound:** `sounds/railgun_shot.ogg`, `sounds/receiver_beam.ogg`, `sounds.json`.

---

## 5. Architecture Notes & Critical Bugs
* **MC version quirk:** `Codec.INT_LIST` and `ByteBufCodecs.INT_ARRAY` do NOT exist in 1.21.1 — use
  `Codec.INT.listOf()` + xmap, or a hand-rolled `StreamCodec` over `FriendlyByteBuf.readVarInt/writeVarInt`.
* **Method homes (javap-verified vs neoforge-21.1.249-merged.jar):** `useWithoutItem` / `useItemOn` are on
  `BlockBehaviour`, not `Block`; `setPlacedBy` is public on `Block`; "sensitive" `getCloneItemStack(...)`
  is a public default on `IBlockExtension`.
* **VertexConsumer:** 6 abstract methods ALL return `VertexConsumer` (fluent) and there is NO `endVertex()`
  (1.21.1). UV-shifting render wrapper implements exactly those 6, returning `this`.
* **Round #11 — texture move:** shared atlas is now `textures/block/fluxiteblock.png` (was railgun.png;
  railgun_glow.png deleted). Charge-bar art moved to row 16 (u16 empty -> u32 full; geo UV [16,16]x[16,3]).
  All glow passes (transformer radiator, capacitor fins*, railgun fins/radiator/radiator2) sample the SAME
  atlas at **V+16** via the shared `UVShiftVertexConsumer(wrapped, uShift, vShift)` in
  `com.fluxite.client.renderer`. Battery uses it for the bar's u-slide. New geo models installed for
  every block (format_version 1.12.0); railgun fins renamed to `radiator`/`radiator2`; assembler model
  lost its `north` plate (Optional-guarded).
* **Round #12 — 4 regressions fixed:** (1) geo item texture was `blockTexture("railgun")` ->
  textures/block/railgun.png (deleted) — ModItems now uses `blockTexture("fluxiteblock")`. (2)
  RailgunModel.HEAD_BONE `railgun_head` -> `railgun head` (new geo's bone name) so the head tracks the
  sun again. (3) Assembler vent-fan restored: `slots` bone (9 grill cubes, pivot 0,8,1) spins
  continuously at 0.05 rad/tick. (4) glow V-shift was `16` (bogus: geckolib UVs to the buffer are
  NORMALIZED 0..1) -> now `0.25f` (= 16px of the 64px atlas) in Transformer/Capacitor/Railgun
  renderers; this restores all radiator/fin glows. Geo `description.texture_width/height` is the
  authoring canvas (capacitor/transformer 16x16, others 64x64); geckolib rescales to the atlas.
* **Round #13 — heat ramp bug + upright fan cubes:** (1) `GlowRamp.update` took dt in game TICKS but
  rates are "per second" — the 2%/s decay/ramp was actually 0.4/s (20x too fast); dt now divided by
  20 so railgun heat decays at a real 2%/s (+5%/shot) and capacitor/transformer glows ramp at a real
  2%/s. (2) `FluxiteAssemblerBlockEntityRenderer.renderCubesOfBone` counter-rotates each `slots` fan
  cube about its own bbox centre (derived from the 6 quads' absolute vertex positions; GeoCube record
  = quads,pivot,rotation,size,inflate,mirror — NO origin accessor) by -getRotZ(), so the 9 grill
  cubes stay upright while the bone orbits CCW. (3) stale `railgun.png`/`railgun_glow.png` Java
  comments swept to `fluxiteblock.png`; no functional texture refs remain (blockstates/railgun.json ->
  `fluxite:block/railgun` is the fallback MODEL FILE).
* **Round #14 (03:17) —** glow art sits 19px down, not 16: `GLOW_V_SHIFT` -> `0.296875f` (19/64)
  in Railgun/Transformer/BaseCapacitor renderers. RailgunScreen colour picker now uses the shared
  nine-slice window chrome (`AdvancedModularMachineScreen.drawNineSlice`, guiTextured blit) and
  renders INSIDE `renderBg` right after `cubeWidget.render(...)`, so its textured panel is the last
  guiTextured quad of the pass = sits on top of the sun cube (the old fill-based popup drawn at the
  end of `render()` was overpainted at buffer flush by the cube's translucent sun blit — gui vs
  guiTextured flush-order issue). Turret screen no longer shows "Network: X / Y FE" + "+Z FE/t"
  lines; `PlayerEnergyClientCache` import removed from RailgunScreen.
* **Round #15 (03:39) —** Railgun menu redesigned so the picker can never hide behind the sun again:
  popup GONE (`renderPicker`/`renderColourSelector`/`openPicker`/`pickerInside`/`pickerOpen` + all
  `PICKER_*`/`CUSTOM_BTN_*`/`COLOUR_LABEL_Y`/`SWATCH_LABEL_X` constants removed); status line is
   right-aligned on the shared title bar (STATUS_Y=9, title text y9); stored/capacity readout OVERLAYS the energy
  bar (centered white w/ shadow); target hint + move-mode line sit under the bar (HINT_Y =
  ENERGY_BAR_Y+12, MOVE_HINT_Y=+11, no more CUBE_TEXT_Y); RGB sliders are inline main-screen content
  below the cube (RGB_X=16, RGB_Y=234, tracks at +18, RGB_TRACK_W=130, SLIDER_H=6, SLIDER_ROW=8, header row "RGB" +
  live `#RRGGBB` + 8px swatch) — track-click in mouseClicked, drag = live preview, release =
  commitPicker; lazy `ensureRgb()` seeds pickerRgb once. `RailgunBlockEntity` capacity
  500_000 -> **40_000**, costPerShot 100_000 -> **2_000**. `FluxiteAssemblerBlockEntityRenderer`
  item loop orbits each slot icon about the baked fan pivot (FAN_PIVOT_X=0.0, FAN_PIVOT_Y=0.5 =
  authoring (0,8)/16) by the `slots` bone's current `getRotZ()` — items now ride the spinning grill.
  Capacitor/transformer radiator alpha bug (REAL BUG): glow branch early-returned after the
  translucent pass so only the emissive layer drew the fins (see-through at partial glow); both now
  always `super.renderRecursively` the solid base pass first then overlay the glow (capacitor `fins`
  / transformer `radiator`).
* **Battery commands requirement:** compileJava across whole `src/main/java` is GREEN (Dyson edits included).

---

## 6. Tracked Files
* `workingmemory.md`, `codeindex.md` (this) at repo root.
* `src/main/java/com/fluxite/block/BatteryFaceMode.java`, `FluxiteBatteryBlock.java`,
  `FluxiteBatteryBlockEntity.java`.
* `src/main/java/com/fluxite/data/BatteryData.java`, `inventory/BatteryItem{Handler,StackHandler}.java`,
  `energy/Battery{EnergyStorage,ItemEnergyStorage}.java`, `menu/BatteryMenu.java`,
  `client/BatteryScreen.java`, `client/SidePopup.java`, `client/model/FluxiteBatteryModel.java`,
  `client/renderer/FluxiteBatteryBlockEntityRenderer.java`, `item/FluxiteBatteryItem.java`.
* Registries: `registry/Mod{Blocks,BlockEntities,Items,Menus,DataComponents,Capabilities,CreativeTabs}.java`,
  `client/ClientSetup.java`.
* (Round #38) generator: `block/Generator{Block,BlockEntity}.java`,
  `energy/GeneratorEnergyStorage.java`, `inventory/GeneratorItemHandler.java`,
  `menu/Generator{Menu,Screen}.java`, `client/model/GeneratorModel.java`.
* ability modules: `data/AbilityModuleData.java`, `item/AbilityModuleItem.java`,
  `inventory/AbilityItemStackHandler.java`, `item/Fluxite{Drone,Warp,BlinkStrike}Item.java`,
  `ability/FluxiteWarpAbility.java`, `client/AbilityCoreScreen.java`.
* (Round #52) Infusion Bridge: `compat/draconicevolution/{DraconicEvolutionCompat,InfusionBridgeBlock,InfusionBridgeBlockEntity}.java`,
  `client/model/InfusionBridgeModel.java` (translucent render type), `client/renderer/InfusionBridgeBlockEntityRenderer.java`
  (overrides rotateBlock: FLOOR→default yaw, WALL→pitch about block centre so the bottom sits flush; getFacing
  override stashes the state),
  `resources/assets/fluxite/geo/infusion_bridge.geo.json` (user's model minus the `hitbox` bone — that bone
  becomes the block's VoxelShape instead), `animations/item/infusion_bridge.animation.json`,
  `models/{block,item}/infusion_bridge.json`, `blockstates/infusion_bridge.json` (8 variants: 4 facing × floor/wall),
  `lang/en_us.json`; `build.gradle` DE + BrandonsCore file deps.
* (Round #53) Post-bridge batch: added `data/fluxite/recipe/infusion_bridge.json` (crafting_shaped `s s`/`pcp`/` s`:
  `draconicevolution:reactor_prt_stab_frame` + `fluxite:fluxite_plate_infused` + `draconicevolution:chaotic_core`
  → `fluxite:infusion_bridge`). `GeneratorBlock.SHAPE` now a `Shapes.or` fit of the geo (slab 0-11, rim 4-12,
  platform 11-12.4, pistons 12.4-16); `SolarGeneratorBlock.SHAPE` = 14×14 slab 0-11 + 4 corner feet 11-12;
  lang `fluxite_solar_generator` block/container renamed "Fluxite Solar Panel". Railgun item fixes:
  `FluxiteGeoBlockItemRenderer` gets `displayBoundsOverride()` (per-item AABB, `geo/railgun.geo.json` →
  extent-16 box centered on the body) so hand/item-frame rendering matches the other block items.
  `ModCreativeTabs.FLUXITE_TAB` icon → `ModItems.CAPACITOR_ITEM`.
* `scripts/fix_modrinth_db.py` (NOT part of the mod build — standalone maintenance tool, added 2026-09-30):
  repairs the Modrinth App database (`%APPDATA%\ModrinthApp\app.db`) when the launcher refuses an
  instance update with "its current content cannot be backed up safely". Flow: refuse to run while
  Modrinth App is running → back up `app.db`/`-wal`/`-shm` to `app.db.bak-<ts>` → analyse the WAL
  standalone (`main_db_pages`, `wal_checksum`, `analyse_wal`: magic/page-size/header checksum, per-frame
  salt + rolling s0/s1 checksum, last-commit page count vs the main file) → all SQLite writes happen on
  a temp copy (`open_working_copy`) and are installed only after `wal_checkpoint(TRUNCATE)` +
  `integrity_check` + `foreign_key_check` pass. Findings: `CONTENT_MISMATCH` (file on disk but recorded
  sha1/size differ — the exact backup failure) and `ABSENT` (tracked but not on disk), plus
  `PROFILE_GONE` (informational only). `--apply` deletes `instance_content_update_checks` →
  `instance_content_locks` → `store_instance_files` → `instance_content_entries` → `instance_files`
  (`untrack`); it never touches files on disk. A WAL that fails validation is **moved aside**
  (`quarantine_wal`), never rewritten to a prefix, because a mismatching commit makes SQLite truncate the
  database to that commit's size (observed: 266 MB → 1 MB). Flags: `--apply`, `--instance`, `--file`,
  `--kinds`, `--size-only`, `--vacuum`, `--force` (testing only), `--restore`. Dry run is the default
  (exit 2), `--apply` exits 0.