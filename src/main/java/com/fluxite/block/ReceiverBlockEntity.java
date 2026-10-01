package com.fluxite.block;

import com.fluxite.block.BlockEntitySync;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.client.SunBeamClientState;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.PlayerNetworkData;
import com.fluxite.network.ReceiverBeamPacket;
import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/**
 * The collector holds its own energy - capacitors and collector extenders don't store
 * any of the network's energy themselves, they only extend how much the collector can
 * hold (see refreshStructureCapacity). Only charges from the network of whoever placed
 * it (see owner, set in ReceiverBlock#setPlacedBy), and only around solar noon - see
 * chargingWindow(). Energy leaves the structure only through transformers.
 */
public class ReceiverBlockEntity extends BlockEntity implements GeoBlockEntity, IEnergyStorage, IEnergyStorageLong {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** Ticks either side of exact solar noon (day-time tick 6000) during which the
     *  collector charges and the sun-beam is shown - a window rather than an
     *  instant so the 1%-of-capacity-per-tick rate below actually has time to work
     *  and the beam reads as an event rather than a single-frame flicker. */
    public static final long NOON_TICK = 6000L;
    public static final long CHARGE_WINDOW_TICKS = 100L;

    /** Half of the charging window in ticks - each complete extender ring doubles it
     *  (base x1, one ring x2, x4, x8, x16), matching how rings double capacity and
     *  transfer in refreshStructureCapacity. */
    public long chargingWindowHalfTicks() {
        return CHARGE_WINDOW_TICKS << completedRingCount;
    }

    /** Ticks until the charging window opens (day-time tick, so 24000 == 0); 0 when
     *  the window is already open. Uses this collector's ring-extended window. */
    public long ticksUntilChargingWindow(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        long start = NOON_TICK - chargingWindowHalfTicks();
        long end = NOON_TICK + chargingWindowHalfTicks();
        return t >= start && t <= end ? 0 : (t < start ? start - t : 24000L - t + start);
    }

    /** Ticks left before the charging window closes; negative when it isn't open.
     *  Uses this collector's ring-extended window. */
    public long chargingWindowRemaining(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        long start = NOON_TICK - chargingWindowHalfTicks();
        long end = NOON_TICK + chargingWindowHalfTicks();
        return t >= start && t <= end ? end - t : -1L;
    }

    /** Fraction of the collector's own total capacity it can gain per tick while
     *  charging - independent of how much the network has available. */
    private static final double CHARGE_RATE_FRACTION = 0.01;

    private static final int STATS_REFRESH_INTERVAL_TICKS = 20;

    /** Whoever placed this collector - see ReceiverBlock#setPlacedBy. Only their
     *  network can ever charge this collector. */
    public UUID owner = null;
    public boolean isMainReceiver = false;

    /** The collector's own energy bank. */
    public long storedEnergy = 0;

    /** Base capacity of an unextended receiver. */
    public static final long BASE_CAPACITY = 100_000_000L;
    /** Capacity added by each capacitor placed directly under the receiver or an extender. */
    public static final long CAPACITY_PER_CAPACITOR = 200_000_000L;
    /** Base energy transfer rate per tick of the collector on its own. */
    public static final long BASE_TRANSFER_PER_TICK = 10_000_000L;
    /** Extra transfer rate per tick added by each connected transformer. */
    public static final long TRANSFER_PER_TRANSFORMER = 20_000_000L;

    // Refreshed periodically by scanning the extender rings and capacitors below.
    public long structureCapacity = BASE_CAPACITY;
    public long transferRatePerTick = BASE_TRANSFER_PER_TICK;
    public int completedRingCount = 0;
    public int linkedCapacitorCount = 0;
    public int linkedInfusedCapacitorCount = 0;
    public int linkedSynapticCapacitorCount = 0;
    public int transformerCount = 0;

    /** Energy pulled out of the structure so far this tick - clamps total extraction to
     *  transferRatePerTick no matter how many transformers pull at once. Reset lazily in
     *  pullEnergy on each new game tick (not in tick()) so transformers that tick before
     *  this block entity never see a stale per-tick budget. */
    private long transferredThisTick = 0;

    /** The last COMPLETED tick's structure draw in FE - what the GUI shows as the current
     *  transformer output against the transferRatePerTick max. */
    public long lastOutputPerTick = 0;

