package com.fluxite.inventory;

import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.data.OreYield;
import com.fluxite.item.StorageUpgradeItem;

import net.minecraft.world.item.ItemStack;

public class OreAssemblerItemHandler extends FixedSizeStackHandler {

    private final OreAssemblerBlockEntity be;
    private boolean loading = false;

    public OreAssemblerItemHandler(OreAssemblerBlockEntity be) {
        super(OreAssemblerBlockEntity.SLOT_COUNT);
        this.be = be;
    }

    @Override
    protected void onContentsChanged(int slot) {
        super.onContentsChanged(slot);
        be.invalidateRecipeCache();
        if (!loading) {
            be.syncContentsChanged();
        }
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot == OreAssemblerBlockEntity.ORE_SLOT) return 1;
        if (slot == OreAssemblerBlockEntity.BATTERY_SLOT) return 1;
        return super.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
if (slot == OreAssemblerBlockEntity.ORE_SLOT) {
            // A real ore, or one of the few growing blocks - which are seeds like any ore, so`r`n            // they do not have to be in c:ores.
            return stack.is(OreYield.ORES)
                    || com.fluxite.block.OreAssemblerGrowth.isGrown(stack);
        }
        if (slot == OreAssemblerBlockEntity.OUTPUT_SLOT) return false;
        if (slot == OreAssemblerBlockEntity.BATTERY_SLOT) return stack.getItem() instanceof StorageUpgradeItem;
        if (slot == OreAssemblerBlockEntity.UPGRADE_SLOT_A || slot == OreAssemblerBlockEntity.UPGRADE_SLOT_B) {
            return stack.getItem() instanceof SpeedUpgradeItem || stack.getItem() instanceof EfficiencyUpgradeItem;
        }
        return false;
    }

    @Override
    public void deserializeNBT(net.minecraft.core.HolderLookup.Provider provider,
                              net.minecraft.nbt.CompoundTag nbt) {
        loading = true;
        try {
            super.deserializeNBT(provider, nbt);
        } finally {
            loading = false;
        }
    }
}
