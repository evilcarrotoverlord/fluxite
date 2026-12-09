package com.fluxite.inventory;

import com.fluxite.block.GeneratorBlockEntity;
import com.fluxite.item.SpeedUpgradeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;

/** Backs the Generator's three slots: SPEED_UPGRADE_SLOT takes speed chips (reused as a
 *  generation multiplier, see GeneratorBlockEntity#genMultiplier), FUEL_SLOT takes anything with
 *  a furnace burn time (IItemStackExtension.getBurnTime - NOT the deprecated vanilla fuel map,
 *  which misses modded burn-times), and CHARGE_SLOT takes anything exposing an item energy
 *  capability. */
public class GeneratorItemHandler extends FixedSizeStackHandler {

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
            return acceptsChargeItem(stack);
        }
        return false;
    }
}