    /** FE actually pulled out of the owner's network into this collector on its last charge
     *  tick - the beam's real throughput into the structure. */
    public long lastChargedPerTick = 0;

    /** Game tick transferredThisTick was last reset in. */
    private long transferredTickTimestamp = -1;

    // The owner's whole Dyson-sphere network, for the GUI - see PlayerNetworkData.
    public long networkStoredEnergy = 0;
    public long networkCapacity = 0;
    public long networkGenerationPerTick = 0;
    public int networkTotalSails = 0;

    /** True on ticks the collector is actually drawing from the network - drives
     *  the sun-beam visual (see ReceiverBlockEntityRenderer). */
    public boolean charging = false;

    /** Colour the sun-beam renders in (0xRRGGBB). When {@link #usePlayerColour} is on this is the
     *  owner's Dyson-sphere colour (PlayerNetworkData.color); otherwise it is the default warm
     *  yellow. Defaults to the old warm-white beam tint. */
    public int beamColor = 0xFFF299;

    /** False = beam is the default yellow; true = beam takes the owner's Dyson-sphere colour.
     *  Toggled from the receiver GUI; affects how {@link #applyBeamColour} resolves beamColor. */
    public boolean usePlayerColour = false;

    private int statsRefreshCooldown = 0;

    /** Next game tick a charging-beam packet is (re)broadcast, so late joiners and players
     *  outside the block-update range see the beam too. */
    private long nextBeamBroadcastTick = 0;

