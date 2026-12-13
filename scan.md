# Fluxite static scan

Date: 2026-12-12
Method: targeted greps for high-risk patterns per package, then reads of the flagged files. No code was changed. Notes only, for later review.

Severity: **H** = likely bug/crash/dupe, **M** = suspicious or edge-case bug, **L** = cleanup/optimization.

Sections are filled in as each package is scanned.

---

## 1. Entry point, registries, config, command, util

- **L** `FluxiteMod.java:40-60` - all registration is unconditional except Draconic Evolution; Curios and ComputerCraft are guarded later at the capability/init sites, so loading order is fine, but the payload/registry content is not gated by mod presence. Verify each compat class is only resolved behind its `ModList.isLoaded` check (CC registrations look guarded, Curios guarded in `ModCapabilities`).
- **L** `FluxiteMod.java:42-44` - `FMLEnvironment.dist.isClient()` is used instead of `DistExecutor`/`@Mod` dist; correct for the config screen but the anonymous `IConfigScreenFactory` still references client-only `DysonConfigScreenFactory`. Safe because the branch is only taken on the client, but a `@EventBusSubscriber(Dist.CLIENT)` split would make it obvious.
- **L** `FluxiteMod.java:66-74` - `FMLCommonSetupEvent` lambda registers abilities; `AbilityRegistry.register` should be idempotent/overwrite-safe if setup ever re-runs in dev. Minor.
- **L** `config/DysonConfig.java` - bounds are defined as `MIN_*`/`MAX_*` constants and repeated in the `defineInRange` calls; a mismatch would silently widen the accepted range. Centralise a helper.
- **L** `command/*` - not yet read in detail; verify permission level on the dyson/sail admin commands and that coordinates are range-checked before use.

## 2. Data (components, loaders, tiers, saved data)

- **M** `data/MachineContentsData.java:16-25` - the component is a raw `ItemStack.OPTIONAL_CODEC.listOf()` with no list-size or stack-count bound. Any command/NBT-edited machine item can carry an arbitrary number of over-stacked items; placing it pushes them straight into the handler (`loadContents`) with no revalidation. Add a size bound + `count <= maxStackSize` normalisation at load.
- **L** `data/MachineContentsData.java:21-25` - stream codec uses `ByteBufCodecs.list()` (unbounded write) instead of `list(max)`. Client can be sent a huge list from a malicious/broken server component.
- **M** `data/OreYield.java:74-86` - several static caches (`featureIndex`, `biomeFeatures`, `resolved`, `biomeDimension`, `synced`) are process-wide and never keyed by `RegistryAccess`/level. A datapack reload or joining a second world in one client session can serve stale worldgen yield data. There is a `reset`-style path? verify.
- **L** `data/OreYield.java:3-7` - reflection + direct `Files`/`Path` worldgen introspection is fragile across MC updates; failures need to be caught per-feature, not whole-scan (verify current catch scope).

## 3. Block entities & blocks

