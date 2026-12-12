package com.fluxite.block;

import com.fluxite.data.BatteryData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.BatteryEnergyStorage;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.inventory.BatteryItemHandler;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.menu.BatteryMenu;
import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** GE storage battery. Holds BASE_CAPACITY (10M) FE plus whatever the storage-cell slot adds
 *  (see getMaxEnergyStoredLong). Every touching battery forms one multiblock: its faces are
 *  internal, its energy is pooled, and every member reports the structure-wide fill. Each external
 *  face is a port whose mode decides how energy moves (BatteryFaceMode): DISABLED = off, NEUTRAL =
 *  pulls in and pushes out to whatever touches it, PUSH = exports only, PULL = imports only. Every
 *  enabled face moves at most 1% of current capacity per game tick, in either direction. Things
 *  placed in the charge slot get topped up first, remaining energy then goes to neighbour faces.
 *  Breaking the block pops one item that keeps energy + contents but resets the face config to
 *  NEUTRAL (see toData). */
public class FluxiteBatteryBlockEntity extends BlockEntity implements IEnergyStorageLong, MenuProvider, GeoBlockEntity {

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public static final int STORAGE_UPGRADE_SLOT = 0;
    public static final int CHARGE_SLOT = 1;
    public static final int SLOT_COUNT = 2;

    /** Built-in storage; the storage-cell slot adds upgrade capacity on top. */
    public static final long BASE_CAPACITY = 10_000_000L;
    /** Fraction of capacity each enabled face may move per game tick (1%). */
    public static final double TRANSFER_FRACTION = 0.01;

    private final EnumMap<Direction, BatteryFaceMode> faces = new EnumMap<>(Direction.class);

    private final BatteryItemHandler itemHandler = new BatteryItemHandler(this);
    private final BatteryEnergyStorage energyStorage = new BatteryEnergyStorage(this);

    private long storedEnergy = 0L;

	/** Cached frame mask resolved from the six face neighbours; -1 until the first resolve. */
	private int frameEdges = -1;
	private int frameCorners = -1;
	/** False until the server resolves the frame once after load/placement; transient, not saved. */
	private boolean frameResolved;

    /** Net FE that moved during the completed tick (+receive, -send); drives the GUI's transfer
     *  readout. Synced to clients through the regular energy block-update packets. */
    private long lastTickFlow = 0L;

    /** Tick counter spacing out the battery-cluster equalization scans. */
    private int shareTimer = 0;
    private boolean tickDirty = false;

    /** Cached cluster membership - rebuilt when a neighbour changes or the share interval elapses. */
    private List<FluxiteBatteryBlockEntity> cachedCluster = List.of();
    private long cachedClusterTick = -1L;
    private boolean clusterDirty = true;

    /** Whole-multiblock totals, synced to clients so the bar, Jade and CC read one structure value. */
    private long clusterStored = 0L;
    private long clusterCapacity = 0L;
    private int clusterSize = 1;

