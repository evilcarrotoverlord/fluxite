package com.fluxite.block;

import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.GeneratorEnergyStorage;
import com.fluxite.inventory.GeneratorItemHandler;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.menu.GeneratorMenu;
import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class GeneratorBlockEntity extends BaseGeneratorBlockEntity {

    public static final int SPEED_UPGRADE_SLOT = 0;
    public static final int FUEL_SLOT = 1;
    public static final int CHARGE_SLOT = 2;
    public static final int SLOT_COUNT = 3;

    public static final long BASE_GEN_PER_TICK = 40L;
    public static final long BASE_CAPACITY = 250_000L;

    private long burnTicks = 0L;
    private double burnTicksRemaining = 0L;

    public GeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GENERATOR.get(), pos, state);
        this.itemHandler = new GeneratorItemHandler(this);
        this.energyStorage = new GeneratorEnergyStorage(this);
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
        ItemStack stack = itemHandler.getStackInSlot(SPEED_UPGRADE_SLOT);
        if (stack.getItem() instanceof SpeedUpgradeItem upgrade) {
            int percent = UpgradeTiers.speedPercentForStack(upgrade.getTier(), stack.getCount());
            return 1.0 + percent / 100.0;
        }
        return 1.0;
    }

    public long getBurnTicks() {
        return burnTicks;
    }

    public double getBurnTicksRemaining() {
        return burnTicksRemaining;
    }

    public boolean isBurning() {
        return burnTicksRemaining > 0;
    }

    @Override
    protected void tick(Level level, BlockPos pos, BlockState state) {
        double multiplier = genMultiplier();

        if (burnTicksRemaining <= 0) {
            ItemStack fuel = itemHandler.getStackInSlot(FUEL_SLOT);
            int burnTime = fuel.isEmpty() ? 0 : fuel.getBurnTime(RecipeType.SMELTING);
            if (burnTime > 0) {
                burnTicks = burnTime;
                burnTicksRemaining = burnTime;
                fuel.shrink(1);
            }
        } else {
            burnTicksRemaining = Math.max(0.0, burnTicksRemaining - multiplier);
        }

        long beforeEnergy = storedEnergy;
        long beforeGen = currentGenPerTick;
        double beforeBurn = burnTicksRemaining;

        currentGenPerTick = isBurning() ? Math.round(BASE_GEN_PER_TICK * multiplier) : 0L;
        if (currentGenPerTick > 0) {
            storedEnergy = Math.min(getMaxEnergyStoredLong(), storedEnergy + currentGenPerTick);
        }

        chargeHeldItem();
        pushEnergyToNeighbors(level, pos);
        updateBurningState(level, pos, state, isBurning());

        if (storedEnergy != beforeEnergy || currentGenPerTick != beforeGen || beforeBurn != burnTicksRemaining) {
            setChangedAndSync();
        }
    }

    private void updateBurningState(Level level, BlockPos pos, BlockState state, boolean burning) {
        if (state.hasProperty(GeneratorBlock.BURNING) && state.getValue(GeneratorBlock.BURNING) != burning) {
            level.setBlock(pos, state.setValue(GeneratorBlock.BURNING, burning), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditionalImpl(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("BurnTicks", burnTicks);
        tag.putDouble("BurnTicksRemaining", burnTicksRemaining);
    }

    @Override
    protected void loadAdditionalImpl(CompoundTag tag, HolderLookup.Provider registries) {
        burnTicks = tag.getLong("BurnTicks");
        burnTicksRemaining = tag.getDouble("BurnTicksRemaining");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.generator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new GeneratorMenu(containerId, playerInventory, this);
    }
}