- **M** `block/FluxiteAssemblerBlock.java:95`, `block/OreAssemblerBlock.java:97`, `block/BaseGeneratorBlock.java:69` - `onRemove` pops the machine item with no `!level.isClientSide` guard. `onRemove` also runs client-side, so breaking/replacing a block can spawn a client-only ghost item entity (the battery already added this guard for exactly that reason at `FluxiteBatteryBlock`).
- **M** `block/FluxiteAssemblerBlock.java:121-127` / `OreAssemblerBlock.java:123-129` / `BaseGeneratorBlock.java:100-105` - `getCloneItemStack` copies contents with no creative check. Pick-block + normal break (or pick-block twice) duplicates a fully loaded machine item; this is the same pattern the battery has.
- **M** `block/FluxiteAssemblerBlockEntity.java:255-267` + `:318-325` - output-room test only checks `output.getCount() < output.getMaxStackSize()`, then `craft()` does `output.grow(result.getCount())`. A recipe result with count >1 can push the output slot above its max stack size (overstacked slot, then extraction/placing oddities).
- **M** `block/FluxiteAssemblerBlock.java:108-117`, `OreAssemblerBlock.java:110-119`, `BaseGeneratorBlock.java:86-96` - placement calls `loadContents` + `setChanged()`, but not a block-entity sync. Newly placed contents may not reach nearby clients until the machine happens to sync (assembler only syncs while running); the model can render empty slots until then.
- **L** `block/FluxiteAssemblerBlockEntity.java:424-428`, `OreAssemblerBlockEntity.java:499-503`, `BaseGeneratorBlockEntity.java:184-188` - `getUpdateTag` serialises the *whole* `ItemStackHandler` + all NBT. Combined with `setChangedAndSync()` running every tick while a machine is active, every tick sends a full 5-12 slot inventory packet (see `:361-364`, `:435-438`, `:124-127`, and the tick paths). Split "render fields" from item NBT and only resend items when a slot actually changes.
- **L** `block/FluxiteAssemblerBlockEntity.java:329-335` - `buildInput()` allocates a `NonNullList` and copies stacks every tick even when the cached recipe is valid. Reuse a scratch list or compare slots directly.
- **L** `block/OreAssemblerBlockEntity.java:240-248` vs `:217-235` - `outputHasRoom` uses the whole input stack count for non-grown inputs, but `produceOne` inserts exactly 1. An input stack >1 makes the machine think the output is full early and stall.
- **L** `block/OreAssemblerBlockEntity.java:428-429` - `invalidateRecipeCache()` is an empty no-op (dead override kept for the shared handler call).
- **L** `block/BaseGeneratorBlockEntity.java:102,116` - per-tick casts of `storedEnergy` to `int` cap single transfers at 2.1G. Correct for the int `IEnergyStorage` API, but generators with longer buffers can never empty faster than that; document or loop if intended.
- **L** `block/FluxiteBatteryBlock.java:98-100` - check ordering: `onRemove` pops a battery before `super.onRemove`; verify it cannot run twice when the block is replaced by the same block (`state.getBlock() != newState.getBlock()` guard already handles that).
- **L** `block/FluxiteAssemblerBlockEntity.java:382` / `OreAssemblerBlockEntity.java:456` - `loadContents` clamps energy to the *current* capacity, so a machine carried with a storage upgrade removed loses FE silently (probably intended, but worth a note).

## 4. Energy

- **M** `energy/BatteryItemEnergyStorage.java:19-23,54-58` - the capability instance keeps the `ItemStack` reference it was created for. It is registered with a factory (`ModCapabilities:134-138`), so normally fresh, but any code that caches the capability per stack and then splits/replaces the stack writes FE into a detached stack (classic lost/duplicated energy). Verify no caller caches it.
- **L** `energy/BatteryItemEnergyStorage.java:70,80` - `Math.min(maxReceive, cap)` mixes int/long, and the returned `(int) Math.min(..., Integer.MAX_VALUE)` can report less than `accepted` when `cap > 2.1G`; callers use the int API anyway, but the long methods should stay internally consistent.
- **L** `energy/BaseEnergyStorage.java:20-28` - both getters silently clamp to `Integer.MAX_VALUE`; any vanilla `IEnergyStorage` consumer sees a fake ceiling. Intentional (long capability exists), but document per implementation.
- **L** `energy/GeneratorEnergyStorage.java` / `OreAssemblerEnergyStorage.java` / `AssemblerEnergyStorage.java` - three near-identical wrappers; check whether one parameterised class would remove the copies.

## 5. Inventory

