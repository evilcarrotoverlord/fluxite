package com.fluxite.inventory;

import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.item.StorageUpgradeItem;
import net.minecraft.world.item.ItemStack;

/** Backs the Fluxite Battery's two slots: STORAGE_UPGRADE_SLOT takes storage-cell upgrades
 *  (stackable to STORAGE_MAX_STACK, each adding to capacity) and CHARGE_SLOT takes anything
 *  exposing an item energy capability, one item at a time, which the battery tops up on tick. */
public class BatteryItemHandler extends FixedSizeStackHandler {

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
            return acceptsChargeItem(stack);
        }
        return false;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot == FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT) return UpgradeTiers.STORAGE_MAX_STACK;
        return 1;
    }
}