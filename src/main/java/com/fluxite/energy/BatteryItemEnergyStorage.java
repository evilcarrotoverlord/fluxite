package com.fluxite.energy;

import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.data.BatteryData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;

/** Exposes a battery ItemStack as an FE store, read/writing straight through its BatteryData
 *  component (so it can serve as the item capability provider). Like the block, it has the
 *  10M base capacity plus whatever the storage-cell slot adds, and caps transfers at 10% of
 *  current capacity per tick. Storage is tracked as a long (tier-3 cells push past int). */
public class BatteryItemEnergyStorage implements IEnergyStorage {

    private final ItemStack batteryStack;

    public BatteryItemEnergyStorage(ItemStack batteryStack) {
        this.batteryStack = batteryStack;
    }

    public int getStorageTier() {
        ItemStack storageStack = getStorageStack();
        if (storageStack.isEmpty() || !(storageStack.getItem() instanceof StorageUpgradeItem upgrade)) {
            return -1;
        }
        return upgrade.getTier();
    }

    private ItemStack getStorageStack() {
        BatteryData data = batteryStack.getOrDefault(ModDataComponents.BATTERY_DATA.get(), BatteryData.empty());
        List<ItemStack> items = data.items();
        if (items.isEmpty() || FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT >= items.size()) return ItemStack.EMPTY;
        return items.get(FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT);
    }

    public long getMaxEnergyStoredLong() {
        long capacity = FluxiteBatteryBlockEntity.BASE_CAPACITY;
        ItemStack storageStack = getStorageStack();
        if (!storageStack.isEmpty() && storageStack.getItem() instanceof StorageUpgradeItem upgrade) {
            capacity = UpgradeTiers.batteryCapacityFor(FluxiteBatteryBlockEntity.BASE_CAPACITY, upgrade.getTier(), storageStack.getCount());
        }
        return capacity;
    }

    public long getEnergyStoredLong() {
        BatteryData data = batteryStack.getOrDefault(ModDataComponents.BATTERY_DATA.get(), BatteryData.empty());
        return Math.max(0L, Math.min(data.energy(), getMaxEnergyStoredLong()));
    }

    private void setEnergyStoredLong(long value) {
        BatteryData current = batteryStack.getOrDefault(ModDataComponents.BATTERY_DATA.get(), BatteryData.empty());
        long clamped = Math.max(0L, Math.min(value, getMaxEnergyStoredLong()));
        batteryStack.set(ModDataComponents.BATTERY_DATA.get(), current.withEnergy(clamped));
    }

    /** 10% of current capacity per tick, clamped to at least 1. */
    public long getTransferRatePerTick() {
        return Math.max(1L, Math.round(getMaxEnergyStoredLong() * FluxiteBatteryBlockEntity.TRANSFER_FRACTION));
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        long cap = getTransferRatePerTick();
        long stored = getEnergyStoredLong();
        long max = getMaxEnergyStoredLong();
        long accepted = Math.min(Math.min(maxReceive, cap), max - stored);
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