    public ReceiverBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.RECEIVER_BE.get(), pos, blockState);
    }

    public long getCapacity() {
        return structureCapacity;
    }

    /** The receiver only charges from the sun in the overworld - there is no sun (or skylight)
     *  elsewhere. Everywhere else the GUI shows "Invalid location" and charging never starts. */
    public boolean isValidLocation() {
        return level != null && level.dimension() == Level.OVERWORLD;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ReceiverBlockEntity blockEntity) {
        if (level.isClientSide()) return;

        boolean wasCharging = blockEntity.charging;
        blockEntity.charging = blockEntity.owner != null
                && blockEntity.isValidLocation()
                && blockEntity.inChargingWindow(level)
                && level.canSeeSky(pos.above());

        if (blockEntity.charging) {
            blockEntity.chargeFromNetwork((ServerLevel) level);
        }

        // The beam is packet-driven (like the railgun shot) so it renders from as far away as
        // the fire effect; re-broadcast briefly while charging so fresh joiners catch it.
        // Scoped to the owner plus the chunk's trackers, NOT all players - otherwise every
        // client renders every player's receivers and beams pop up at random places across the
        // world (multiplayer "beam randomly moves" report).
        if (blockEntity.charging != wasCharging) {
            blockEntity.broadcastBeamState((ServerLevel) level);
            blockEntity.nextBeamBroadcastTick = level.getGameTime() + 100;
        } else if (blockEntity.charging && level.getGameTime() >= blockEntity.nextBeamBroadcastTick) {
            blockEntity.nextBeamBroadcastTick = level.getGameTime() + 100;
            blockEntity.broadcastBeamState((ServerLevel) level);
        }

        if (blockEntity.statsRefreshCooldown > 0) {
            blockEntity.statsRefreshCooldown--;
        } else {
            blockEntity.statsRefreshCooldown = STATS_REFRESH_INTERVAL_TICKS;
            blockEntity.refreshStructureCapacity();
            blockEntity.refreshNetworkStats((ServerLevel) level);
            // Keep the live rates (current output vs max, current beam throughput) fresh on the
            // client - hand-syncing here so the receiver GUI rates feel live even while idle.
            blockEntity.setChanged();
            blockEntity.syncToClients();
        }

        if (blockEntity.charging != wasCharging) {
            blockEntity.setChanged();
            blockEntity.syncToClients();
        }
    }

    private boolean inChargingWindow(Level level) {
        long dayTime = level.getDayTime() % 24000L;
        return Math.abs(dayTime - NOON_TICK) <= chargingWindowHalfTicks();
    }

    /** Sends the beam state to everyone who should see it: the receiver's owner (who expects
     *  their beam to render from anywhere, the reason this is packet-driven at all) plus every
     *  player tracking the chunk (so players stood beside it and fresh joiners within render
     *  distance keep their local copy fresh). Not all players - see the multicast note in tick. */
    private void broadcastBeamState(ServerLevel serverLevel) {
        ReceiverBeamPacket packet = new ReceiverBeamPacket(
                worldPosition.immutable(), charging, transferRatePerTick, beamColor);
        if (owner != null) {
            ServerPlayer ownerPlayer = serverLevel.getServer().getPlayerList().getPlayer(owner);
            if (ownerPlayer != null) {
                PacketDistributor.sendToPlayer(ownerPlayer, packet);
            }
        }
        PacketDistributor.sendToPlayersTrackingChunk(serverLevel, new ChunkPos(worldPosition), packet);
    }

    /** Counts every capacitor in the vertical stack directly below the given block -
     *  capacitor chains (capacitor under capacitor under ...) all count. Returns
     *  { plain, infused, synaptic } counts. */
    private int[] countCapacitorColumn(BlockPos top) {
        int plain = 0, infused = 0, synaptic = 0;
        BlockPos pos = top.below();
        var state = level.getBlockState(pos);
        while (state.getBlock() instanceof BaseCapacitorBlock) {
            if (state.getBlock() instanceof SynapticCapacitorBlock) {
                synaptic++;
            } else if (state.getBlock() instanceof InfusedCapacitorBlock) {
                infused++;
            } else {
                plain++;
            }
            pos = pos.below();
            state = level.getBlockState(pos);
        }
        return new int[] { plain, infused, synaptic };
    }

    /** True when every slot of the given horizontal ring around the receiver is an extender.
     *  Radius 1 = the 8 adjacent blocks, radius N = the 8N blocks of the enclosing
     *  (2N+1)-square. */
    private boolean isRingComplete(int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                if (!(level.getBlockState(worldPosition.offset(dx, 0, dz)).getBlock() instanceof CollectorExtenderBlock)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Computes the structure's total capacity: 100 MRF base, plus +200 MRF per capacitor
     *  placed directly under the receiver or under an extender of a complete ring (an
     *  infused capacitor contributes 10x, +2000 MRF), with the whole sum doubled once per
     *  complete horizontal ring of collector extenders (radius-1 ring = 8 blocks, radius-2
     *  = 16, radius-3 = 24, radius-4 = 32 - an extender only counts when every position of
     *  its ring is an extender, and a half ring adds nothing). The transfer rate is the
     *  base 10 MRF/t plus +20 MRF/t per connected transformer, doubled the same way per
     *  ring: x1 with no ring, x2 with one, x4 with two, x8 with three, x16 with four. */
    private void refreshStructureCapacity() {
        int rings = 0;
        int capacitors = 0;
        int infusedCapacitors = 0;
        int synapticCapacitors = 0;
        int transformers = 0;

        int[] column = countCapacitorColumn(worldPosition);
        capacitors += column[0];
        infusedCapacitors += column[1];
        synapticCapacitors += column[2];

        for (int radius = 1; radius <= 4; radius++) {
            if (!isRingComplete(radius)) continue;
            rings++;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int[] col = countCapacitorColumn(worldPosition.offset(dx, 0, dz));
                    capacitors += col[0];
                    infusedCapacitors += col[1];
                    synapticCapacitors += col[2];
                }
            }
        }

        // Count connected transformers by walking the structure (extenders, capacitor
        // stacks and other transformers all conduct).
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new LinkedList<>();
        queue.add(worldPosition);
        visited.add(worldPosition);
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos neighborPos = current.relative(direction);
                if (!visited.add(neighborPos)) continue;
                var be = level.getBlockEntity(neighborPos);
                if (be instanceof TransformerBlockEntity) {
                    transformers++;
                    queue.add(neighborPos);
                } else if (be instanceof CollectorExtenderBlockEntity || be instanceof BaseCapacitorBlockEntity) {
                    queue.add(neighborPos);
                }
            }
        }

        // Ring multiplier applies to the whole structure total (base + capacitor/transformer
        // bonus summed first), so a fully-built radius-1 ring doubles everything. Infused
        // capacitors add 10x, synaptic add 100x the plain capacitor's per-block contribution.
        long capacity = (BASE_CAPACITY + (long) capacitors * CAPACITY_PER_CAPACITOR
                + (long) infusedCapacitors * CAPACITY_PER_CAPACITOR * 10L
                + (long) synapticCapacitors * CAPACITY_PER_CAPACITOR * 100L) << rings;
        long transferRate = (BASE_TRANSFER_PER_TICK + (long) transformers * TRANSFER_PER_TRANSFORMER) << rings;

        if (rings != completedRingCount || capacitors != linkedCapacitorCount
                || infusedCapacitors != linkedInfusedCapacitorCount
                || synapticCapacitors != linkedSynapticCapacitorCount || transformers != transformerCount
                || capacity != structureCapacity || transferRate != transferRatePerTick) {
            completedRingCount = rings;
            linkedCapacitorCount = capacitors;
            linkedInfusedCapacitorCount = infusedCapacitors;
            linkedSynapticCapacitorCount = synapticCapacitors;
            transformerCount = transformers;
            structureCapacity = capacity;
            transferRatePerTick = transferRate;
            if (storedEnergy > structureCapacity) {
                storedEnergy = structureCapacity; // part of the structure was removed
            }
            setChanged();
            syncToClients();
        }
    }

    private void refreshNetworkStats(ServerLevel level) {
        DysonSphereSavedData dyson = DysonSphereSavedData.get(level);
        PlayerNetworkData playerData = owner != null ? dyson.players.get(owner) : null;
        long stored = playerData != null ? playerData.totalStoredEnergy : 0L;
        int sails = playerData != null ? playerData.totalSails : 0;
        double effective = owner != null ? dyson.effectiveSails(owner) : 0.0;
        long capacity = (long) (effective * DysonConfig.capacityPerSail());
        long generation = (long) (effective * DysonConfig.generationPerSailPerTick());

        if (stored != networkStoredEnergy || sails != networkTotalSails
                || capacity != networkCapacity || generation != networkGenerationPerTick) {
            networkStoredEnergy = stored;
            networkTotalSails = sails;
            networkCapacity = capacity;
            networkGenerationPerTick = generation;
            setChanged();
            syncToClients();
        }
    }

    /** Tops the collector's own bank up from the owner's Dyson-sphere network
     *  total, capped by remaining capacity and by CHARGE_RATE_FRACTION of the
     *  collector's own total capacity per tick. */
    private void chargeFromNetwork(ServerLevel level) {
        long space = getCapacity() - storedEnergy;
        if (space <= 0) return;

        PlayerNetworkData playerData = DysonSphereSavedData.get(level).players.get(owner);
        if (playerData == null || playerData.totalStoredEnergy <= 0) return;

        long rateCap = (long) (getCapacity() * CHARGE_RATE_FRACTION);
        long transferred = Math.min(rateCap, Math.min(space, playerData.totalStoredEnergy));
        lastChargedPerTick = transferred;
        if (transferred <= 0) return;

        storedEnergy += transferred;
        playerData.totalStoredEnergy -= transferred;
        DysonSphereSavedData.get(level).setDirty();
        setChanged();
        syncToClients();
    }

    /** Pushes this block entity's data to tracking clients right now, instead of
     *  waiting for the next natural chunk/BE sync. */
    public void syncToClients() {
        BlockEntitySync.syncToClients(this);
    }

    /** Resolves the beam colour from the current toggle: the owner's Dyson-sphere colour
     *  (PlayerNetworkData.color) when {@link #usePlayerColour} is on, the default yellow otherwise,
     *  and syncs clients only when it actually changed. Server-side. */
    public void applyBeamColour() {
        if (level == null || level.isClientSide()) return;
        int newColor = 0xFFF299;
        if (usePlayerColour && owner != null) {
            PlayerNetworkData playerData = DysonSphereSavedData.get((ServerLevel) level).players.get(owner);
            if (playerData != null) newColor = playerData.color;
        }
        if (beamColor != newColor) {
            beamColor = newColor;
            setChanged();
            syncToClients();
        }
    }

    /** Flips the beam colour between the owner's Dyson-sphere colour and the default yellow. */
    public void toggleBeamColour() {
        usePlayerColour = !usePlayerColour;
        setChanged();
        applyBeamColour();
    }

    // ─── IEnergyStorage - the receiver itself can't be drained by cables/machines;
    // only transformers pull from the structure, via pullEnergy. It can't be charged
    // from the outside, only from the network. ────────────────────────────────────

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return 0;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
    }

    /** Energy outlet used by TransformerBlockEntity - the only way energy leaves this
     *  structure. Total structure extraction is capped at transferRatePerTick per game tick. */
    public long pullEnergy(long maxExtract, boolean simulate) {
        long tick = level != null ? level.getGameTime() : 0L;
        if (tick != transferredTickTimestamp) {
            // A new tick started: the previous tick's draw is now final, so expose it as the
            // current output. Captured here (not in tick()) so the order the transformers tick in
            // relative to this block entity doesn't matter.
            lastOutputPerTick = transferredThisTick;
            transferredTickTimestamp = tick;
            transferredThisTick = 0;
        }
        long remaining = Math.max(0L, transferRatePerTick - transferredThisTick);
        long extracted = Math.min(storedEnergy, Math.min(maxExtract, remaining));
        if (!simulate && extracted > 0) {
            storedEnergy -= extracted;
            transferredThisTick += extracted;
            setChanged();
        }
        return extracted;
    }

    @Override
    public int getEnergyStored() {
        return (int) Math.min(storedEnergy, Integer.MAX_VALUE);
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(getCapacity(), Integer.MAX_VALUE);
    }

    /** Unclamped long storage readout, exposed via the mod's long energy capability so
     *  in-world overlays can show stored energy beyond the int capability's ~2.1G limit. */
    public long getEnergyStoredLong() {
        return storedEnergy;
    }

    public long getMaxEnergyStoredLong() {
        return getCapacity();
    }

    @Override
    public boolean canExtract() {
        return false;
    }

    @Override
    public boolean canReceive() {
        return false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("IsMainReceiver", isMainReceiver);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putLong("StoredEnergy", storedEnergy);
        tag.putLong("StructureCapacity", structureCapacity);
        tag.putLong("TransferRate", transferRatePerTick);
        tag.putLong("LastOutputPerTick", lastOutputPerTick);
        tag.putLong("LastChargedPerTick", lastChargedPerTick);
        tag.putInt("CompletedRings", completedRingCount);
        tag.putInt("LinkedCapacitorCount", linkedCapacitorCount);
        tag.putInt("LinkedInfusedCapacitorCount", linkedInfusedCapacitorCount);
        tag.putInt("LinkedSynapticCapacitorCount", linkedSynapticCapacitorCount);
        tag.putInt("TransformerCount", transformerCount);
        tag.putLong("NetworkStoredEnergy", networkStoredEnergy);
        tag.putLong("NetworkCapacity", networkCapacity);
        tag.putLong("NetworkGenerationPerTick", networkGenerationPerTick);
        tag.putInt("NetworkTotalSails", networkTotalSails);
        tag.putBoolean("Charging", charging);
        tag.putInt("BeamColor", beamColor);
        tag.putBoolean("UsePlayerColour", usePlayerColour);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        isMainReceiver = tag.getBoolean("IsMainReceiver");
        if (tag.hasUUID("Owner")) {
            owner = tag.getUUID("Owner");
        }
        storedEnergy = tag.getLong("StoredEnergy");
        structureCapacity = tag.getLong("StructureCapacity");
        transferRatePerTick = tag.getLong("TransferRate");
        lastOutputPerTick = tag.getLong("LastOutputPerTick");
        lastChargedPerTick = tag.getLong("LastChargedPerTick");
        completedRingCount = tag.getInt("CompletedRings");
        linkedCapacitorCount = tag.getInt("LinkedCapacitorCount");
        linkedInfusedCapacitorCount = tag.getInt("LinkedInfusedCapacitorCount");
        linkedSynapticCapacitorCount = tag.getInt("LinkedSynapticCapacitorCount");
        transformerCount = tag.getInt("TransformerCount");
        networkStoredEnergy = tag.getLong("NetworkStoredEnergy");
        networkCapacity = tag.getLong("NetworkCapacity");
        networkGenerationPerTick = tag.getLong("NetworkGenerationPerTick");
        networkTotalSails = tag.getInt("NetworkTotalSails");
        charging = tag.getBoolean("Charging");
        beamColor = tag.contains("BeamColor") ? tag.getInt("BeamColor") : 0xFFF299;
        usePlayerColour = tag.getBoolean("UsePlayerColour");
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ─── Client sync (see RailgunBlockEntity for why this is needed) ────────────

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        loadAdditional(tag, registries);
        // Keep the packet-driven sky-pass beam registry in sync even when this block entity
        // syncs through the normal chunk/BE update path (e.g. after a teleport or relog).
        if (level != null && level.isClientSide()) {
            SunBeamClientState.setReceiverBeam(worldPosition, charging, transferRatePerTick, beamColor, level.getGameTime());
        }
    }
}
