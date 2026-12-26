package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.energy.IEnergyStorage;

public class HeaterBlockEntity extends BlockEntity implements MenuProvider, IEnergyStorage, software.bernie.geckolib.animatable.GeoBlockEntity {

    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache cache = software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);
    public int radius = 16;
    public long storedEnergy = 0;
    public static final long CAPACITY = 1_000_000L;
    public static final long BASE_CONSUMPTION = 1000L;

    // Snow is found by starting at the MOTION_BLOCKING heightmap and checking down through the
    // heater's vertical range, so snow under roofs and trees is melted as well as open layers.
    private static final int SCAN_COLUMNS_PER_TICK = 128;
    // While it is not precipitating, snow can only appear from outside sources (player placed,
    // leftovers), so a full pass is enough every so often. During rain/snow passes run back to back.
    private static final long DRY_PASS_INTERVAL_TICKS = 400L;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private final BlockPos.MutableBlockPos scanPos = new BlockPos.MutableBlockPos();
    private int scanDx;
    private int scanDz;
    private int scanRadius = -1;
    private long nextPassTick = 0L;
    private int syncTicker;
    private boolean needsSync;

    public HeaterBlockEntity(BlockPos pos, BlockState state) {
        super(com.fluxite.registry.ModBlockEntities.HEATER_BE.get(), pos, state);
    }

    public long consumptionPerTick() {
        int extra = Math.max(0, radius - 16);
        double factor = 1.0 + 0.1 * extra;
        return Math.round(BASE_CONSUMPTION * factor);
    }

    public void setRadius(int newRadius) {
        int clamped = Math.max(16, Math.min(32, newRadius));
        if (this.radius == clamped) return;
        this.radius = clamped;
        setChanged();
        BlockEntitySync.syncToClients(this);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HeaterBlockEntity be) {
        if (level.isClientSide()) return;
        long cost = be.consumptionPerTick();
        boolean powered = be.storedEnergy >= cost;
        boolean changed = false;
        if (powered) {
            be.storedEnergy -= cost;
            be.meltSnow(level, pos);
            changed = true;
            be.needsSync = true;
        }
        boolean lit = powered;
        if (state.getValue(HeaterBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(HeaterBlock.LIT, lit), Block.UPDATE_ALL);
            changed = true;
        }
        if (changed) {
            be.setChanged();
        }
        if (powered || be.needsSync) {
            if (++be.syncTicker >= 20) {
                be.syncTicker = 0;
                be.needsSync = false;
                BlockEntitySync.syncToClients(be);
            }
        } else {
            be.syncTicker = 0;
        }
    }

    // Processes a fixed number of disc columns per call. Chunks that are not loaded are skipped
    // (never loaded or generated just for the heater), and the sweep pauses between passes while
    // it is dry.
    private void meltSnow(Level level, BlockPos origin) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        int r = this.radius;
        long now = level.getGameTime();
        if (r != this.scanRadius) {
            this.scanRadius = r;
            this.scanDx = -r;
            this.scanDz = -r;
            this.nextPassTick = 0L;
        }
        if (now < this.nextPassTick) return;
        int rSq = r * r;
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - r);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + r);
        int processed = 0;
        while (processed < SCAN_COLUMNS_PER_TICK) {
            if (this.scanDz > r) {
                this.scanDx = -r;
                this.scanDz = -r;
                this.nextPassTick = level.isRaining() ? 0L : now + DRY_PASS_INTERVAL_TICKS;
                return;
            }
            int dx = this.scanDx;
            int dz = this.scanDz;
            if (++this.scanDx > r) {
                this.scanDx = -r;
                this.scanDz++;
            }
            if (dx * dx + dz * dz > rSq) continue;
            processed++;
            int x = origin.getX() + dx;
            int z = origin.getZ() + dz;
            LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) continue;
            int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
            int from = Math.min(maxY, top + 1);
            for (int y = from; y >= minY; y--) {
                this.scanPos.set(x, y, z);
                if (chunk.getBlockState(this.scanPos).getBlock() == Blocks.SNOW) {
                    level.setBlock(this.scanPos, AIR, Block.UPDATE_ALL);
                }
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.heater");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new com.fluxite.menu.HeaterMenu(id, inv, this);
    }

    // IEnergyStorage
    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        int toReceive = (int) Math.min(CAPACITY - storedEnergy, maxReceive);
        if (!simulate) {
            storedEnergy += toReceive;
            if (toReceive > 0) needsSync = true;
            setChanged();
        }
        return toReceive;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
    }

    @Override
    public int getEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, storedEnergy);
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, CAPACITY);
    }

    @Override
    public boolean canExtract() {
        return false;
    }

    @Override
    public boolean canReceive() {
        return true;
    }

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public software.bernie.geckolib.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("Energy", storedEnergy);
        tag.putInt("Radius", radius);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        storedEnergy = tag.getLong("Energy");
        radius = tag.contains("Radius") ? Math.max(16, Math.min(32, tag.getInt("Radius"))) : 16;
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