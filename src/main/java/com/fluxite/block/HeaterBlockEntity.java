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
        if (powered) {
            be.storedEnergy -= cost;
            int r = be.radius;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > r * r) continue;
                    // raycast the column top-to-bottom
                    for (int dy = -r; dy <= r; dy++) {
                        BlockPos target = pos.offset(dx, dy, dz);
                        if (level.getBlockState(target).is(Blocks.SNOW)) {
                            level.setBlock(target, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        }
                    }
                }
            }
        }
        boolean lit = powered;
        if (state.getValue(HeaterBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(HeaterBlock.LIT, lit), Block.UPDATE_ALL);
        }
        be.setChanged();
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