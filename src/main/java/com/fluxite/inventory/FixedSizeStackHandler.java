package com.fluxite.inventory;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Shared base for the machine item handlers, holding the two things all of them repeat: a slot
 * count that cannot drift, and the "is this a chargeable item?" test.
 */
public abstract class FixedSizeStackHandler extends ItemStackHandler {

    private final int expectedSlots;

    protected FixedSizeStackHandler(int slots) {
        super(slots);
        this.expectedSlots = slots;
    }

    /**
     * ItemStackHandler#deserializeNBT resizes itself from the saved "Size" tag, so data from a
     * build with fewer slots (e.g. before the battery slot existed) silently shrinks the handler
     * and leaves the later slots out of range. Force the expected size back after every load.
     */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        super.deserializeNBT(provider, nbt);
        if (getSlots() != expectedSlots) {
            setSize(expectedSlots);
        }
    }

    /** True for anything that can be fed FE through its item energy capability, e.g. a battery or
     *  a Fluxite energy cell. Every machine's charge slot accepts exactly these. */
    protected static boolean acceptsChargeItem(ItemStack stack) {
        IEnergyStorage energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        return energy != null && energy.canReceive();
    }
}