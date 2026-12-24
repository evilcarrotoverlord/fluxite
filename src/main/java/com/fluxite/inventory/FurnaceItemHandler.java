package com.fluxite.inventory;

import com.fluxite.block.FluxiteFurnaceBlockEntity;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Furnace slots: 0-3 inputs, 4-7 outputs, 8 storage upgrade, 9-10 speed/efficiency upgrades. */
public class FurnaceItemHandler extends FixedSizeStackHandler {

    private final FluxiteFurnaceBlockEntity be;

    public FurnaceItemHandler(FluxiteFurnaceBlockEntity be) {
        super(FluxiteFurnaceBlockEntity.SLOT_COUNT);
        this.be = be;
    }

    @Override
    protected void onContentsChanged(int slot) {
        this.be.contentsChanged();
    }

    @Override
    public int getSlotLimit(int slot) {
        return slot == FluxiteFurnaceBlockEntity.STORAGE_SLOT ? 1 : super.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot < FluxiteFurnaceBlockEntity.LANES) return true;
        if (slot == FluxiteFurnaceBlockEntity.STORAGE_SLOT) return stack.getItem() instanceof StorageUpgradeItem;
        if (slot == FluxiteFurnaceBlockEntity.UPGRADE_SLOT_A || slot == FluxiteFurnaceBlockEntity.UPGRADE_SLOT_B) {
            return stack.getItem() instanceof SpeedUpgradeItem || stack.getItem() instanceof EfficiencyUpgradeItem;
        }
        return false;
    }
}
