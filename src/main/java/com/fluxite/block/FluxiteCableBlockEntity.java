package com.fluxite.block;

import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.util.Dirs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
*  A transport cable. Each cable holds its own energy slice (ENERGY_PER_CABLE FE); cables whose
 *  facing faces are both NEUTRAL merge through plain equalization into one shared "network", whose
 *  total is what Jade/overlays read (stored = sum of slices, capacity = cable-count * per-cable).
 *  Each cable may move up to TRANSFER_PER_CABLE FE in and out per game tick (out- and in-budgets
 *  reset lazily like ReceiverBlockEntity's). A blue OUTPUT face pushes the network's energy out
 *  into whatever touches it (machine or another cable); a red INPUT face pulls it in; a NEUTRAL
 *  face to a machine both absorbs from and supplies to it, and to another NEUTRAL face it just
 *  equalizes (generators also push in through this cable's block-side energy capability). Opposing
 *  OUTPUT/OUTPUT or INPUT/INPUT faces block each other - a cable pair can only have energy moving
 *  through it one way at a time. A NONE face is a hard cut: the whole segment bone is hidden and no
 *  energy crosses that direction in either mode (equalize, push or pull).
 */
public class FluxiteCableBlockEntity extends BlockEntity implements IEnergyStorageLong, GeoBlockEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** Energy one cable can hold on its own. */
    public static final long ENERGY_PER_CABLE = 1_000_000L;
    /** FE per game tick one cable can carry, in either direction. */
    public static final long TRANSFER_PER_CABLE = 1_000_000L;

    private final EnumMap<Direction, CableFaceMode> faces = new EnumMap<>(Direction.class);

    /** This cable's own slice of the network's storage. */
    public long storedEnergy = 0L;

    /** Energy pushed out of this slice so far this tick (to machines, other cables, equalization).
     *  Reset lazily on each new game tick. */
    private long outThisTick = 0L;
    private long inThisTick = 0L;
    private long budgetTick = -1L;

    /** Allies the cable into the network refreshes at most once per game tick; topologyVersion
     *  increments whenever a face changes so stale sets are dropped immediately. */
    private List<FluxiteCableBlockEntity> cachedNetwork = List.of();
    private long cachedNetworkTick = -1L;
    private int topologyVersion = 0;
    private int cachedTopologyVersion = -1;

    /** Dynamic hitbox: hub + arms for whatever currently has a connectable neighbour, rebuilt at
     *  most once per game tick so getShape() stays cheap. */
    private VoxelShape cachedShape = FluxiteCableBlock.HUB_SHAPE;
    private long cachedShapeTick = -1L;

    public FluxiteCableBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.FLUXITE_CABLE.get(), pos, blockState);
        for (Direction direction : Direction.values()) {
            faces.put(direction, CableFaceMode.NEUTRAL);
        }
    }

    public CableFaceMode getFace(Direction direction) {
        return faces.get(direction);
    }

    /** Block-side energy surface machines push into / pull out of. An add-on generator (e.g. the
     *  solar generator) calls receiveEnergy() on the neighbouring cable to feed the whole network;
     *  a consumer calls extractEnergy() to draw from it. Reads/writes apply to the whole reachable
     *  network and are clamped to the int IEnergyStorage API. */
    public IEnergyStorage getTransportStorage() {
        return transportStorage;
    }

    private final IEnergyStorage transportStorage = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            if (!canReceive()) return 0;
            return (int) pushToNetwork(maxReceive, simulate);
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            if (!canExtract()) return 0;
            return (int) pullFromNetwork(maxExtract, simulate);
        }

        @Override
        public int getEnergyStored() {
            return (int) Math.min(networkStored(), Integer.MAX_VALUE);
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) Math.min(networkCapacity(), Integer.MAX_VALUE);
        }

        @Override
        public boolean canExtract() {
            return networkStored() > 0;
        }

        @Override
        public boolean canReceive() {
            return networkCapacity() - networkStored() > 0;
        }
    };

    /** Wrench-click: advance (or reverse, when sneaking) the clicked face's mode and sync it to
     *  tracking clients so the model/renderer react immediately. A mode change also drops the cached
     *  hitbox so a NONE face's arm disappears (from both shape and collision) right away. */
    public void cycleFace(Direction direction, boolean reverse) {
        faces.put(direction, reverse ? faces.get(direction).previous() : faces.get(direction).next());
        topologyVersion++;
        cachedNetworkData = null;
        cachedShapeTick = -1L;
        syncToClients();
    }

    public void syncToClients() {
        BlockEntitySync.syncToClients(this);
    }

    /** Drops the per-tick hitbox cache so a neighbour change shows up before the next tick. */
    public void invalidateShape() {
        cachedShapeTick = -1L;
    }

    /** Hub plus the arms that currently have a connectable neighbour AND aren't cut (a NONE face
     *  hides its whole segment, so that arm is excluded from both the hitbox and collision). Rebuilt
     *  lazily on each new game tick (or immediately after a face change) so neighbour changes show
     *  up within a tick without per-call capability queries. */
    public VoxelShape getShape() {
        long tick = level != null ? level.getGameTime() : 0L;
        if (tick == cachedShapeTick) return cachedShape;
        VoxelShape shape = FluxiteCableBlock.HUB_SHAPE;
        for (Direction direction : Dirs.ALL) {
            if (faces.get(direction) == CableFaceMode.NONE) continue;
            if (FluxiteCableBlock.canConnect(level, worldPosition, direction)) {
                shape = Shapes.or(shape, FluxiteCableBlock.ARM_SHAPES.get(direction));
            }
        }
        cachedShape = shape;
        cachedShapeTick = tick;
        return shape;
    }

    // ─── Network discovery ────────────────────────────────────────────────────

    /** Cached network data including aggregated totals. */
    private static class NetworkData {
        final List<FluxiteCableBlockEntity> cables;
        final long totalStored;
        final long totalCapacity;

        NetworkData(List<FluxiteCableBlockEntity> cables, long totalStored, long totalCapacity) {
            this.cables = cables;
            this.totalStored = totalStored;
            this.totalCapacity = totalCapacity;
        }
    }

    /** The set of cables reachable from this one through faces that are NEUTRAL on both sides -
     *  i.e. the connected network this cable belongs to (including itself). Rebuilt at most once
     *  per game tick or whenever a face's mode changes. */
    private NetworkData collectNetwork() {
        long tick = level != null ? level.getGameTime() : 0L;
        if (tick == cachedNetworkTick && topologyVersion == cachedTopologyVersion && cachedNetworkData != null) {
            return cachedNetworkData;
        }
        List<FluxiteCableBlockEntity> result = new ArrayList<>();
        List<FluxiteCableBlockEntity> queue = new ArrayList<>();
        Set<FluxiteCableBlockEntity> seen = new HashSet<>();
        queue.add(this);
        result.add(this);
        seen.add(this);
        long totalStored = 0L;
        while (!queue.isEmpty()) {
            FluxiteCableBlockEntity cable = queue.remove(queue.size() - 1);
            totalStored += cable.storedEnergy;
            for (Direction direction : Dirs.ALL) {
                if (cable.getFace(direction) != CableFaceMode.NEUTRAL) continue;
                BlockPos neighborPos = cable.worldPosition.relative(direction);
                var neighbor = cable.level != null ? cable.level.getBlockEntity(neighborPos) : null;
                if (!(neighbor instanceof FluxiteCableBlockEntity next)) continue;
                if (next.getFace(direction.getOpposite()) != CableFaceMode.NEUTRAL) continue;
                if (!seen.add(next)) continue;
                result.add(next);
                queue.add(next);
            }
        }
        long totalCapacity = (long) result.size() * ENERGY_PER_CABLE;
        cachedNetworkData = new NetworkData(result, totalStored, totalCapacity);
        cachedNetwork = result;
        cachedNetworkTick = tick;
        cachedTopologyVersion = topologyVersion;
        // Every member reaches exactly the same set (links need NEUTRAL on both sides), so hand the
        // result to all of them instead of letting each cable repeat the flood fill this tick
        // (N cables used to cost N searches of N cables each).
        for (FluxiteCableBlockEntity member : result) {
            if (member == this) continue;
            member.cachedNetworkData = cachedNetworkData;
            member.cachedNetwork = result;
            member.cachedNetworkTick = tick;
            member.cachedTopologyVersion = member.topologyVersion;
        }
        return cachedNetworkData;
    }

    /** Cached network data with aggregated totals. */
    private NetworkData cachedNetworkData;

    private void resetBudgetIfNeeded(long tick) {
        if (tick != budgetTick) {
            budgetTick = tick;
            outThisTick = 0L;
            inThisTick = 0L;
        }
    }

    /** Sum of this network's energy slices. */
    public long networkStored() {
        return collectNetwork().totalStored;
    }

    /** Total capacity of the whole cluster (count * per-cable slice). */
    public long networkCapacity() {
        return collectNetwork().totalCapacity;
    }

    // ─── Energy movement ──────────────────────────────────────────────────────

    /** Pulls up to maxExtract FE out of the whole network, distributed across each cable's slice
     *  up to its own OUT budget. Only the energy actually removed is charged to the senders. */
    public long pullFromNetwork(long maxExtract, boolean simulate) {
        long remaining = maxExtract;
        long total = 0L;
        for (FluxiteCableBlockEntity cable : collectNetwork().cables) {
            if (remaining <= 0) break;
            long canSend = TRANSFER_PER_CABLE - cable.outThisTick;
            long from = Math.min(cable.storedEnergy, Math.min(remaining, canSend));
            if (from <= 0) continue;
            if (!simulate) {
                cable.storedEnergy -= from;
                cable.outThisTick += from;
                cable.setChanged();
            }
            remaining -= from;
            total += from;
        }
        return total;
    }

    /** Pushes up to maxReceive FE into the whole network, distributed across each cable's slice up
     *  to its free space and its own IN budget. Only the energy actually placed is counted. */
    public long pushToNetwork(long maxReceive, boolean simulate) {
        long remaining = maxReceive;
        long total = 0L;
        for (FluxiteCableBlockEntity cable : collectNetwork().cables) {
            if (remaining <= 0) break;
            long canReceive = TRANSFER_PER_CABLE - cable.inThisTick;
            long free = ENERGY_PER_CABLE - cable.storedEnergy;
            long into = Math.min(free, Math.min(remaining, canReceive));
            if (into <= 0) continue;
            if (!simulate) {
                cable.storedEnergy += into;
                cable.inThisTick += into;
                cable.setChanged();
            }
            remaining -= into;
            total += into;
        }
        return total;
    }

    /** Equalizes this cable's slice with a NEUTRAL-neighbor's: only the fuller side initiates, and
     *  it moves at most half the difference, so two ticking neighbours converge instead of
     *  ping-ponging. The move is capped by both sides' out/in budgets. */
    private void equalize(FluxiteCableBlockEntity other) {
        if (storedEnergy <= other.storedEnergy) return; // emptier side waits for the fuller one
        long diff = storedEnergy - other.storedEnergy;
        long half = diff / 2;
        if (half <= 0) return;
        long move = Math.min(half, Math.min(TRANSFER_PER_CABLE - outThisTick,
                TRANSFER_PER_CABLE - other.inThisTick));
        move = Math.min(move, ENERGY_PER_CABLE - other.storedEnergy);
        if (move <= 0) return;
        storedEnergy -= move;
        other.storedEnergy += move;
        outThisTick += move;
        other.inThisTick += move;
        setChanged();
        other.setChanged();
    }

    /** How much energy this network could still push out this tick. */
    private long networkOutBudget() {
        long budget = 0L;
        for (FluxiteCableBlockEntity cable : collectNetwork().cables) {
            budget += Math.max(0L, TRANSFER_PER_CABLE - cable.outThisTick);
        }
        return budget;
    }

    /** How much energy this network could still pull in this tick. */
    private long networkInBudget() {
        long budget = 0L;
        for (FluxiteCableBlockEntity cable : collectNetwork().cables) {
            budget += Math.max(0L, TRANSFER_PER_CABLE - cable.inThisTick);
        }
        return budget;
    }

    /** Server tick: distributes energy along neutral links, pushes out through OUTPUT faces,
     *  pulls in through INPUT faces, and NEUTRAL faces to machines both absorb from and supply
     *  them. The void/air side behaves as a machine that accepts or
     *  supplies energy indefinitely. */
    public static void serverTick(Level level, BlockPos pos, BlockState state, FluxiteCableBlockEntity cable) {
        if (level.isClientSide()) return;
        cable.ensureTick(level);

        for (Direction direction : Dirs.ALL) {
            CableFaceMode myFace = cable.getFace(direction);
            BlockPos neighborPos = pos.relative(direction);
            var neighbor = level.getBlockEntity(neighborPos);

            if (neighbor instanceof FluxiteCableBlockEntity other) {
                CableFaceMode otherFace = other.getFace(direction.getOpposite());
                if (myFace == CableFaceMode.NONE || otherFace == CableFaceMode.NONE) continue; // cut: no transfer
                if (myFace == CableFaceMode.NEUTRAL && otherFace == CableFaceMode.NEUTRAL) {
                    cable.equalize(other);
                } else if (myFace == CableFaceMode.OUTPUT && otherFace != CableFaceMode.OUTPUT) {
                    // One-way: push from my network into the neighbour's network.
                    cable.pushIntoNetwork(other);
                } else if (myFace == CableFaceMode.INPUT && otherFace != CableFaceMode.INPUT) {
                    // One-way: pull from the neighbour's network into mine.
                    cable.pullFromNeighbourNetwork(other);
                }
            } else {
                if (myFace == CableFaceMode.NONE) continue; // cut face never touches a machine
                var target = level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, direction.getOpposite());
                if (myFace == CableFaceMode.OUTPUT) {
                    cable.pushOut(target);
                } else if (myFace == CableFaceMode.INPUT) {
                    cable.pullIn(target);
                } else {
                    // NEUTRAL is the default face: it both absorbs from and supplies any adjacent
                    // machine, so a cable placed against a generator, battery or consumer works
                    // without configuring that face. Generators additionally push in through the
                    // cable's own block capability (getTransportStorage), so energy transfers
                    // either direction; OUTPUT and INPUT then override this auto behaviour.
                    cable.pullIn(target);
                    cable.pushOut(target);
                }
            }
        }
    }

    private void ensureTick(Level level) {
        resetBudgetIfNeeded(level.getGameTime());
    }

    /** Pushes energy from my network into an adjacent machine (through its receive capability). */
    private void pushOut(IEnergyStorage target) {
        if (target == null) return;
        long available = Math.min(networkStored(), networkOutBudget());
        if (available <= 0) return;
        long want = Math.min(available, Integer.MAX_VALUE);
        if (!target.canReceive()) return;
        int accepted = target.receiveEnergy((int) want, true);
        if (accepted <= 0) return;
        long pulled = pullFromNetwork(accepted, false);
        if (pulled <= 0) return;
        target.receiveEnergy((int) pulled, false);
    }

    /** Pulls energy from an adjacent machine into my network (through its extract capability). */
    private void pullIn(IEnergyStorage source) {
        if (source == null) return;
        long free = networkCapacity() - networkStored();
        long budget = networkInBudget();
        if (free <= 0 || budget <= 0) return;
        long want = Math.min(free, Math.min(budget, Integer.MAX_VALUE));
        if (!source.canExtract()) return;
        int extracted = source.extractEnergy((int) want, true);
        if (extracted <= 0) return;
        long placed = pushToNetwork(extracted, false);
        if (placed > 0) {
            source.extractEnergy((int) placed, false);
        }
    }

    /** Pushes from my network into the neighbour cable's network (a red OUTPUT one-way jump). */
    private void pushIntoNetwork(FluxiteCableBlockEntity other) {
        long available = Math.min(networkStored(), networkOutBudget());
        if (available <= 0) return;
        long receives = other.pushCapacity();
        long want = Math.min(available, receives);
        if (want <= 0) return;
        long pulled = pullFromNetwork(want, false);
        if (pulled <= 0) return;
        other.pushToNetwork(pulled, false);
    }

    /** Pulls from the neighbour cable's network into mine (a blue INPUT one-way jump). */
    private void pullFromNeighbourNetwork(FluxiteCableBlockEntity other) {
        long sendable = other.networkStored(); // other's whole cluster
        long canSend = other.networkOutBudget();
        long available = Math.min(sendable, canSend);
        if (available <= 0) return;
        long weAccept = Math.min(networkCapacity() - networkStored(), networkInBudget());
        long want = Math.min(available, weAccept);
        if (want <= 0) return;
        long pulled = other.pullFromNetwork(want, false);
        if (pulled <= 0) return;
        pushToNetwork(pulled, false);
    }

    private long pushCapacity() {
        return Math.min(networkCapacity() - networkStored(), networkInBudget());
    }

    // ─── Energy readout (network total, like the receiver's structure) ────────

    @Override
    public long getEnergyStoredLong() {
        return networkStored();
    }

    @Override
    public long getMaxEnergyStoredLong() {
        return networkCapacity();
    }

    // ─── GeoBlockEntity - static model, no controllers ────────────────────────

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ─── Persistence + client sync ────────────────────────────────────────────

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        int[] faceModes = new int[6];
        for (Direction direction : Direction.values()) {
            faceModes[direction.get3DDataValue()] = faces.get(direction).ordinal();
        }
        tag.putIntArray("Faces", faceModes);
        tag.putLong("StoredEnergy", storedEnergy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int[] faceModes = tag.getIntArray("Faces");
        for (Direction direction : Direction.values()) {
            int index = direction.get3DDataValue();
            if (index < faceModes.length) {
                faces.put(direction, CableFaceMode.values()[faceModes[index]]);
            }
        }
        storedEnergy = tag.getLong("StoredEnergy");
        topologyVersion++;
        cachedNetworkData = null;
    }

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
    }
}