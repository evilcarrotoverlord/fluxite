package com.fluxite.inventory;

import com.fluxite.block.SolarGeneratorBlockEntity;
import com.fluxite.item.DamageUpgradeItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Backs the Solar Generator's two slots: POWER_UPGRADE_SLOT takes Power modules (reused as
 *  a generation multiplier, see SolarGeneratorBlockEntity#genMultiplier) and CHARGE_SLOT
 *  takes anything exposing an item energy capability. */
public class SolarGeneratorItemHandler extends ItemStackHandler {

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
            IEnergyStorage energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            return energy != null && energy.canReceive();
        }
        return false;
    }

    /** Same defensive resize-on-load as AssemblerItemHandler - see its javadoc for why. */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        super.deserializeNBT(provider, nbt);
        if (getSlots() != SolarGeneratorBlockEntity.SLOT_COUNT) {
            setSize(SolarGeneratorBlockEntity.SLOT_COUNT);
        }
    }
}
