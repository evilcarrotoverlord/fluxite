package com.fluxite.block;

import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.util.Dirs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.Queue;
import java.util.Set;

/** Holds no energy and provides none: it only adds to the receiver structure's capacity when
 *  placed directly under the receiver or one of its collector extenders (see
 *  ReceiverBlockEntity#refreshStructureCapacity). GeoBlockEntity is only for the static
 *  capacitor.geo.json model. */
public class BaseCapacitorBlockEntity extends BlockEntity implements IEnergyStorage, IEnergyStorageLong, GeoBlockEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** Capacity this capacitor contributes to a collector it's chained to. */
    public static final long BASE_CAPACITY = 1_000_000_000L;

    /** Single upgrade bay: a StorageUpgradeItem here adds to this capacitor's capacity
     *  contribution, on the same UpgradeTiers formula the Assembler's battery slot uses.
     *  Swapped by right-clicking the block, no GUI. */
    public final ItemStackHandler upgradeHandler = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof StorageUpgradeItem;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    public BaseCapacitorBlockEntity(BlockPos pos, BlockState blockState) {
        this(com.fluxite.registry.ModBlockEntities.CAPACITOR_BE.get(), pos, blockState);
    }

    /** Subclass constructor: lets the infused capacitor (and any future capacitor variant)
     *  register under its own block-entity type while inheriting all the logic. */
    protected BaseCapacitorBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> blockEntityType,
                                       BlockPos pos, BlockState blockState) {
        super(blockEntityType, pos, blockState);
    }

    public long getUpgradeBonus() {
        ItemStack stack = upgradeHandler.getStackInSlot(0);
        if (stack.getItem() instanceof StorageUpgradeItem upgrade) {
            return UpgradeTiers.storageForStack(upgrade.getTier(), stack.getCount());
        }
        return 0L;
    }

    public long getCapacity() {
        return BASE_CAPACITY + getUpgradeBonus();
    }

    /** Client-side glow driven by the renderer (never synced/serialized): ramps 0..1
     *  while the receiver beam is charging and drains back to 0 at the same 2%/s. */
    public float clientGlow = 0f;
    public float glowLastTime = Float.NaN;

    /** Cached multiblock role bone name + yaw for rendering. */
    private String cachedRole = "single";
    private int cachedRoleTick = -1;
    private int cachedYaw = 0;
    private boolean cachedMirror = false;
    private int cachedPitch = 0;
    private int cachedRoll = 0;

    public String getMultiblockRole() {
        if (level == null) return "single";
        int tick = (int) level.getGameTime();
        if (tick != cachedRoleTick) {
            cachedRoleTick = tick;
            cachedRole = CapacitorMultiblock.role(level, worldPosition);
            cachedYaw = CapacitorMultiblock.yaw(level, worldPosition);
            cachedMirror = CapacitorMultiblock.mirror(level, worldPosition);
            cachedPitch = CapacitorMultiblock.pitch(level, worldPosition);
            cachedRoll = CapacitorMultiblock.roll(level, worldPosition);
        }
        return cachedRole;
    }

    public int getMultiblockYaw() {
        if (level == null) return 0;
        int tick = (int) level.getGameTime();
        if (tick != cachedRoleTick) getMultiblockRole();
        return cachedYaw;
    }

    public boolean getMultiblockMirror() {
        if (level == null) return false;
        int tick = (int) level.getGameTime();
        if (tick != cachedRoleTick) getMultiblockRole();
        return cachedMirror;
    }

    public int getMultiblockPitch() {
        if (level == null) return 0;
        int tick = (int) level.getGameTime();
        if (tick != cachedRoleTick) getMultiblockRole();
        return cachedPitch;
    }

    public int getMultiblockRoll() {
        if (level == null) return 0;
        int tick = (int) level.getGameTime();
        if (tick != cachedRoleTick) getMultiblockRole();
        return cachedRoll;
    }

    /** Cache for isActive, recomputed at most once per game tick. */
    private boolean cachedActive;
    private int cachedActiveTick = -1;

    /** Connected collector, resolved at most once per game tick and shared by the glow check
     *  plus all four energy readouts (overlay/capability queries can arrive every frame). */
    private ReceiverBlockEntity cachedCollector;
    private long cachedCollectorTick = -1L;

    private ReceiverBlockEntity collector() {
        if (level == null) return null;
        long tick = level.getGameTime();
        if (tick != cachedCollectorTick) {
            cachedCollectorTick = tick;
            cachedCollector = findConnectedCollector();
        }
        return cachedCollector;
    }

    /** Walks outward through adjacent capacitors and collector extenders (the same adjacency
     *  rule ReceiverBlockEntity's chain-walk uses) looking for the collector this one is
     *  hooked to; null if none. */
    private ReceiverBlockEntity findConnectedCollector() {
        if (level == null) return null;
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new LinkedList<>();
        queue.add(worldPosition);
        visited.add(worldPosition);

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            for (Direction direction : Dirs.ALL) {
                BlockPos neighborPos = current.relative(direction);
                if (!visited.add(neighborPos)) continue;
                var be = level.getBlockEntity(neighborPos);
                if (be instanceof ReceiverBlockEntity receiver) {
                    return receiver;
                } else if (be instanceof BaseCapacitorBlockEntity || be instanceof CollectorExtenderBlockEntity) {
                    queue.add(neighborPos);
                }
            }
        }
        return null;
    }

    /** Public accessor for the receiver this capacitor is chained to (if any). */
    public ReceiverBlockEntity getConnectedReceiver() {
        return collector();
    }

    /** True on the client when this capacitor is chained to a receiver that is currently
     *  charging (used by the renderer to glow the fins). */
    public boolean isActive() {
        if (level == null) return false;
        int tick = (int) level.getGameTime();
        if (tick != cachedActiveTick) {
            cachedActiveTick = tick;
            ReceiverBlockEntity receiver = collector();
            cachedActive = receiver != null && receiver.charging;
        }
        return cachedActive;
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return 0;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        // Capacitors never supply power - only transformers can pull from the structure.
        return 0;
    }

    @Override
    public int getEnergyStored() {
        ReceiverBlockEntity collector = collector();
        return collector != null ? collector.getEnergyStored() : 0;
    }

    @Override
    public int getMaxEnergyStored() {
        ReceiverBlockEntity collector = collector();
        return collector != null ? collector.getMaxEnergyStored() : 0;
    }

    @Override
    public long getEnergyStoredLong() {
        ReceiverBlockEntity collector = collector();
        return collector != null ? collector.getEnergyStoredLong() : 0;
    }

    @Override
    public long getMaxEnergyStoredLong() {
        ReceiverBlockEntity collector = collector();
        return collector != null ? collector.getMaxEnergyStoredLong() : 0;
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
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("UpgradeSlot", upgradeHandler.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("UpgradeSlot")) {
            upgradeHandler.deserializeNBT(registries, tag.getCompound("UpgradeSlot"));
        }
    }
}