- **M** `registry/ModCapabilities.java:52-58` - `isAssemblerFaceAccepting` is `be.isConfigurable(side) || be.getSideMode(side) != OFF`. `isConfigurable` is true for every non-front side, so the result is always true there: OFF faces still expose the full handler and accept inserts, contradicting the `NO_ITEMS` comment at `:39-40`. Likely should be `be.getSideMode(side) != OFF` (front already returns OFF).
- **L** `inventory/FixedSizeStackHandler.java:29-34` - after shrinking/growing back with `setSize`, the re-added slots are empty but `onContentsChanged` may fire per resize; fine now, note for any future handler that syncs on load.
- **L** `inventory/AssemblerItemHandler.java:57-64` - `loading` is a plain boolean; re-entrant `deserializeNBT` (nested handler) would clear it early. Not currently nested.
- **L** `inventory/AbilityItemStackHandler.java` - heavy mirroring of expansion modules; verify `setStackInSlot` mirror bookkeeping at `:169-179` cannot desync when a slot is cleared by a hopper.

## 6. Recipe

- **L** `recipe/AssemblingRecipe.java:28-46` - matching rebuilds an `ArrayList` from the ingredient list and does an O(n^2) removal scan for every slot of every recipe per tick while the assembler searches. With 8 inputs and many recipes this is per-tick garbage; a small count-array or sorted-token comparison would avoid the allocations.
- **L** `recipe/AssemblingRecipe.java:24-25,49-51` - `result` is a raw JSON `ItemStack.CODEC`, and `assemble` returns `result.copy()` with whatever count the datapack declared. The block entity already grows the output; a result count >1 combined with the output-room check is the overstack path noted in section 3. Clamp or validate `result.getCount()` on load.
- **L** `recipe/AssemblingRecipe.java:84-90` - ingredients use `ByteBufCodecs.list()` (unbounded); datapack-controlled so low risk, but `list(max)` would match the fixed 8-slot design.
- **M** `recipe/AdvancedDysonModuleRecipe.java:109,124` - the codec and stream codec call `getResultItem(null)`; `ItemStack.CODEC`/`STREAM_CODEC` normally need a `HolderLookup.Provider` for registry-backed components. It works today because the result is a plain stack with no registry components, but any future result component (or a datapack override) can NPE. Pass the real registries where the codec supplies them, or document the constraint.
- **L** `recipe/AdvancedDysonModuleRecipe.java:62-72` - the scan trusts `stack.is(DYSON_LASER_CONTROL_MODULE)` and only copies the first match; the fixed pattern guarantees one module, so fine, but the `break` after a null-data match would stop before a later module. Reorder to only break once data is copied.
- **L** `recipe/AdvancedDysonModuleRecipe.java:118-131` - hand-written stream codec duplicates the JSON field order; keep the two in sync when fields change (no compile-time guard).

## 7. Menus

- **L** `menu/BatteryMenu.java:159` - held-item `stillValid` only checks `!batteryStack.isEmpty()`; switching hands/dropping the stack keeps the menu open. Also the captured `batteryStack` can go stale if the player swaps the item.
- **L** `menu/BatteryMenu.java:118-124` - indexes `faces()[directionIndex]`; guard/clamp against a short/legacy `BatteryData.faces()` array before writing.
- **L** `menu/FluxiteAssemblerMenu.java:90-98` - `clickMenuButton` accepts any id whose `%100` is 0-5, including unrelated button ids from other UI; range-check against `BUTTON_SIDE_MODE_BASE`/`+100` explicitly.
- **L** `menu/*Menu.java` - five near-identical `quickMoveStack` bodies (`FluxiteAssemblerMenu:100-131`, `BatteryMenu:130-152`, `BaseGeneratorMenu:60-82`, `OreAssemblerMenu:84`, `AbilityCoreMenu:71`). A shared helper would cut drift risk.

## 8. Network

