package com.fluxite.block;

import com.fluxite.block.BlockEntitySync;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.block.FluxiteCableBlock;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.Queue;
import java.util.Set;

/** The only energy outlet of a receiver structure: walks through adjacent transformers,
 *  collector extenders and capacitors to find the receiver, then draws from it through the
 *  receiver's per-tick structure budget (no per-transformer cap of its own). No storage of
 *  its own. Renders via geo/transformer.geo.json, rotated so its model-south side (the
 *  back) touches the connected block. */
public class TransformerBlockEntity extends BlockEntity implements IEnergyStorage, IEnergyStorageLong, GeoBlockEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** Energy actually pushed out last server tick; synced to clients (at most every 10
     *  ticks) so the renderer can scale the radiator glow. Persisted in chunk data. */
    public long lastExported = 0L;

    private long lastSyncedExport = Long.MIN_VALUE;
    private int syncCooldown = 0;

    /** Client-side glow state driven by the renderer (never synced/serialized). */
    public float clientGlow = 0f;
    public float glowLastTime = Float.NaN;

    /** Cached receiver reference - invalidated on structure changes. */
    @Nullable
    private ReceiverBlockEntity cachedReceiver;
    private long cachedReceiverTick = -1L;

    public TransformerBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.TRANSFORMER_BE.get(), pos, blockState);
    }

    /** Call when neighbor structure changes to force receiver re-discovery. */
    public void invalidateReceiverCache() {
        cachedReceiver = null;
        cachedReceiverTick = -1L;
    }

    public void syncToClients() {
        BlockEntitySync.syncToClients(this);
    }

    /** The direction the energy bone points out of: the model's -Z side, which in world space is
     *  opposite {@link TransformerBlock#FACING} (FACING points at the connected device). A link needs
     *  a fluxite cable or any other block that accepts energy directly in front of that side. */
    @Nullable
    public Direction getCableLink() {
        if (level == null) return null;
        Direction direction = getBlockState().getValue(TransformerBlock.FACING).getOpposite();
        BlockPos neighborPos = worldPosition.relative(direction);
        if (level.getBlockState(neighborPos).getBlock() instanceof FluxiteCableBlock) {
            return direction;
        }
        if (level.getBlockEntity(neighborPos) instanceof FluxiteBatteryBlockEntity) {
            return direction;
        }
        var target = level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, direction.getOpposite());
        if (target != null && target.canReceive()) {
            return direction;
        }
        return null;
    }

    /** Finds the receiver this transformer is attached to by moving through adjacent
     *  transformers, collector extenders and capacitors; null if not hooked up. */
    @Nullable
    private ReceiverBlockEntity findReceiver() {
        if (level == null) return null;
        long tick = level.getGameTime();
        if (tick == cachedReceiverTick && cachedReceiver != null) {
            // Verify the cached receiver is still valid (still connected)
            if (isReceiverStillConnected(cachedReceiver)) {
                return cachedReceiver;
            }
        }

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
                if (be instanceof ReceiverBlockEntity receiver) {
                    cachedReceiver = receiver;
                    cachedReceiverTick = tick;
                    return receiver;
                } else if (be instanceof TransformerBlockEntity
                        || be instanceof CollectorExtenderBlockEntity
                        || be instanceof BaseCapacitorBlockEntity) {
                    queue.add(neighborPos);
                }
            }
        }
        cachedReceiver = null;
        cachedReceiverTick = tick;
        return null;
    }

    /** Checks if the cached receiver is still connected through the structure. */
    private boolean isReceiverStillConnected(ReceiverBlockEntity receiver) {
        if (level == null) return false;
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
                if (be == receiver) {
                    return true;
                } else if (be instanceof TransformerBlockEntity
                        || be instanceof CollectorExtenderBlockEntity
                        || be instanceof BaseCapacitorBlockEntity) {
                    queue.add(neighborPos);
                }
            }
        }
        return false;
    }

    /** Pulls from the attached receiver through its per-tick structure budget. */
    public long pullEnergy(long maxExtract, boolean simulate) {
        ReceiverBlockEntity receiver = findReceiver();
        if (receiver == null) return 0L;
        return receiver.pullEnergy(maxExtract, simulate);
    }

    /** Actively pushes energy out of the structure into any adjacent external energy
     *  acceptor. The pull still runs through the receiver's per-tick structure budget, and
     *  whatever is actually exported is tracked for the client-side radiator glow. */
    public static void tick(Level level, BlockPos pos, BlockState state, TransformerBlockEntity blockEntity) {
        if (level.isClientSide()) return;

        ReceiverBlockEntity receiver = blockEntity.findReceiver();
        long available = receiver != null ? receiver.pullEnergy(Long.MAX_VALUE, true) : 0L;
        long exported = 0L;
        if (available > 0) {
            for (Direction direction : Direction.values()) {
                BlockPos neighborPos = pos.relative(direction);
                var neighborBe = level.getBlockEntity(neighborPos);
                if (neighborBe instanceof ReceiverBlockEntity || neighborBe instanceof TransformerBlockEntity
                        || neighborBe instanceof CollectorExtenderBlockEntity || neighborBe instanceof BaseCapacitorBlockEntity) {
                    continue; // never push into our own structure
                }
                var target = level.getCapability(Capabilities.EnergyStorage.BLOCK,
                        neighborPos, direction.getOpposite());
                if (target == null || !target.canReceive()) continue;

                int accepted = target.receiveEnergy((int) Math.min(available, Integer.MAX_VALUE), true);
                if (accepted <= 0) continue;

                long pulled = receiver.pullEnergy(accepted, false);
                if (pulled <= 0) break;
                target.receiveEnergy((int) pulled, false);
                exported += pulled;
                available -= pulled;
                if (available <= 0) break;
            }
        }

        blockEntity.lastExported = exported;
        if (exported != blockEntity.lastSyncedExport) {
            if (blockEntity.syncCooldown-- <= 0) {
                blockEntity.syncCooldown = 10;
                blockEntity.lastSyncedExport = exported;
                blockEntity.syncToClients();
            }
        }
    }

    // ─── IEnergyStorage - what external cables/machines see ─────────────────────

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return 0;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        long pulled = pullEnergy(maxExtract, simulate);
        return (int) Math.min(pulled, (long) maxExtract);
    }

    @Override
    public int getEnergyStored() {
        ReceiverBlockEntity receiver = findReceiver();
        return receiver != null ? receiver.getEnergyStored() : 0;
    }

    @Override
    public int getMaxEnergyStored() {
        ReceiverBlockEntity receiver = findReceiver();
        return receiver != null ? receiver.getMaxEnergyStored() : 0;
    }

    @Override
    public long getEnergyStoredLong() {
        ReceiverBlockEntity receiver = findReceiver();
        return receiver != null ? receiver.getEnergyStoredLong() : 0;
    }

    @Override
    public long getMaxEnergyStoredLong() {
        ReceiverBlockEntity receiver = findReceiver();
        return receiver != null ? receiver.getMaxEnergyStoredLong() : 0;
    }

    @Override
    public boolean canExtract() {
        return true;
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
        tag.putLong("LastExported", lastExported);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        lastExported = tag.getLong("LastExported");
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
