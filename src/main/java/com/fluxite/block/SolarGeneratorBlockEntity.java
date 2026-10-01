package com.fluxite.block;

import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.SolarGeneratorEnergyStorage;
import com.fluxite.inventory.SolarGeneratorItemHandler;
import com.fluxite.item.DamageUpgradeItem;
import com.fluxite.menu.SolarGeneratorMenu;
import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class SolarGeneratorBlockEntity extends BaseGeneratorBlockEntity {

    public static final int POWER_UPGRADE_SLOT = 0;
    public static final int CHARGE_SLOT = 1;
    public static final int SLOT_COUNT = 2;

    public static final long BASE_GEN_PER_TICK = 100L;
    public static final long BASE_CAPACITY = 100_000L;

    public SolarGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SOLAR_GENERATOR.get(), pos, state);
        this.itemHandler = new SolarGeneratorItemHandler(this);
        this.energyStorage = new SolarGeneratorEnergyStorage(this);
    }

    @Override
    protected int getChargeSlot() {
        return CHARGE_SLOT;
    }

    @Override
    protected long getCapacity() {
        return BASE_CAPACITY;
    }

    private double genMultiplier() {
        ItemStack stack = itemHandler.getStackInSlot(POWER_UPGRADE_SLOT);
        if (stack.getItem() instanceof DamageUpgradeItem upgrade) {
            return UpgradeTiers.damageMultiplierForStack(upgrade.getTier(), stack.getCount());
        }
        return 1.0;
    }

    private double computeLightFactor(Level level, BlockPos pos) {
        if (!level.dimensionType().hasSkyLight()) return 0.0;
        if (!level.isDay()) return 0.0;
        BlockPos above = pos.above();
        if (!level.canSeeSky(above)) return 0.0;
        int rawSky = level.getBrightness(LightLayer.SKY, above);
        int darken = level.getSkyDarken();
        int effective = Math.max(0, rawSky - darken);
        return effective / 15.0;
    }

    @Override
    protected void tick(Level level, BlockPos pos, BlockState state) {
        double lightFactor = computeLightFactor(level, pos);
        double multiplier = genMultiplier();
        long generated = lightFactor > 0.0 ? Math.round(BASE_GEN_PER_TICK * lightFactor * multiplier) : 0L;

        long beforeEnergy = storedEnergy;
        long beforeGen = currentGenPerTick;

        currentGenPerTick = generated;
        if (generated > 0) {
            storedEnergy = Math.min(getMaxEnergyStoredLong(), storedEnergy + generated);
        }

        chargeHeldItem();
        pushEnergyToNeighbors(level, pos);
        updateGeneratingState(level, pos, state, generated > 0);

        if (storedEnergy != beforeEnergy || currentGenPerTick != beforeGen) {
            setChangedAndSync();
        }
    }

    private void updateGeneratingState(Level level, BlockPos pos, BlockState state, boolean generating) {
        if (state.hasProperty(SolarGeneratorBlock.GENERATING) && state.getValue(SolarGeneratorBlock.GENERATING) != generating) {
            level.setBlock(pos, state.setValue(SolarGeneratorBlock.GENERATING, generating), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.solar_generator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new SolarGeneratorMenu(containerId, playerInventory, this);
    }
}
