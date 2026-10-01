package com.fluxite.energy;

import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;

/** Exposes an Ability Core stack as an FE store, read/writing straight through its
 *  AbilityCoreData component (so it can serve as the item capability provider). Energy is
 *  tracked as a long because tier-3 storage exceeds int; only the int-based IEnergyStorage
 *  methods clamp to Integer.MAX_VALUE - use the *Long() variants for real numbers. */
public class AbilityCoreEnergyStorage implements IEnergyStorage {

    private final ItemStack coreStack;

    public AbilityCoreEnergyStorage(ItemStack coreStack) {
        this.coreStack = coreStack;
    }

    /** The underlying core stack, so abilities can stash synced data of their own (e.g.
     *  Fluxite Warp's {@link com.fluxite.data.WarpTargetData}) without extra plumbing. */
    public ItemStack getCoreStack() {
        return coreStack;
    }

    /** Tier (0/1/2) of whatever storage cell is inserted, or -1 if the storage slot is empty. */
    public int getStorageTier() {
        ItemStack storageStack = getStorageStack();
        if (storageStack.isEmpty() || !(storageStack.getItem() instanceof StorageUpgradeItem upgrade)) {
            return -1;
        }
        return upgrade.getTier();
    }

    private ItemStack getStorageStack() {
        AbilityCoreData data = coreStack.getOrDefault(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
        List<ItemStack> items = data.items();
        if (items.isEmpty() || UpgradeTiers.STORAGE_SLOT_INDEX >= items.size()) return ItemStack.EMPTY;
        return items.get(UpgradeTiers.STORAGE_SLOT_INDEX);
    }

    public long getMaxEnergyStoredLong() {
        ItemStack storageStack = getStorageStack();
        if (storageStack.isEmpty() || !(storageStack.getItem() instanceof StorageUpgradeItem upgrade)) {
            return 0L;
        }
        return UpgradeTiers.storageForStack(upgrade.getTier(), storageStack.getCount());
    }

    public long getEnergyStoredLong() {
        AbilityCoreData data = coreStack.getOrDefault(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
        return Math.min(data.energy(), getMaxEnergyStoredLong());
    }

    private void setEnergyStoredLong(long value) {
        AbilityCoreData current = coreStack.getOrDefault(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
        long clamped = Math.max(0L, Math.min(value, getMaxEnergyStoredLong()));
        coreStack.set(ModDataComponents.ABILITY_CORE_DATA.get(), current.withEnergy(clamped));
    }

    /** The 0.5%-of-max-per-tick cap that governs both charging in and abilities draining out. */
    public long getTransferRatePerTick() {
        return UpgradeTiers.transferRatePerTick(getMaxEnergyStoredLong());
    }

    /** Spend FE directly (used by ability activation cost, NOT subject to the per-tick transfer cap). */
    public boolean consumeEnergy(long amount) {
        long stored = getEnergyStoredLong();
        if (amount <= 0) return true;
        if (stored < amount) return false;
        setEnergyStoredLong(stored - amount);
        return true;
    }

    /** Adds up to {@code offeredAmount}, capped by the 0.5%-of-max transfer rate. */
    public long chargeOneTick(long offeredAmount) {
        long cap = getTransferRatePerTick();
        long toAdd = Math.min(cap, offeredAmount);
        long stored = getEnergyStoredLong();
        long max = getMaxEnergyStoredLong();
        long newStored = Math.min(max, stored + toAdd);
        long actuallyAdded = newStored - stored;
        if (actuallyAdded > 0) setEnergyStoredLong(newStored);
        return actuallyAdded;
    }

    // ----- Standard IEnergyStorage (int-clamped) for compatibility with FE cables/machines -----

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        long cap = getTransferRatePerTick();
        long stored = getEnergyStoredLong();
        long max = getMaxEnergyStoredLong();
        long room = max - stored;
        long accepted = Math.min(Math.min(maxReceive, cap), room);
        if (accepted <= 0) return 0;
        if (!simulate) setEnergyStoredLong(stored + accepted);
        return (int) Math.min(accepted, Integer.MAX_VALUE);
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        long cap = getTransferRatePerTick();
        long stored = getEnergyStoredLong();
        long extracted = Math.min(Math.min(maxExtract, cap), stored);
        if (extracted <= 0) return 0;
        if (!simulate) setEnergyStoredLong(stored - extracted);
        return (int) Math.min(extracted, Integer.MAX_VALUE);
    }

    @Override
    public int getEnergyStored() {
        return (int) Math.min(getEnergyStoredLong(), Integer.MAX_VALUE);
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(getMaxEnergyStoredLong(), Integer.MAX_VALUE);
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }
}
