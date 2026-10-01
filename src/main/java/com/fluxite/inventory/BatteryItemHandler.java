package com.fluxite.inventory;

import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.item.StorageUpgradeItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Backs the Fluxite Battery's two slots: STORAGE_UPGRADE_SLOT takes storage-cell upgrades
 *  (stackable to STORAGE_MAX_STACK, each adding to capacity) and CHARGE_SLOT takes anything
 *  exposing an item energy capability, one item at a time, which the battery tops up on tick. */
public class BatteryItemHandler extends ItemStackHandler {

    private final FluxiteBatteryBlockEntity be;

    public BatteryItemHandler(FluxiteBatteryBlockEntity be) {
        super(FluxiteBatteryBlockEntity.SLOT_COUNT);
        this.be = be;
    }

    @Override
    protected void onContentsChanged(int slot) {
        super.onContentsChanged(slot);
        be.setChanged();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot == FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT) {
            return stack.getItem() instanceof StorageUpgradeItem;
        }
        if (slot == FluxiteBatteryBlockEntity.CHARGE_SLOT) {
            IEnergyStorage energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            return energy != null && energy.canReceive();
        }
        return false;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot == FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT) return UpgradeTiers.STORAGE_MAX_STACK;
        return 1;
    }

    /** Same defensive resize-on-load as AssemblerItemHandler - see its javadoc for why. */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        super.deserializeNBT(provider, nbt);
        if (getSlots() != FluxiteBatteryBlockEntity.SLOT_COUNT) {
            setSize(FluxiteBatteryBlockEntity.SLOT_COUNT);
        }
    }
}