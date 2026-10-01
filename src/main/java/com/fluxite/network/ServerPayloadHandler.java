package com.fluxite.network;

import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.PlayerNetworkData;
import com.fluxite.data.SpherePixel;
import com.fluxite.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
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

    public static void handleUpdatePlayerColor(UpdatePlayerColorPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                DysonSphereSavedData data = DysonSphereSavedData.get(player.serverLevel());
                data.setPlayerColor(player.getUUID(), payload.color());
            }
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

            DysonSphereSavedData data = DysonSphereSavedData.get(level);
            if (pixelIdx < 0 || pixelIdx >= data.grid[face].length) return;
            if (data.isPixelLockedByMove(face, pixelIdx)) return; // a sail move owns this pixel for now
            SpherePixel pixel = data.grid[face][pixelIdx];
            if (railgun.frameMode) {
                // Frame mode only accepts the player's own sail-COMPLETE, not-yet-frame-complete
                // pixels; the client filters them the same way so nothing silently won't fire.
                if (pixel.owner == null || !pixel.owner.equals(player.getUUID())
                        || pixel.sailCount < DysonConfig.sailsPerPixel()
                        || pixel.frameCount >= DysonConfig.framesPerPixel()) {
                    return;
                }
            } else if (pixel.sailCount >= DysonConfig.sailsPerPixel()) {
                return; // already complete
            }

            // Also creates the record if this is the player's first railgun use.
            PlayerNetworkData pData = data.playerData(player.getUUID());

            // Sail mode keeps the strict "one unfinished pixel at a time" rule: a leftover target
            // that's still filling can't be redirected. Frame mode skips the lock entirely, so a
            // stale sail target can't block picking a frame target - any valid frame pixel wins.
            if (!railgun.frameMode && pData.hasActiveTarget()) {
                SpherePixel current = data.grid[pData.targetFace][pData.targetPixel];
                boolean finished = current.sailCount >= DysonConfig.sailsPerPixel();
                if (finished) {
                    // Finished since we last checked - free to pick something new.
                    pData.clearTarget();
                } else if (pData.targetFace != face || pData.targetPixel != pixelIdx) {
                    // Still has an unfinished pixel elsewhere - must finish it first.
                    return;
                }
            }

            if (pixel.owner != null && !pixel.owner.equals(player.getUUID()) && pixel.sailCount > 0) {
                return; // someone else is actively building this pixel
            }

            if (railgun.frameMode) {
                // Frame target is tracked separately from the sail target, so sail railguns
                // finishing their own pixel can never wipe a frame selection (and vice versa).
                pData.frameTargetFace = face;
                pData.frameTargetPixel = pixelIdx;
            } else {
                pData.targetFace = face;
                pData.targetPixel = pixelIdx;
                if (pixel.owner == null) {
                    pixel.owner = player.getUUID();
                }
            }

            railgun.targetFace = face;
            railgun.targetPixel = pixelIdx;
            railgun.setChanged();
            railgun.syncToClients();

            data.markDirty();
            data.setDirty();
        });
    }

    public static void handleSetMainReceiver(SetMainReceiverPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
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

            // Set isMainReceiver on the new receiver.
            BlockEntity newBe = level.getBlockEntity(payload.pos());
            if (newBe instanceof ReceiverBlockEntity receiver) {
                receiver.isMainReceiver = true;
                receiver.setChanged();
                receiver.syncToClients();
            }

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
            if (be instanceof ReceiverBlockEntity receiver && receiver.owner == null) {
                receiver.owner = player.getUUID();
            }
            if (be instanceof ReceiverBlockEntity receiver) {
                receiver.toggleBeamColour();
            }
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
            railgun.frameMode = !railgun.frameMode;
            // A toggled railgun refuses the other ammunition from now on (the slot's isItemValid
            // is mode-gated), so hand any incompatible stack back to the player instead of letting
            // it sit there silently unable to fire.
            ItemStack inSlot = railgun.itemHandler.getStackInSlot(0);
            if (!inSlot.isEmpty()) {
                boolean matches = railgun.frameMode
                        ? inSlot.getItem() == ModItems.DYSON_FRAME.get()
                        : inSlot.getItem() == ModItems.SOLAR_SAIL.get();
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
            if (!(be instanceof RailgunBlockEntity railgun)) return;
            if (railgun.getBlockPos().distSqr(player.blockPosition()) > MAX_INTERACT_DIST_SQR) return;
            if (railgun.owner == null) {
                railgun.owner = player.getUUID();
            } else if (!railgun.owner.equals(player.getUUID())) {
                return;
            }

            DysonSphereSavedData data = DysonSphereSavedData.get(level);
            data.startSailMove(payload.srcFace(), payload.srcPixel(), payload.dstFace(), payload.dstPixel(),
                    player.getUUID(), level.getGameTime());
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
