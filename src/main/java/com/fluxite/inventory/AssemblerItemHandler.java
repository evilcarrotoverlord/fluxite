package com.fluxite.inventory;

import com.fluxite.block.FluxiteAssemblerBlockEntity;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Backs the Assembler's 12 slots: 0-7 inputs (one ingredient each, like a crafting grid),
 *  8 output (written only by the block entity's craft()), 9 battery (one StorageUpgradeItem),
 *  10-11 upgrades (SpeedUpgradeItem and/or EfficiencyUpgradeItem). */
public class AssemblerItemHandler extends ItemStackHandler {

    private final FluxiteAssemblerBlockEntity be;

    /** True while loading slot data (world load / client update tag): every slot change then fires
     *  onContentsChanged, and we must not spam sendBlockUpdated for a whole chunk worth of blocks. */
    private boolean loading = false;

    public AssemblerItemHandler(FluxiteAssemblerBlockEntity be) {
        super(FluxiteAssemblerBlockEntity.SLOT_COUNT);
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
        if (slot < FluxiteAssemblerBlockEntity.INPUT_SLOT_COUNT) return 1;
        if (slot == FluxiteAssemblerBlockEntity.BATTERY_SLOT) return 1;
        return super.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot < FluxiteAssemblerBlockEntity.INPUT_SLOT_COUNT) return true;
        if (slot == FluxiteAssemblerBlockEntity.OUTPUT_SLOT) return false;
        if (slot == FluxiteAssemblerBlockEntity.BATTERY_SLOT) return stack.getItem() instanceof StorageUpgradeItem;
        if (slot == FluxiteAssemblerBlockEntity.UPGRADE_SLOT_A || slot == FluxiteAssemblerBlockEntity.UPGRADE_SLOT_B) {
            return stack.getItem() instanceof SpeedUpgradeItem || stack.getItem() instanceof EfficiencyUpgradeItem;
        }
        return false;
    }

    /** ItemStackHandler#deserializeNBT resizes itself from the saved "Size" tag, so data from
     *  a build with fewer slots (e.g. before the battery slot existed) silently shrinks this
     *  handler and leaves later slots out of range. Force the expected size after every load. */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        loading = true;
        try {
            super.deserializeNBT(provider, nbt);
            if (getSlots() != FluxiteAssemblerBlockEntity.SLOT_COUNT) {
                setSize(FluxiteAssemblerBlockEntity.SLOT_COUNT);
            }
        } finally {
            loading = false;
        }
    }
}