- **M** `network/ServerPayloadHandler.java:497,512,525` - heater + fluxmeter range checks use `distSqr > 64` (8 blocks) while every other handler uses `MAX_INTERACT_DIST_SQR` (64 blocks). It matches vanilla `stillValid` range, so likely intentional, but it is inconsistent and easy to misread as a typo.
- **M** `network/ServerPayloadHandler.java:285-289,320-324,366-370,385-389,421-425` - ownership is claimed on the server (`owner = player.uuid`) but several handlers never `setChanged()`/sync the BE after claiming (`handleShootSail`, `handleReceiverBeamColour`). A claimed-but-unsaved receiver/railgun can revert to unowned on reload, and clients cannot see the new owner until another sync. (`handleSetMainReceiver` does save/sync.)
- **M** `network/ServerPayloadHandler.java:207-226` - `handleSetModuleMode` loops both hands and edits the first core whose `items` list contains a module in that row; if a player holds two cores (offhand), the packet can toggle the wrong one. It also trusts the row index against list size but not that the module belongs to the requested core.
- **L** `network/ServerPayloadHandler.java:18-22` - `AbilityCoreData` imported three times; several imports are unused. Cleanup only.
- **L** `network/ServerPayloadHandler.java:104-110` - `powerUpgrades` comes from `abilityContext.powerItemCount()`; verify that count is server-derived from the core's slots and not from a client-synced field (comments say it is server-derived).
- **L** `network/ModNetworking.java:53-63` - the `supplier` indirection is correct (keeps client classes lazy on dedicated servers); keep it, and consider a comment so it is not "simplified" later.
- **L** `network/ModNetworking.java:129-188` - every `playToClient` passes a fresh lambda; fine. The packet registry version `"1"` means any payload change needs a version bump or old clients desync on join.
- **L** `network/ServerPayloadHandler.java:459-468` - `resolveName` can hit the profile cache for many owners per sync; already grouped per broadcast, but a large sphere still resolves thousands of UUIDs on first sync. Cache names in `PlayerNetworkData`.

## 9. Items

- **M** `item/UpgradeTooltipHelper.java:3-18` - a class in the always-loaded `com.fluxite.item` package imports `net.minecraft.client.Minecraft` and `com.fluxite.client.FluxiteAssemblerScreen`, and is called from `Item.appendHoverText` (`StorageUpgradeItem:22`, `SpeedUpgradeItem:21`, `EfficiencyUpgradeItem:21`). Any server-side tooltip/component request resolves the client classes and can throw `NoClassDefFoundError` on a dedicated server. Move the helper to `client/` or gate it behind `DistExecutor`.
- **L** `item/FluxiteGeoBlockItem.java:3-5,128-140` - client renderer types referenced from a common item class. The anonymous provider is only instantiated client-side, so it is probably safe, but it is the same class-loading hazard as above; keep the renderer construction in a client-only holder.
- **L** `item/FluxiteBatteryItem.java:71` - hardcoded English `"Shift-right-click to open the battery"` (and `FluxiteGeoBlockItem:82-89` tooltips) instead of translation keys. Also "reciever" typo at `FluxiteGeoBlockItem:89`.
- **L** `item/FluxiteBatteryItem.java:48-50` - `use()` writes `BATTERY_DATA` to the client-side stack before the side check; harmless today but an unnecessary client mutation.
- **L** `item/FluxiteBatteryItem.java:90-95` - `getBarColor` uses a fixed 3-entry tier table; a future tier >3 falls back to white silently.
- **L** `item/FluxiteGeoBlockItem.java:79-91` - `appendHoverText` does an `instanceof` chain on block classes and duplicates capacity strings; consider a per-block tooltip hook to keep it in sync.

## 10. Entity & events

