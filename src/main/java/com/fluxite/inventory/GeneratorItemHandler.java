package com.fluxite.inventory;

import com.fluxite.block.GeneratorBlockEntity;
import com.fluxite.item.SpeedUpgradeItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Backs the Generator's three slots: SPEED_UPGRADE_SLOT takes speed chips (reused as a
 *  generation multiplier, see GeneratorBlockEntity#genMultiplier), FUEL_SLOT takes anything with
 *  a furnace burn time (IItemStackExtension.getBurnTime - NOT the deprecated vanilla fuel map,
 *  which misses modded burn-times), and CHARGE_SLOT takes anything exposing an item energy
 *  capability. */
public class GeneratorItemHandler extends ItemStackHandler {

    private final GeneratorBlockEntity be;

    public GeneratorItemHandler(GeneratorBlockEntity be) {
        super(GeneratorBlockEntity.SLOT_COUNT);
        this.be = be;
    }

    @Override
    protected void onContentsChanged(int slot) {
        super.onContentsChanged(slot);
        be.setChanged();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot == GeneratorBlockEntity.SPEED_UPGRADE_SLOT) {
            return stack.getItem() instanceof SpeedUpgradeItem;
        }
        if (slot == GeneratorBlockEntity.FUEL_SLOT) {
            return stack.getBurnTime(RecipeType.SMELTING) > 0;
        }
        if (slot == GeneratorBlockEntity.CHARGE_SLOT) {
            IEnergyStorage energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            return energy != null && energy.canReceive();
        }
        return false;
    }

    /** Same defensive resize-on-load as AssemblerItemHandler - see its javadoc for why. */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        super.deserializeNBT(provider, nbt);
        if (getSlots() != GeneratorBlockEntity.SLOT_COUNT) {
            setSize(GeneratorBlockEntity.SLOT_COUNT);
        }
    }
}