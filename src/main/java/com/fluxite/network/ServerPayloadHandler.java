package com.fluxite.network;

import com.fluxite.ability.Ability;
import com.fluxite.ability.AbilitySlotResolver;
import net.minecraft.world.InteractionHand;
import com.fluxite.item.AbilityModuleItem;
import com.fluxite.item.AdvancedDysonModuleItem;
import com.fluxite.inventory.AbilityItemStackHandler;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.ability.OrbitalLaserFailure;
import com.fluxite.ability.OrbitalLaserServerShots;
import com.fluxite.block.DysonTerminalBlockEntity;
import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.block.HeaterBlockEntity;
import com.fluxite.block.FluxmeterBlockEntity;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.PlayerNetworkData;
import com.fluxite.data.RailgunMode;
import com.fluxite.data.SpherePixel;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class ServerPayloadHandler {

    /** Max distance (in blocks, squared) a player can be from a railgun and still
     *  have their target-select packet honored - just a sanity/anti-cheat check,
     *  not a gameplay range limit. */
    private static final double MAX_INTERACT_DIST_SQR = 64.0 * 64.0;

    /** Range check for the orbital laser, squared. The client aims with Entity#pick at
     *  ClientOrbitalLaserInput.TARGET_RANGE (64 blocks), which can land on a block whose centre
     *  sits a little past that along a diagonal, so this allows a few blocks of headroom rather
     *  than rejecting legitimate shots right at the limit. */
    private static final double MAX_ORBITAL_TARGET_DIST_SQR = 68.0 * 68.0;

    /** Handles the confirmed orbital-laser shot. Every rejection path replies with a reason so the
     *  keypress explains itself - the client's highlight is cosmetic, so without this a refusal is
     *  indistinguishable from aiming at nothing or having no module slotted. Nothing is charged
     *  or broadcast until every check has passed.
     *
     *  <p>The target and the beam width are both re-derived here rather than trusted from the
     *  client: the block has to still be loaded and in range of the firer, and the power-upgrade
     *  count comes from the server's own view of the core. */
    public static void handleOrbitalLaserFire(OrbitalLaserFirePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;

            ServerLevel level = player.serverLevel();
            BlockPos pos = payload.pos();

            var module = OrbitalLaserAbility.resolveSlotted(player);
            if (module.isEmpty()) {
                fail(player, OrbitalLaserFailure.NOT_SLOTTED);
                return;
            }
            if (!level.isLoaded(pos)
                    || player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_ORBITAL_TARGET_DIST_SQR) {
                fail(player, OrbitalLaserFailure.OUT_OF_RANGE);
                return;
            }
            // The beams come from the sun, so it normally only fires inside the daylight window of
            // the overworld. The client blocks aiming outside it too, but the server decides.
            //
            // The advanced module is the exception: rather than refusing, it buys a sky portal and
            // fires down from there, which is charged for below. Everything else about the shot is
            // unchanged - same width, same hold, same destruction rules - the portal only replaces
            // where the beam comes from.
            boolean sunAvailable = OrbitalLaserAbility.sunAvailable(level);
            // Read off the real slotted module, the same way the destruction flag below is - never
            // from anything the client sent.
            int abilityIndex = module.get().context().abilitySlotIndex() - UpgradeTiers.ABILITY_SLOT_START;
            boolean advanced = AbilitySlotResolver.moduleStack(player, abilityIndex)
                    .map(AdvancedDysonModuleItem::isAdvanced)
                    .orElse(false);
            if (!sunAvailable && !advanced) {
                fail(player, OrbitalLaserFailure.SUN_TOO_LOW);
                return;
            }
            // True when this shot must come from the conjured portal rather than the sun.
            boolean portalShot = !sunAvailable;

            Ability.AbilityContext abilityContext = module.get().context();
            int powerUpgrades = abilityContext.powerItemCount();
            // One draw, out of the laser-pixel focus bank: 8 MFE x 1.23 per power upgrade, plus
            // the portal surcharge when the sun cannot be used. The Fluxite Core pays nothing.
            long cost = OrbitalLaserAbility.laserCost(powerUpgrades)
                    + (portalShot ? AdvancedDysonModuleItem.PORTAL_EXTRA_FOCUS_COST : 0L);

            // The module needs a completed focus to draw from at all, a max laser energy pool big
            // enough for what this many upgrades has scaled the shot to, and the focus itself
            // banked with enough charge to pay it.
            DysonSphereSavedData data = DysonSphereSavedData.get(level);
            if (data.laserPixelCount(player.getUUID()) <= 0) {
                fail(player, OrbitalLaserFailure.NO_LASER_PIXEL);
                return;
            }
            if (data.focusCapacity(player.getUUID()) < cost) {
                fail(player, OrbitalLaserFailure.LASER_POOL_TOO_SMALL);
                return;
            }

            // 30s between shots. Checked before anything is spent, and before the charge check
            // so a player who just fired is told they are waiting rather than told they are poor.
            long now = level.getGameTime();
            int cooldownTicks = data.laserCooldownRemaining(player.getUUID(), now);
            if (cooldownTicks > 0) {
                // Rounded UP, so a moment that rounds to 0 never reports "0s left" and invites
                // another press that will be refused for the same reason.
                int seconds = Math.max(1, (int) Math.ceil(cooldownTicks / 20.0));
                fail(player, OrbitalLaserFailure.RECHARGING, seconds);
                return;
            }

            // The beam is paid for out of the lens focuses, which refill from the orbital network
            // at a fixed rate. The network itself is never drawn on directly, which is what stops
            // a beam going out and being immediately followed by another: the shot has to have
            // been banked while the module was sitting on its cooldown.
            if (!data.canDrawFocus(player.getUUID(), cost)) {
                fail(player, OrbitalLaserFailure.FOCUS_EMPTY);
                return;
            }

            PlayerNetworkData network = data.players.get(player.getUUID());
            if (network == null) {
                fail(player, OrbitalLaserFailure.NOT_ENOUGH_ENERGY);
                return;
            }
            // Focus draw confirmed; take it and start the cooldown.
            data.drawFocus(player.getUUID(), cost);
            data.markLaserFired(player.getUUID(), now);
            data.setDirty();

            // The watching clients colour the beam from the firer's network colour, so resolve it
            // server-side the same way the receiver beam does (DysonSphereClientCache is
            // client-only and has no place here).
            int color = network.color;

            // Destruction needs BOTH the module's own stored mode AND the server's permission; otherwise
            // the beam only damages entities. Both halves are read server-side: the module flag off
            // the real held core, never from the client. Trusting a client-sent flag drifted - the
            // button paints optimistically on click, so the client could read "damage only" while
            // the module the server held still said destruction, and the shot dug through terrain
            // the player had switched off. Reading it here also means a tampered client cannot ask
            // for destruction on a server that forbids it.
            boolean moduleWantsDestruction = AbilitySlotResolver.moduleStack(player, abilityIndex)
                    .map(AbilityModuleItem::destructionMode)
                    .orElse(false);
            boolean destruction = moduleWantsDestruction && DysonConfig.laserDestruction();

            // Record it server-side so the beam actually hurts what stands in it, and only now that every
            // gate has passed and both draws have been taken.
            OrbitalLaserServerShots.add(level, pos, player.getUUID(),
                    OrbitalLaserAbility.maxWidth(powerUpgrades),
                    OrbitalLaserAbility.holdTicks(powerUpgrades),
                    OrbitalLaserAbility.damagePerPulse(
                            OrbitalLaserAbility.powerTierTotal(player, module.get().context().abilitySlotIndex())),
                    destruction, portalShot);

            // Same broadcast the railgun fire effect uses: everyone already viewing the target's
            // chunk sees the shot, without the block itself needing a block entity.
            PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(pos),
                    new OrbitalLaserShotPayload(pos, color, OrbitalLaserAbility.maxWidth(powerUpgrades),
                            OrbitalLaserAbility.holdTicks(powerUpgrades), portalShot));
        });
    }

    /** Tells one player why their shot was refused. Action bar, so it reads the same as the
     *  "Targeting orbital laser" notice rather than spamming the chat. */
    /** C2S: a module's own fire mode was toggled in the Ability Core screen.
     *
     *  <p>Applied to the real held core, not the client's copy of it. The core screen is a client
     *  GUI over a menu whose {@code coreStack} is {@code player.getItemInHand(hand)} on <em>both</em>
     *  sides, so mutating the client copy only ever moved the server's item on screen.
     *
     *  <p>Written back through {@code setStackInSlot} rather than setting the component directly:
     *  that raises {@code onContentsChanged}, which is what persists the core's data and re-syncs
     *  the slot, and it stops the module->core upgrade sync from later rebuilding the component
     *  without the new flag and quietly reverting it. */
    public static void handleSetModuleMode(SetModuleModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            int row = payload.abilitySlotIndex();
            if (row < 0 || row >= UpgradeTiers.ABILITY_SLOT_COUNT) return;

            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack core = player.getItemInHand(hand);
                if (core.isEmpty()) continue;

                // Edited inside the core's own saved data rather than through the inventory handler.
                // Going through setStackInSlot looks correct but raises onContentsChanged, which the
                // menu sees as the ability slot changing contents - the held core flashes its equip
                // animation at the player every time the button is pressed.
                AbilityCoreData data = core.getOrDefault(ModDataComponents.ABILITY_CORE_DATA.get(),
                        AbilityCoreData.empty());
                java.util.List<ItemStack> items = new java.util.ArrayList<>(data.items());
                int slot = UpgradeTiers.ABILITY_SLOT_START + row;
                if (slot >= items.size()) continue;
                ItemStack module = items.get(slot);
                if (module.isEmpty() || !(module.getItem() instanceof AbilityModuleItem)) continue;

                AbilityModuleItem.setDestructionMode(module, payload.destructionMode());
                core.set(ModDataComponents.ABILITY_CORE_DATA.get(), data.withItems(items));
                return;
            }
        });
    }

    private static void fail(ServerPlayer player, OrbitalLaserFailure reason) {
        fail(player, reason, 0);
    }

    /** Rejection with a number to show - currently only the recharge cooldown, which reports the
     *  seconds actually left rather than repeating the fixed 30. */
    private static void fail(ServerPlayer player, OrbitalLaserFailure reason, int value) {
        PacketDistributor.sendToPlayer(player, new OrbitalLaserFailPayload(reason, value));
    }

    public static void handleUpdatePlayerColor(UpdatePlayerColorPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                DysonSphereSavedData data = DysonSphereSavedData.get(player.serverLevel());
                data.setPlayerColor(player.getUUID(), payload.color());
            }
        });
    }

    public static void handleDysonEditToggle(DysonEditTogglePacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!player.hasPermissions(2)) return;
            int face = payload.face();
            int pixel = payload.pixel();
            if (face < 0 || face >= 6) return;
            ServerLevel level = player.serverLevel();
            DysonSphereSavedData data = DysonSphereSavedData.get(level);
            if (pixel < 0 || pixel >= data.gridSize * data.gridSize) return;
            data.togglePixel(face, pixel, player.getUUID());
        });
    }

    /** Handles a pixel click from the Railgun GUI's cube. This only claims/targets the pixel -
     *  it does NOT shoot: firing happens on the railgun's own tick (RailgunBlockEntity.tick)
     *  while it is charged, loaded and has line of sight.
     *
     *  Enforces "one pixel per player until it's completed" - a player with an unfinished target
     *  elsewhere is rejected until it's done - and likewise rejects a pixel someone else is
     *  already actively working. */
    public static void handleShootSail(ShootSailPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            int face = payload.face();
            int pixelIdx = payload.pixel();
            if (face < 0 || face >= 6) return;

            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof RailgunBlockEntity railgun)) return;
            if (railgun.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;

            // Bound to whoever owns it (placed them, or first opened its menu), so an owned
            // railgun can't be redirected out from under them. Keep the null-owner fallback in
            // case some other path reaches here without the menu open having claimed it first.
            if (railgun.owner == null) {
                railgun.owner = player.getUUID();
            } else if (!railgun.owner.equals(player.getUUID())) {
                return;
            }

            // Targeting rules live in RailgunBlockEntity.tryTargetPixel so the GUI and the
            // CC:Tweaked peripheral enforce exactly the same thing.
            RailgunBlockEntity.tryTargetPixel(level, railgun, player.getUUID(), face, pixelIdx);
        });
    }

    /** Pixel selection from the Dyson Terminal's cube. kind: 0=sail, 1=frame, 2=laser.
     *  Three independent targets (matches PlayerNetworkData sail/frame/laser target pairs). */
    public static void handleTargetTerminalPixel(TargetTerminalPixelPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof DysonTerminalBlockEntity terminal)) return;
            if (terminal.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;
            if (terminal.owner == null) {
                terminal.owner = player.getUUID();
                terminal.setChanged();
                terminal.syncToClients();
            } else if (!terminal.owner.equals(player.getUUID())) {
                player.displayClientMessage(Component.literal("Only the terminal owner can select pixels"), true);
                return;
            }

            int face = payload.face();
            int pixelIdx = payload.pixel();
            int kind = payload.kind();
            DysonSphereSavedData data = DysonSphereSavedData.get(level);
            if (face < 0 || face >= 6 || pixelIdx < 0 || pixelIdx >= data.grid[face].length) return;
            if (data.isPixelLockedByMove(face, pixelIdx)) return;
            SpherePixel pixel = data.grid[face][pixelIdx];
            PlayerNetworkData pData = data.playerData(player.getUUID());

            if (kind == 0) { // sail
                if (pData.hasActiveTarget()) {
                    SpherePixel current = data.grid[pData.targetFace][pData.targetPixel];
                    boolean finished = current.sailCount >= DysonConfig.sailsPerPixel();
                    if (finished) pData.clearTarget();
                    else {
                        PacketDistributor.sendToPlayer(player, new TerminalTargetRejectedPacket(kind));
                        return;
                    }
                }
                if (pixel.owner != null && !pixel.owner.equals(player.getUUID()) && pixel.sailCount > 0) return;
                if (pixel.sailCount >= DysonConfig.sailsPerPixel()) return;
                pData.targetFace = face;
                pData.targetPixel = pixelIdx;
                if (pixel.owner == null) pixel.owner = player.getUUID();
                terminal.sailTargetFace = face;
                terminal.sailTargetPixel = pixelIdx;
            } else if (kind == 1) { // frame (needs own sail-complete pixel)
                if (pData.hasFrameTarget()) {
                    SpherePixel cur = data.grid[pData.frameTargetFace][pData.frameTargetPixel];
                    boolean done = cur.frameCount >= DysonConfig.framesPerPixel();
                    if (done) pData.clearFrameTarget();
                    else {
                        PacketDistributor.sendToPlayer(player, new TerminalTargetRejectedPacket(kind));
                        return;
                    }
                }
                if (pixel.owner == null || !pixel.owner.equals(player.getUUID())) return;
                if (pixel.sailCount < DysonConfig.sailsPerPixel() || pixel.frameCount >= DysonConfig.framesPerPixel()) return;
                pData.frameTargetFace = face;
                pData.frameTargetPixel = pixelIdx;
                terminal.frameTargetFace = face;
                terminal.frameTargetPixel = pixelIdx;
            } else if (kind == 2) { // laser (needs own fully framed pixel)
                if (pData.hasLaserTarget()) {
                    SpherePixel cur = data.grid[pData.laserTargetFace][pData.laserTargetPixel];
                    if (cur.isLaserComplete()) pData.clearLaserTarget();
                    else {
                        PacketDistributor.sendToPlayer(player, new TerminalTargetRejectedPacket(kind));
                        return;
                    }
                }
                if (pixel.owner == null || !pixel.owner.equals(player.getUUID())) return;
                if (!RailgunBlockEntity.canTakeLaserModule(pixel)) return;
                pData.laserTargetFace = face;
                pData.laserTargetPixel = pixelIdx;
                terminal.laserTargetFace = face;
                terminal.laserTargetPixel = pixelIdx;
            } else {
                return;
            }
            terminal.setChanged();
            terminal.syncToClients();
            data.setDirty();
        });
    }

    public static void handleToggleTerminalAccess(ToggleTerminalAccessPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof DysonTerminalBlockEntity terminal)) return;
            if (terminal.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;
            if (terminal.owner == null) {
                terminal.owner = player.getUUID();
                terminal.setChanged();
            }
            if (!terminal.owner.equals(player.getUUID())) {
                player.displayClientMessage(Component.literal("Only the terminal owner can change access"), true);
                return;
            }
            terminal.publicAccess = !terminal.publicAccess;
            terminal.setChanged();
            terminal.syncToClients();
        });
    }

    public static void handleToggleTerminalHologram(ToggleTerminalHologramPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof DysonTerminalBlockEntity terminal)) return;
            if (terminal.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;
            if (terminal.owner == null) {
                terminal.owner = player.getUUID();
                terminal.setChanged();
            }
            if (!terminal.owner.equals(player.getUUID())) {
                player.displayClientMessage(Component.literal("Only the terminal owner can toggle the hologram"), true);
                return;
            }
            terminal.hologram = !terminal.hologram;
            terminal.setChanged();
            terminal.syncToClients();
            net.minecraft.core.BlockPos lightPos = payload.pos().above();
            net.minecraft.world.level.block.state.BlockState above = level.getBlockState(lightPos);
            if (terminal.hologram) {
                if (above.isAir()) {
                    level.setBlock(lightPos, net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 15), 3);
                }
            } else if (above.is(net.minecraft.world.level.block.Blocks.LIGHT)) {
                level.removeBlock(lightPos, false);
            }
        });
    }

    /** Points the player's own network at one of their receivers.
     *
     *  <p>The main receiver is per-player (it lives in {@link PlayerNetworkData}), so each player
     *  can have their own. What must not happen is one player pointing their network at another
     *  player's receiver: the receiver feeds that owner's sphere stats and colour, so hijacking it
     *  would both leak another player's network to them and let them clear the real owner's main.
     *
     *  <p>Ownership gate matches the railgun handlers above: an unowned receiver is claimed by
     *  whoever reaches it first (the same rule {@code ReceiverBlock} already applies on interact),
     *  and a receiver already owned by somebody else is rejected outright. */
    public static void handleSetMainReceiver(SetMainReceiverPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();

            // Validate the target BEFORE touching any state. Previously the previous main was cleared
            // first and PlayerNetworkData was written unconditionally afterwards, so a request for
            // someone else's receiver (or for a position holding no receiver at all) left the player
            // with a dangling pointer to a receiver that is no longer marked main.
            BlockEntity newBe = level.getBlockEntity(payload.pos());
            if (!(newBe instanceof ReceiverBlockEntity receiver)) return;
            if (receiver.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;

            if (receiver.owner == null) {
                receiver.owner = player.getUUID();
            } else if (!receiver.owner.equals(player.getUUID())) {
                return; // belongs to another player - not ours to designate
            }

            DysonSphereSavedData data = DysonSphereSavedData.get(level);
            PlayerNetworkData pData = data.playerData(player.getUUID());

            // Clear isMainReceiver on the previous main receiver (if any and still loaded).
            if (pData.mainReceiverPos != null && pData.mainReceiverDim != null) {
                ServerLevel prevLevel = level.getServer().getLevel(pData.mainReceiverDim);
                if (prevLevel != null) {
                    BlockEntity prevBe = prevLevel.getBlockEntity(pData.mainReceiverPos);
                    if (prevBe instanceof ReceiverBlockEntity prev && prev.isMainReceiver) {
                        prev.isMainReceiver = false;
                        prev.setChanged();
                        prev.syncToClients();
                    }
                }
            }

            receiver.isMainReceiver = true;
            receiver.setChanged();
            receiver.syncToClients();

            pData.mainReceiverPos = payload.pos();
            pData.mainReceiverDim = level.dimension();
            data.setDirty();
        });
    }

    /** Toggles the receiver's beam colour between its owner's Dyson-sphere colour and the default
     *  yellow (server-side copy from PlayerNetworkData.color, then broadcast). The button only
     *  asks - the player colour always comes from the owner's saved sphere colour, it is never
     *  attacker-controlled. */
    public static void handleReceiverBeamColour(ReceiverBeamColourPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof ReceiverBlockEntity receiver)) return;
            if (receiver.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;
            // Same ownership gate as handleSetMainReceiver and the railgun handlers: claim if
            // unowned, reject if this is somebody else's receiver. Without this any player could
            // reach into another player's receiver and flip its beam colour.
            if (receiver.owner == null) {
                receiver.owner = player.getUUID();
            } else if (!receiver.owner.equals(player.getUUID())) {
                return;
            }
            receiver.toggleBeamColour();
        });
    }

    /** Flips a railgun between sail-launching and frame-launching mode. The new flag is pushed to
     *  clients through the block entity's update tag, so the menu's mode button always reflects
     *  the server-authoritative value. Only the owner can toggle it. */
    public static void handleToggleRailgunMode(ToggleRailgunModePacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof RailgunBlockEntity railgun)) return;
            if (railgun.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;
            if (railgun.owner == null) {
                railgun.owner = player.getUUID();
            } else if (!railgun.owner.equals(player.getUUID())) {
                return;
            }
railgun.mode = railgun.mode.next();
        // A railgun whose mode changed refuses the other ammunition from now on (the slot's
        // isItemValid is mode-gated), so hand any incompatible stack back to the player instead
        // of letting it sit there silently unable to fire. AUTO keeps whatever it is holding,
        // since it accepts all three projectiles.
        ItemStack inSlot = railgun.itemHandler.getStackInSlot(0);
        if (!inSlot.isEmpty() && railgun.mode != RailgunMode.AUTO) {
            boolean matches = inSlot.is(RailgunBlockEntity.expectedAmmo(railgun.effectiveMode()));
                if (!matches) {
                    railgun.itemHandler.setStackInSlot(0, ItemStack.EMPTY);
                    if (!player.getInventory().add(inSlot)) {
                        player.drop(inSlot, false);
                    }
                }
            }
            railgun.setChanged();
            railgun.syncToClients();
        });
    }

    /** Handles the railgun menu's "move this completed pixel" request (right-click the source,
     *  left-click its destination). All the real validation lives in DysonSphereSavedData#
     *  startSailMove; this packet only checks the railgun is the sender's own, then hands the
     *  target coordinates over. */
    public static void handleStartSailMove(StartSailMovePacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            UUID owner;
            if (be instanceof RailgunBlockEntity railgun) {
                if (railgun.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;
                if (railgun.owner == null) {
                    railgun.owner = player.getUUID();
                    railgun.setChanged();
                } else if (!railgun.owner.equals(player.getUUID())) {
                    return;
                }
                owner = railgun.owner;
            } else if (be instanceof DysonTerminalBlockEntity terminal) {
                if (terminal.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;
                if (terminal.owner == null) {
                    terminal.owner = player.getUUID();
                    terminal.setChanged();
                    terminal.syncToClients();
                } else if (!terminal.owner.equals(player.getUUID())) {
                    return;
                }
                owner = terminal.owner;
            } else {
                return;
            }

            DysonSphereSavedData data = DysonSphereSavedData.get(level);
            data.startSailMove(payload.srcFace(), payload.srcPixel(), payload.dstFace(), payload.dstPixel(),
                    owner, level.getGameTime());
            PacketDistributor.sendToAllPlayers(buildSyncPacket(data, level));
        });
    }

    /** Builds a fresh SyncDysonSpherePacket from the current saved data. */
    public static SyncDysonSpherePacket buildSyncPacket(DysonSphereSavedData data, ServerLevel level) {
        Map<UUID, Integer> colors = new HashMap<>();
        Map<UUID, String> names = new HashMap<>();
        for (Map.Entry<UUID, PlayerNetworkData> entry : data.players.entrySet()) {
            colors.put(entry.getKey(), entry.getValue().color);
            String name = resolveName(level, entry.getKey());
            if (name != null) names.put(entry.getKey(), name);
        }
        // Grid owners should always have a record too, but be safe about UUIDs left by old saves.
        // Resolve each unique owner once: per-pixel lookups would hit the profile cache thousands
        // of times per broadcast on large grids.
        Set<UUID> owners = new HashSet<>(colors.keySet());
        for (SpherePixel[] face : data.grid) {
            for (SpherePixel pixel : face) {
                if (pixel.owner != null) owners.add(pixel.owner);
            }
        }
        for (UUID uuid : owners) {
            String name = resolveName(level, uuid);
            if (name != null) names.putIfAbsent(uuid, name);
        }
        return new SyncDysonSpherePacket(data.grid, colors, names, data.sunSizeMultiplier, data.gridSize, data.sailMoves);
    }

    private static String resolveName(ServerLevel level, UUID uuid) {
        ServerPlayer online = level.getServer().getPlayerList().getPlayer(uuid);
        if (online != null) return online.getGameProfile().getName();
        GameProfileCache cache = level.getServer().getProfileCache();
        if (cache != null) {
            Optional<GameProfile> profile = cache.get(uuid);
            if (profile.isPresent()) return profile.get().getName();
        }
        return null;
    }

    /** Sends the current sphere state to one player - used when they open a Railgun's menu, so a
     *  fresh joiner isn't staring at a blank cube until the next debounced broadcast. */
    public static void sendInitialSync(ServerPlayer player, ServerLevel level) {
        PacketDistributor.sendToPlayer(player, buildSyncPacket(DysonSphereSavedData.get(level), level));
    }

    /** Sends every listed player their own network's stored energy, capacity and generation
     *  rate with a single shared grid scan (see DysonSphereSavedData#effectiveSailsAll). */
    public static void sendAllPlayerEnergySync(java.util.List<ServerPlayer> players, ServerLevel level) {
        DysonSphereSavedData dyson = DysonSphereSavedData.get(level);
        Map<UUID, Double> effective = dyson.effectiveSailsAll();
        for (ServerPlayer player : players) {
            PlayerNetworkData data = dyson.players.get(player.getUUID());
            long storedEnergy = data != null ? data.totalStoredEnergy : 0L;
            double eff = data != null ? effective.getOrDefault(player.getUUID(), 0.0) : 0.0;
            long capacity = (long) (eff * DysonConfig.capacityPerSail());
            long generationPerTick = (long) (eff * DysonConfig.generationPerSailPerTick());
            PacketDistributor.sendToPlayer(player, new SyncPlayerEnergyPacket(storedEnergy, capacity, generationPerTick));
        }
    }

    public static void handleHeaterRadius(HeaterRadiusPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof HeaterBlockEntity heater)) return;
            if (payload.pos().distSqr(player.blockPosition()) > 64) return;
            int r = Math.max(16, Math.min(32, payload.radius()));
            heater.radius = r;
            heater.setChanged();
        });
    }

    /** Sets the fluxmeter's per-tick cap. The GUI only sends when the value changed; the block
     *  entity clamps to its own range, so a hostile packet can only pick a legal limit. */
    public static void handleFluxmeterLimit(FluxmeterLimitPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof FluxmeterBlockEntity meter)) return;
            if (payload.pos().distSqr(player.blockPosition()) > 64) return;
            meter.setLimitValue(payload.limit());
        });
    }

    /** Sets the fluxmeter's monitor caption. Like the limit, the block entity sanitises the text
     *  and caps its length, so a hostile packet can only choose a bounded label. */
    public static void handleFluxmeterLabel(FluxmeterLabelPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockEntity be = level.getBlockEntity(payload.pos());
            if (!(be instanceof FluxmeterBlockEntity meter)) return;
            if (payload.pos().distSqr(player.blockPosition()) > 64) return;
            meter.setLabel(payload.label());
        });
    }

    /** Sends a player their own network's stored energy, capacity and generation rate. A player who
     *  has never fired a sail has no record yet - not an error, everything is just zero. */
    public static void sendPlayerEnergySync(ServerPlayer player, ServerLevel level) {
        DysonSphereSavedData dyson = DysonSphereSavedData.get(level);
        PlayerNetworkData data = dyson.players.get(player.getUUID());
        long storedEnergy = data != null ? data.totalStoredEnergy : 0L;
        double effective = data != null ? dyson.effectiveSails(player.getUUID()) : 0.0;
        long capacity = (long) (effective * DysonConfig.capacityPerSail());
        long generationPerTick = (long) (effective * DysonConfig.generationPerSailPerTick());
        PacketDistributor.sendToPlayer(player, new SyncPlayerEnergyPacket(storedEnergy, capacity, generationPerTick));
    }
}