- **M** `ability/OrbitalLaserServerShots.java:96,118-125` - `ACTIVE` is keyed by `BlockPos` only, not by dimension. Firing a laser at the same coordinates in the Nether and the Overworld makes the second shot `retire()` the first dimension's shot (its light column/crack overlay are cleared from the wrong level). Key on `(ResourceKey<Level>, BlockPos)`.
- **M** `ability/OrbitalLaserServerShots.java:143-155` - `tick()` dereferences `shot.level` before the expiry check; `retire` guards `level == null` but the loop itself does not. If `clearAll` ever clears the level reference (or a shot is added with null), this NPEs on the next server tick. Defensive null check.
- **M** `entity/DroneEntity.java:257-262` - both save methods are empty while `lifeTicks`, `fireCooldown`, `side` and `damageMultiplier` live only in fields. A chunk unload/reload resets `lifeTicks` to 0, so a drone can outlive its 5-second `LIFE_TICKS` indefinitely (and reload with default side/damage). Either make it truly non-persistent (`setNoSave`-style) or save the counters.
- **L** `entity/DroneEntity.java:142-147` - every fire cycle does a `getEntitiesOfClass` box scan per drone (two drones per activation). With `fireCooldown = 5` when idle, two players' drones scan ~8 times/second each. Throttle idle scans or share one scan per owner tick.
- **L** `entity/DroneEntity.java:175-185` - `fireAt` damages any living entity in range, including the owner's pets, other players, and creative-mode players (only spectators are filtered); no team/friendly check. Likely intended PvP behaviour, but note it.
- **L** `event/ModEvents.java:48-62` - every server player tick calls `AbilitySlotResolver.findAbilityCore` (inventory + Curios scan) and `resolve` for 4 slots even when no ability is equipped; cache the resolved core per tick or skip when the core item is absent.
- **L** `event/ModEvents.java:68-94` - totem cooldown is a transient attachment; it is not persisted, so relogging resets the 2-minute cooldown. Confirm that is acceptable for an anti-death item.
- **L** `event/RailgunServerEvents.java:31-41` - `PlayerLoggedInEvent` logs an info line with the ore-price count for every join; noisy on a busy server. Demote to debug.
- **L** `event/RailgunServerEvents.java:44-84` - the overworld-only guard means a dyson sphere is never ticked when the overworld is unloaded but another dimension is loaded (rare with keep-spawn-loaded, but possible with custom server settings). Document/verify.
- **L** `event/RailgunServerEvents.java:60-73` - both the per-owner sync and the global sync can fire on the same tick (6000 is a multiple of 20), sending the same grid twice to owners. `synced` prevents the clear from running twice but not the duplicate packet; skip the per-owner send when the global one runs.

## 11. Abilities

- **M** `ability/FluxiteBlinkStrikeAbility.java:127-136` - `teleportBeside` sends the player to `target.position()` offset horizontally with the target's exact Y, with no ground/collision check. Teleporting beside a target standing in a wall or over a void can put the player inside blocks or in free-fall; vanilla `teleportTo` does not resolve collisions. Clamp to a safe Y / check `noCollision`.
- **L** `ability/FluxiteBlinkStrikeAbility.java:165-168` - `sendLockUpdate` sends to the player only; the client overlay for the marked entity apparently relies on that. Fine, but the marked entity id is not validated alive on the client before rendering - verify `ClientMarkerState` handles a dead/removed id.
- **L** `ability/FluxiteWarpAbility.java:115-118` - cross-dimension warp uses `ServerPlayer#teleportTo(ServerLevel, ...)`; confirm it also resets fall distance and dismounts, and that the destination chunk is force-loaded before arrival (otherwise the player can arrive before the chunk and briefly fall through/void).
- **L** `ability/FluxiteDroneAbility.java:14-22` - `baseDamage()` casts a `float` constant to `int`; the real damage is `BASE_DAMAGE * damageMultiplier` in `DroneEntity`. Two sources of truth for "damage" - keep the tooltip derived from the same constant.
- **L** `ability/FluxiteDroneAbility.java:34-42` - repeatedly activating stacks drones with no cap; each costs FE but the entity count (and their per-tick scans) is unbounded. Consider a per-player drone cap.
- **L** `ability/*` - several abilities build tooltip `Component`s and `String.format` on every `appendHoverText` frame; cache per power tier if profiling shows it in the item tooltip hot path.

## 12. Client (screens, models, renderers, utils)

