package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.neoforged.neoforge.energy.IEnergyStorage;

public class HeaterBlockEntity extends BlockEntity implements MenuProvider, IEnergyStorage, software.bernie.geckolib.animatable.GeoBlockEntity {

    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache cache = software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);
    public int radius = 16;
    public long storedEnergy = 0;
    public static final long CAPACITY = 1_000_000L;
    public static final long BASE_CONSUMPTION = 1000L;

    // Snow melt is spread across ticks so the cost per tick stays bounded instead of
    // scanning the whole cylinder (up to ~209k blocks at radius 32) every tick.
    private static final int SCAN_COLUMNS_PER_TICK = 64;
    // Per-column surface Y is cached so the scan can skip the empty sky above each column.
    // Rebuilt about once a minute, spread across normal passes so no tick does the full work.
    private static final long TOP_CACHE_REFRESH_TICKS = 1200L;
    private static final int NO_SURFACE = Integer.MIN_VALUE;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private final BlockPos.MutableBlockPos scanPos = new BlockPos.MutableBlockPos();
    private int scanDx;
    private int scanDz;
    private int scanRadius = -1;
    private int[] columnTop;
    private boolean refreshingTopCache = true;
    private long lastTopRefreshTick = Long.MIN_VALUE;

    public HeaterBlockEntity(BlockPos pos, BlockState state) {
        super(com.fluxite.registry.ModBlockEntities.HEATER_BE.get(), pos, state);
    }

    public long consumptionPerTick() {
        int extra = Math.max(0, radius - 16);
        double factor = 1.0 + 0.1 * extra;
        return Math.round(BASE_CONSUMPTION * factor);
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
        }
        boolean lit = powered;
        if (state.getValue(HeaterBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(HeaterBlock.LIT, lit), Block.UPDATE_ALL);
            changed = true;
        }
        if (changed) {
            be.setChanged();
        }
    }

    // Processes a fixed number of disc columns per call. Each column is scanned from its
    // cached surface down to the cylinder floor, skipping the empty sky above it. Any snow
    // sits at or below the topmost non-air block, so this is behavior-preserving. The cache
    // is rebuilt about once a minute, spread across normal passes.
    private void meltSnow(Level level, BlockPos origin) {
        int r = this.radius;
        if (r != this.scanRadius) {
            this.scanRadius = r;
            int size = r * 2 + 1;
            this.columnTop = new int[size * size];
            java.util.Arrays.fill(this.columnTop, NO_SURFACE);
            this.scanDx = -r;
            this.scanDz = -r;
            this.refreshingTopCache = true;
            this.lastTopRefreshTick = Long.MIN_VALUE;
        }
        long now = level.getGameTime();
        if (!this.refreshingTopCache && now - this.lastTopRefreshTick >= TOP_CACHE_REFRESH_TICKS) {
            this.refreshingTopCache = true;
        }
        int size = r * 2 + 1;
        int rSq = r * r;
        int minY = origin.getY() - r;
        int maxY = origin.getY() + r;
        int processed = 0;
        while (processed < SCAN_COLUMNS_PER_TICK) {
            if (this.scanDz > r) {
                this.scanDx = -r;
                this.scanDz = -r;
                if (this.refreshingTopCache) {
                    this.refreshingTopCache = false;
                    this.lastTopRefreshTick = now;
                }
                return;
            }
            int dx = this.scanDx;
            int dz = this.scanDz;
            if (++this.scanDx > r) {
                this.scanDx = -r;
                this.scanDz++;
            }
            if (dx * dx + dz * dz > rSq) continue;
            int x = origin.getX() + dx;
            int z = origin.getZ() + dz;
            int idx = (dx + r) * size + (dz + r);
            int top;
            if (this.refreshingTopCache) {
                top = this.computeTop(level, x, z, minY, maxY);
                this.columnTop[idx] = top;
            } else {
                top = this.columnTop[idx];
            }
            processed++;
            if (top == NO_SURFACE) continue;
            // +1 catches snow that fell after the cache was built; scanning through `top`
            // still melts snow under an overhang or canopy, since those are non-air too.
            int from = Math.min(maxY, top + 1);
            for (int y = from; y >= minY; y--) {
                this.scanPos.set(x, y, z);
                if (level.getBlockState(this.scanPos).getBlock() == Blocks.SNOW) {
                    level.setBlock(this.scanPos, AIR, Block.UPDATE_ALL);
                }
            }
        }
    }

    private int computeTop(Level level, int x, int z, int minY, int maxY) {
        for (int y = maxY; y >= minY; y--) {
            this.scanPos.set(x, y, z);
            if (!level.getBlockState(this.scanPos).isAir()) {
                return y;
            }
        }
        return NO_SURFACE;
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
        radius = tag.contains("Radius") ? tag.getInt("Radius") : 16;
    }
}