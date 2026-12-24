package com.fluxite.inventory;

import com.fluxite.block.ResidueExtractorBlockEntity;
import com.fluxite.item.CrystallizedResidueItem;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** The extractor's slots: 0 crystal, 1-2 upgrades, 3-29 output buffer (written only by the
 *  machine), 30 battery. Automation restrictions live in the block entity's side wrappers, so the
 *  player can always take anything back out through the menu. */
public class ResidueExtractorItemHandler extends FixedSizeStackHandler {

    private final ResidueExtractorBlockEntity be;
    private boolean loading = false;

    public ResidueExtractorItemHandler(ResidueExtractorBlockEntity be) {
        super(ResidueExtractorBlockEntity.SLOT_COUNT);
        this.be = be;
    }

    @Override
    protected void onContentsChanged(int slot) {
        super.onContentsChanged(slot);
        if (!loading) {
            be.onSlotChanged(slot);
        }
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot == ResidueExtractorBlockEntity.INPUT_SLOT || slot == ResidueExtractorBlockEntity.BATTERY_SLOT) return 1;
        return super.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot == ResidueExtractorBlockEntity.INPUT_SLOT) return stack.getItem() instanceof CrystallizedResidueItem;
        if (slot == ResidueExtractorBlockEntity.BATTERY_SLOT) return stack.getItem() instanceof StorageUpgradeItem;
        if (slot == ResidueExtractorBlockEntity.UPGRADE_SLOT_A || slot == ResidueExtractorBlockEntity.UPGRADE_SLOT_B) {
            return stack.getItem() instanceof SpeedUpgradeItem || stack.getItem() instanceof EfficiencyUpgradeItem;
        }
        return false;
    }

    /** Extractors saved before the battery slot existed have 30 slots. Raise the saved size before
     *  loading: resizing afterwards (ItemStackHandler#setSize) would empty every slot. */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        CompoundTag sized = nbt.copy();
        sized.putInt("Size", ResidueExtractorBlockEntity.SLOT_COUNT);
        loading = true;
        try {
            super.deserializeNBT(provider, sized);
        } finally {
            loading = false;
        }
    }
}