- **M** `client/TotemSkinFetcher.java:85-93` - `evictIfNeeded` closes every `DynamicTexture` but never unregisters it from the texture manager, and never closes the `NativeImage`s in `IMAGES`. Each eviction leaks texture-map entries and native image memory. Close the images and unregister/close textures via the client thread.
- **M** `client/TotemSkinFetcher.java:64-74` - a `newCachedThreadPool` executor drives both the blocking `HttpClient.send` calls and the futures. Many distinct totem victims at once create an unbounded number of download threads (each up to 20s of two requests). Use a bounded pool + queue, and dedupe in-flight UUIDs (the current `ENTRIES.containsKey` only marks requested, so re-request after eviction can refetch while the first download is still in flight).
- **M** `client/SunBeamClientState.java:42-78` - both maps are keyed by `BlockPos` only and `clear()` is documented as firing on entering a non-overworld dimension. Verify it also fires on the return trip (nether→overworld), otherwise Nether beams render at overworld coordinates. Keying on `(dimension, pos)` would make the clear unnecessary.
- **M** `client/SunBeamClientState.java:59-65` - `railgunShots()`/`receiverBeams()` return the live mutable maps. Any render handler that removes entries while another iterates risks `ConcurrentModificationException`; return an unmodifiable view or prune through a method.
- **L** `client/TotemSkinFetcher.java:169-180` - `getGlowTexture` loads/registers a texture synchronously on first call (called from the render path). If the bundled image is missing or the texture manager is busy, this stalls a frame; `pumpMainThreadWork` already exists, so route the glow fallback through it.
- **L** `client/TotemSkinFetcher.java:36` - cache is "never released (bounded by distinct players seen)"; the 256 eviction is all-or-nothing (clears every entry), which causes every visible totem to re-download/re-bake at once. Evict oldest instead.
- **L** `client/SunBeamRenderHandler.java:1-366` - renders both railgun shots and receiver beams every frame from static maps; verify the shot maps are pruned by time or a stale shot from a previously visited dimension keeps a beam alive forever after `clear()` is missed.
- **L** `client/AbilityCoreScreen.java:351` - tooltip/capacity lines are rebuilt per frame (`orbitalLaserCapacityLines`); cache by tier if the screen is hot.
- **L** `client/DysonSphereClientCache.java:53-162` - exposes mutable `List`/`Set` views of cached structure data; same iteration/modification risk as `SunBeamClientState`, and the caches are keyed globally (no dimension), so a sphere state can survive a world switch. Verify they are rebuilt from the login sync.
- **L** `client/renderer/*` - many renderers import `RailgunBlockEntity`/`ReceiverBlockEntity` directly while rendering; correct on the client, but confirm none of these classes are referenced from a common package (see section 9 class-loading hazard).

## 13. Compat (CC, Curios, DE, Jade, JEI)

- **M** `compat/ChunkProtectionCompat.java:91` - the per-operation cache key is `ChunkPos.asLong(...) * 31L + level.dimension().hashCode()`. A `hashCode()` collision between dimensions (or the multiply colliding) merges two chunks' verdicts, so a protected claim in one dimension can block/allowed an unrelated chunk. Use a composite `(dimension ResourceKey, ChunkPos)` record key.
- **L** `compat/ChunkProtectionCompat.java:80-98` - `Cache` keys on chunk+dimension but not on `firer`. Safe only because the doc says one cache per blast/pass; verify every caller (orbital laser beam vs blast) builds its own cache per firing player, otherwise a second player reusing a cache inherits the first player's membership result.
- **L** `compat/ChunkProtectionCompat.java:55,129-131` - `resolved`/`present`/the `Method` fields are mutable statics with no synchronisation; if a beam iterates chunks off-thread this can race the first resolve. Resolve on the server thread or make the fields `volatile`/eager-at-construction.
- **L** `compat/ChunkProtectionCompat.java:30-33,122-124,157-160` - failure intentionally allows the edit. Document this in the config/lang so server owners know FTB-API drift disables protection rather than blocking the laser.
- **L** `compat/curios/FluxiteCuriosCompat.java:28-32` - the `ICurio` lambda captures the stack passed at capability creation. If Curios hands the same capability a replaced stack later, `curio`/rendering reads the stale instance. Standard for a stateless curio but worth noting if energy/NBT is read from it.
- **L** `compat/computercraft/ComputerCraftCompat.java:22-62` - a fresh peripheral object is created per capability query; CC caches peripherals per computer, so this is fine, but each peripheral holds a BE reference - ensure a detached peripheral after the BE is removed cannot mutate a stale BE (verify `getBlockEntity`/validity checks in each `*Peripheral`).
- **L** `compat/jei/*` - JEI categories build fake stacks/recipe wrappers; verify no `Level`/`RegistryAccess` is captured in a static and that the assembler category clamps `energy_cost`/`processing_ticks` display to sane ranges.
- **L** `compat/jade/*` - energy bar reads `IEnergyStorage` each overlay frame; cache the long value from the BE rather than converting per frame if profiling shows cost.
- **L** `compat/draconicevolution/InfusionBridgeBlockEntity.java` - the only class compiled directly against DE (guarded at init in `FluxiteMod:57`); verify every DE type reference is inside this package and never leaks into a common registry class.