    public FluxiteBatteryBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.FLUXITE_BATTERY.get(), pos, blockState);
        for (Direction direction : Direction.values()) {
            faces.put(direction, BatteryFaceMode.NEUTRAL);
        }
    }

    // ---------------------------------------------------------------
    // Faces
    // ---------------------------------------------------------------

    public BatteryFaceMode getFace(Direction direction) {
        return faces.get(direction);
    }

    /** True when a battery sits on that side: the two are one multiblock, so the face is internal
     *  (always pooled, never user-configured or pushed/pulled on). */
    public boolean isInternalFace(Direction direction) {
        return level != null
                && level.getBlockEntity(worldPosition.relative(direction)) instanceof FluxiteBatteryBlockEntity;
    }

    /** Menu click: advance (or reverse, when right-clicked) the face's mode and sync it to
     *  tracking clients so the model/renderer react immediately. Internal battery faces are locked. */
    public void cycleFace(Direction direction, boolean reverse) {
        if (isInternalFace(direction)) return;
        faces.put(direction, reverse ? getFace(direction).previous() : getFace(direction).next());
        clusterDirty = true;
        setChangedAndSync();
    }

    public void syncToClients() {
        BlockEntitySync.syncToClients(this);
    }

    // ---------------------------------------------------------------
    // Upgrades / energy accessors
    // ---------------------------------------------------------------

    /** Total capacity: 10M base, multiplied (never replaced) by the storage-cell stack when an
     *  upgrade is installed - see UpgradeTiers#batteryCapacityFor. */
    @Override
    public long getMaxEnergyStoredLong() {
        ItemStack storageStack = itemHandler.getStackInSlot(STORAGE_UPGRADE_SLOT);
        long capacity = BASE_CAPACITY;
        if (storageStack.getItem() instanceof StorageUpgradeItem upgrade) {
            capacity = UpgradeTiers.batteryCapacityFor(BASE_CAPACITY, upgrade.getTier(), storageStack.getCount());
        }
        return capacity;
    }

    @Override
    public long getEnergyStoredLong() {
        return Math.min(storedEnergy, getMaxEnergyStoredLong());
    }

    /** Public: called by BatteryEnergyStorage (another package) and this class's own tick logic. */
    public void setEnergyStoredLong(long value) {
        long clamped = Math.max(0L, Math.min(value, getMaxEnergyStoredLong()));
        if (clamped != storedEnergy) {
            storedEnergy = clamped;
            setChangedAndSync();
        }
    }

    /** 1% of current capacity per tick, clamped to at least 1. */
    public long getTransferRatePerTick() {
        return transferRateFor(getMaxEnergyStoredLong());
    }

    private static long transferRateFor(long max) {
        return Math.max(1L, Math.round(max * TRANSFER_FRACTION));
    }

    /** 0.0 - 1.0 fill of the whole connected multiblock, so every member's bar reads the same. */
    public float getChargeFraction() {
        long max = clusterCapacity > 0 ? clusterCapacity : getMaxEnergyStoredLong();
        if (max <= 0) return 0.0f;
        long stored = clusterCapacity > 0 ? clusterStored : getEnergyStoredLong();
        return (float) Math.max(0.0, Math.min(1.0, (double) stored / (double) max));
    }

	/** Visible edge/corner bits resolved by {@link BatteryFrameResolver}. */
	public int getFrameEdges() {
		return frameEdges < 0 ? BatteryFrameResolver.ALL_EDGES : frameEdges;
	}

	public int getFrameCorners() {
		return frameCorners < 0 ? BatteryFrameResolver.ALL_CORNERS : frameCorners;
	}

	/** Re-resolves the frame and syncs only when a bone's visibility actually changed. */
	public void refreshFrame() {
		if (level == null || level.isClientSide) return;
		clusterDirty = true;
		frameResolved = true;
		BatteryFrameResolver.Frame frame = BatteryFrameResolver.resolve(level, worldPosition);
		if (frame.edges() == frameEdges && frame.corners() == frameCorners) return;
		frameEdges = frame.edges();
		frameCorners = frame.corners();
		syncToClients();
	}

    public int getStorageTier() {
        ItemStack stack = itemHandler.getStackInSlot(STORAGE_UPGRADE_SLOT);
        if (stack.getItem() instanceof StorageUpgradeItem upgrade) return upgrade.getTier();
        return -1;
    }

    public BatteryItemHandler getItemHandler() {
        return itemHandler;
    }

    public IEnergyStorage getEnergyStorage() {
        return energyStorage;
    }

    /** Jade/CC helper: stored + capacity of the whole connected battery multiblock. Clients read
     *  the synced totals; the server rescans lazily so the value is always current. */
    public long[] getClusterEnergyStats() {
        if (level == null || level.isClientSide) {
            long capacity = clusterCapacity > 0 ? clusterCapacity : getMaxEnergyStoredLong();
            long stored = clusterCapacity > 0 ? Math.min(clusterStored, capacity) : Math.min(storedEnergy, capacity);
            return new long[]{stored, capacity};
        }
        if (clusterDirty || clusterCapacity <= 0) refreshClusterStats();
        return new long[]{clusterStored, clusterCapacity};
    }

    /** CC/Jade helper: number of batteries in the connected multiblock (1 when alone). */
    public int getClusterSize() {
        if (level == null || level.isClientSide) return Math.max(1, clusterSize);
        if (clusterDirty || clusterCapacity <= 0) refreshClusterStats();
        return Math.max(1, clusterSize);
    }

    /** Fresh flood fill over every touching battery (any face), including this one. */
    private List<FluxiteBatteryBlockEntity> scanCluster() {
        List<FluxiteBatteryBlockEntity> cluster = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> frontier = new ArrayDeque<>();
        frontier.push(getBlockPos());
        visited.add(getBlockPos());
        while (!frontier.isEmpty()) {
            BlockPos current = frontier.pop();
            if (!(level.getBlockEntity(current) instanceof FluxiteBatteryBlockEntity battery)) continue;
            cluster.add(battery);
            for (Direction direction : Direction.values()) {
                BlockPos neighborPos = current.relative(direction);
                if (!visited.add(neighborPos)) continue;
                if (level.getBlockEntity(neighborPos) instanceof FluxiteBatteryBlockEntity) {
                    frontier.push(neighborPos);
                }
            }
        }
        return cluster;
    }

    /** Rescans membership when dirty, then rewrites the synced whole-structure totals. */
    private void refreshClusterStats() {
        if (clusterDirty || cachedCluster.isEmpty()) {
            cachedCluster = scanCluster();
            cachedClusterTick = level.getGameTime();
            clusterDirty = false;
        }
        long stored = 0L;
        long capacity = 0L;
        for (FluxiteBatteryBlockEntity battery : cachedCluster) {
            long own = battery.getMaxEnergyStoredLong();
            capacity += own;
            stored += Math.min(battery.storedEnergy, own);
        }
        int size = Math.max(1, cachedCluster.size());
        if (stored != clusterStored || capacity != clusterCapacity || size != clusterSize) {
            clusterStored = stored;
            clusterCapacity = capacity;
            clusterSize = size;
            markTickDirty();
        }
    }

    // ---------------------------------------------------------------
    // Ticking / energy movement
    // ---------------------------------------------------------------

    public static void serverTick(Level level, BlockPos pos, BlockState state, FluxiteBatteryBlockEntity be) {
        be.tick(level, pos);
    }

    private void tick(Level level, BlockPos pos) {
		if (!frameResolved) {
			// Force a fresh resolve once per load so saved masks never outlive a changed neighbour chunk.
			frameEdges = -1;
			frameCorners = -1;
			refreshFrame();
		}
        tickDirty = false;
        shareWithNeighbors();
        // Measure flow after the internal redistribution so pooling never reads as a transfer spike.
        long before = storedEnergy;
        long max = getMaxEnergyStoredLong();
        long rate = transferRateFor(max);
        chargeHeldItem(rate);

        for (Direction direction : Direction.values()) {
            if (isInternalFace(direction)) continue;
            BatteryFaceMode mode = getFace(direction);
            if (mode == BatteryFaceMode.DISABLED) continue;
            if (mode == BatteryFaceMode.PULL || mode == BatteryFaceMode.NEUTRAL) {
                pullIn(level, pos, direction, max, rate);
            }
            if (mode == BatteryFaceMode.PUSH || mode == BatteryFaceMode.NEUTRAL) {
                pushOut(level, pos, direction, rate);
            }
        }

        lastTickFlow = storedEnergy - before;
        refreshClusterStats();
        if (tickDirty) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            tickDirty = false;
        }
    }

    /** How often (in ticks) a connected battery multiblock re-equalizes. */
    private static final int SHARE_INTERVAL = 10;

    /** Every touching battery is one shared storage cell: every few ticks the multiblock's total
     *  energy is redistributed proportionally to each member's own capacity, so charging any member
     *  spreads through the whole group. Each battery still only contributes its own base capacity x
     *  upgrade multiplier (getMaxEnergyStoredLong). The synced totals drive the bar/Jade/CC fill so
     *  the display never twitches between redistributions. Runs before the face ports, so inbound
     *  energy balances across the group before it is pushed out the external PUSH faces. */
    private void shareWithNeighbors() {
        if (level == null || level.isClientSide) return;
        shareTimer++;
        boolean due = shareTimer >= SHARE_INTERVAL;
        if (!clusterDirty && !due) return;
        shareTimer = 0;

        List<FluxiteBatteryBlockEntity> cluster = scanCluster();
        cachedCluster = cluster;
        cachedClusterTick = level.getGameTime();
        clusterDirty = false;

        if (cluster.size() < 2) return;

        long total = 0;
        long totalCapacity = 0;
        for (FluxiteBatteryBlockEntity battery : cluster) {
            long capacity = battery.getMaxEnergyStoredLong();
            total += Math.min(battery.storedEnergy, capacity);
            totalCapacity += capacity;
        }
        if (totalCapacity <= 0) return;

        long assigned = 0;
        for (int i = 0; i < cluster.size() - 1; i++) {
            FluxiteBatteryBlockEntity member = cluster.get(i);
            long capacity = member.getMaxEnergyStoredLong();
            long allocation = (long) ((double) capacity * (double) total / (double) totalCapacity);
            allocation = Math.max(0L, Math.min(allocation, capacity));
            if (allocation != member.storedEnergy) {
                member.storedEnergy = allocation;
                if (member == this) markTickDirty();
                else member.setChanged();
            }
            assigned += allocation;
        }
        FluxiteBatteryBlockEntity last = cluster.get(cluster.size() - 1);
        long remainder = Math.max(0L, total - assigned);
        long lastEnergy = Math.min(remainder, last.getMaxEnergyStoredLong());
        if (lastEnergy != last.storedEnergy) {
            last.storedEnergy = lastEnergy;
            if (last == this) markTickDirty();
            else last.setChanged();
        }
    }

    /** Net FE that entered (+) or left (-) during the last tick, for the GUI transfer readout. */
    public long getLastTickFlow() {
        return lastTickFlow;
    }

    /** Tops up anything in the charge slot that exposes an item energy-storage capability. */
    private void chargeHeldItem(long rate) {
        if (storedEnergy <= 0) return;
        ItemStack stack = itemHandler.getStackInSlot(CHARGE_SLOT);
        if (stack.isEmpty()) return;

        IEnergyStorage itemEnergy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (itemEnergy == null || !itemEnergy.canReceive()) return;

        int toSend = (int) Math.min(rate, Math.min(storedEnergy, Integer.MAX_VALUE));
        int accepted = itemEnergy.receiveEnergy(toSend, false);
        if (accepted > 0) {
            storedEnergy -= accepted;
            markTickDirty();
        }
    }

    /** Pushes stored FE out through the given face to any adjacent energy-accepting block. */
    private void pushOut(Level level, BlockPos pos, Direction direction, long rate) {
        if (storedEnergy <= 0) return;
        IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos.relative(direction), direction.getOpposite());
        if (target == null || !target.canReceive()) return;

        long want = Math.min(Math.min(storedEnergy, rate), Integer.MAX_VALUE);
        int accepted = target.receiveEnergy((int) want, true);
        if (accepted <= 0) return;
        target.receiveEnergy(accepted, false);
        storedEnergy -= accepted;
        markTickDirty();
    }

    /** Pulls energy in through the given face from any adjacent energy-supplying block. */
    private void pullIn(Level level, BlockPos pos, Direction direction, long max, long rate) {
        IEnergyStorage source = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos.relative(direction), direction.getOpposite());
        if (source == null || !source.canExtract()) return;

        if (storedEnergy >= max) return;
        long room = max - storedEnergy;
        long want = Math.min(Math.min(room, rate), Integer.MAX_VALUE);
        int extracted = source.extractEnergy((int) want, true);
        if (extracted <= 0) return;
        source.extractEnergy(extracted, false);
        storedEnergy += extracted;
        markTickDirty();
    }

    private void markTickDirty() {
        setChanged();
        tickDirty = true;
    }

    private void setChangedAndSync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // ---------------------------------------------------------------
    // Persistence: item drop carries everything (no loot table - onRemove pops one item)
    // ---------------------------------------------------------------

    /** Contents the block item carries when the battery is broken (or creative-picked): energy and
     *  the two slots survive, but the per-face side config is deliberately NOT saved any more - a
     *  picked-up battery always re-places with all six faces back at NEUTRAL, so the face setup is
     *  never accidentally carried between locations. */
    public BatteryData toData() {
        int[] modes = new int[6];
        for (Direction direction : Direction.values()) {
            modes[direction.get3DDataValue()] = BatteryFaceMode.NEUTRAL.ordinal();
        }
        NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = itemHandler.getStackInSlot(i);
            if (!stack.isEmpty()) items.set(i, stack.copy());
        }
        return new BatteryData(storedEnergy, items, modes);
    }

    public void loadFromData(BatteryData data) {
        List<ItemStack> items = data.items();
        for (int i = 0; i < SLOT_COUNT && i < items.size(); i++) {
            itemHandler.setStackInSlot(i, items.get(i).copy());
        }
        storedEnergy = data.energy();
        int[] modes = data.faces();
        for (Direction direction : Direction.values()) {
            int index = direction.get3DDataValue();
            if (index < modes.length && index >= 0) {
                int ordinal = modes[index];
                if (ordinal >= 0 && ordinal < BatteryFaceMode.values().length) {
                    faces.put(direction, BatteryFaceMode.values()[ordinal]);
                }
            }
        }
    }

    // ---------------------------------------------------------------
    // NBT + client sync
    // ---------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", itemHandler.serializeNBT(registries));
        tag.putLong("Energy", storedEnergy);
        tag.putLong("Flow", lastTickFlow);
        int[] modes = new int[6];
        for (Direction direction : Direction.values()) {
            modes[direction.get3DDataValue()] = getFace(direction).ordinal();
        }
        tag.putIntArray("Faces", modes);
		tag.putInt("FrameEdges", frameEdges);
		tag.putInt("FrameCorners", frameCorners);
		tag.putLong("ClusterStored", clusterStored);
		tag.putLong("ClusterCapacity", clusterCapacity);
		tag.putInt("ClusterSize", clusterSize);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Items")) itemHandler.deserializeNBT(registries, tag.getCompound("Items"));
        storedEnergy = tag.getLong("Energy");
        lastTickFlow = tag.getLong("Flow");
		frameEdges = tag.contains("FrameEdges") ? tag.getInt("FrameEdges") : -1;
		frameCorners = tag.contains("FrameCorners") ? tag.getInt("FrameCorners") : -1;
		frameResolved = false;
        int[] modes = tag.getIntArray("Faces");
        if (modes.length == 6) {
            for (Direction direction : Direction.values()) {
                int ordinal = modes[direction.get3DDataValue()];
                if (ordinal >= 0 && ordinal < BatteryFaceMode.values().length) {
                    faces.put(direction, BatteryFaceMode.values()[ordinal]);
                }
            }
        }
        cachedCluster = List.of();
        cachedClusterTick = -1L;
        clusterDirty = true;
        clusterStored = tag.contains("ClusterStored") ? tag.getLong("ClusterStored") : 0L;
        clusterCapacity = tag.contains("ClusterCapacity") ? tag.getLong("ClusterCapacity") : 0L;
        clusterSize = tag.contains("ClusterSize") ? Math.max(1, tag.getInt("ClusterSize")) : 1;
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

    // ---------------------------------------------------------------
    // GeoBlockEntity - static model, no controllers
    // ---------------------------------------------------------------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ---------------------------------------------------------------
    // Menu
    // ---------------------------------------------------------------

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.battery");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new BatteryMenu(containerId, playerInventory, this);
    }
}