package com.fluxite.inventory;

import com.fluxite.block.SolarGeneratorBlockEntity;
import com.fluxite.item.DamageUpgradeItem;
import net.minecraft.world.item.ItemStack;

/** Backs the Solar Generator's two slots: POWER_UPGRADE_SLOT takes Power modules (reused as
 *  a generation multiplier, see SolarGeneratorBlockEntity#genMultiplier) and CHARGE_SLOT
 *  takes anything exposing an item energy capability. */
public class SolarGeneratorItemHandler extends FixedSizeStackHandler {

    private final SolarGeneratorBlockEntity be;

    public SolarGeneratorItemHandler(SolarGeneratorBlockEntity be) {
        super(SolarGeneratorBlockEntity.SLOT_COUNT);
        this.be = be;
    }

    @Override
    protected void onContentsChanged(int slot) {
        super.onContentsChanged(slot);
        be.setChanged();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot == SolarGeneratorBlockEntity.POWER_UPGRADE_SLOT) {
            return stack.getItem() instanceof DamageUpgradeItem;
        }
        if (slot == SolarGeneratorBlockEntity.CHARGE_SLOT) {
            return acceptsChargeItem(stack);
        }
        return false;
    }
}