## 14. Resources (lang, loot tables, models, recipes, tags)

- **L** `data/fluxite/recipe/laser_drill_ore/fluxite_ore.json:1-33` - the Industrial Foregoing compat recipe is correctly gated with `neoforge:mod_loaded`, and the output uses the new `c:ores/fluxite` item tag. Depth `-64..24` and weight 4 are plausible; confirm the tag resolves to both stone and deepslate ore variants.
- **L** `data/c/tags/item/ores/fluxite.json` - only the item tag exists; the block-side `c:ores` tag (`data/c/tags/block/ores.json`) should include both fluxite ores if other mods scan block tags for ore processing. Verify.
- **M** `data/fluxite/loot_table/blocks/` - there is no loot table for the assembler, ore assembler, solar generator or battery (they drop via `onRemove`). Any non-player removal path (explosion, `/setblock`, piston, world edit) that skips `onRemove` deletes the stored contents. Normal breaking is covered, but note the gap for explosion-resistant/quest-block placement.
- **L** `assets/minecraft/textures/environment/sun.png` - this overrides the vanilla sun texture for every world (not just dyson renders). Intentional? If not, move it to a namespaced texture and draw your own sun layer.
- **L** `assets/fluxite/lang/en_us.json` - 144 keys defined, 53 `translatable(...)` keys referenced in code (all resolve; the one apparent miss is built dynamically from `fluxite.fluxmeter.mode.` + key). Still, `FluxiteBatteryItem`/`FluxiteGeoBlockItem` hardcode English strings in Java (section 9) that bypass this file.
- **L** `assets/fluxite/models/item/*` - item models exist for every registered item seen in `ModItems`; no obvious orphan. The 16 recolored lamp models/blockstates are duplicated per colour; a single tinted model would cut ~30 files.
- **L** `recipes/*_assembling.json` - `energy_cost`/`processing_ticks` are optional and default to the BE constants; verify the assembler's recipe search does not treat two otherwise-identical recipes (different cost only) as ambiguous.

## 15. Build / metadata

- **M** `src/main/resources/META-INF/neoforge.mods.toml:3` vs `gradle.properties:33` - the jar metadata says `license = "MIT"` while the Gradle property says `All Rights Reserved`. Pick one; the toml wins at runtime.
- **M** `neoforge.mods.toml:7` vs `gradle.properties:35` - runtime mod version is `0.46.27` but the artifact version is `1.0.0`. This is the known working arrangement, but the two must be bumped together per release; a script or a single source of truth would prevent drift.
- **L** `gradle.properties:1-6` - `org.gradle.jvmargs=-Xmx1G` is low for a NeoForge/MDG build; a clean build may rely on the daemon's existing memory. Consider 2-3G if CI builds ever fail with OOM.
- **L** `neoforge.mods.toml:42-75` - optional deps (JEI/Curios/Jade/CC) are declared `side = "BOTH"` with `ordering = "AFTER"`; correct, but the version ranges are exact-minimums that will silently reject newer majors. Confirm that is intended.
- **L** `neoforge.mods.toml:14-26` - credits/description are fine; the "mostly done with opencode" line is harmless but consider a neutral credit for public releases.
