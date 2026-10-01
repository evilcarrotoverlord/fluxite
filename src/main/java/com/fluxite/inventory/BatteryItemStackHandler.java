package com.fluxite.inventory;

import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.data.BatteryData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/** Backs the item form's 2 slots with the stack's BatteryData component (mirrors
 *  AbilityItemStackHandler), so a held battery stays the single source of truth while its menu
 *  is open. Slot 0 = storage-cell upgrade, slot 1 = a single chargeable item. */
public class BatteryItemStackHandler extends ItemStackHandler {

    private final ItemStack batteryStack;
    private boolean loading = false;

    public BatteryItemStackHandler(ItemStack batteryStack) {
        super(FluxiteBatteryBlockEntity.SLOT_COUNT);
        this.batteryStack = batteryStack;
        loadFromStack();
    }

    private void loadFromStack() {
        loading = true; // suppress write-back while we populate from existing data
        try {
            BatteryData data = batteryStack.getOrDefault(ModDataComponents.BATTERY_DATA.get(), BatteryData.empty());
            List<ItemStack> items = data.items();
            for (int i = 0; i < FluxiteBatteryBlockEntity.SLOT_COUNT && i < items.size(); i++) {
                setStackInSlot(i, items.get(i).copy());
            }
        } finally {
            loading = false;
        }
    }

    @Override
    protected void onContentsChanged(int slot) {
        super.onContentsChanged(slot);
        if (loading) return;
        BatteryData current = batteryStack.getOrDefault(ModDataComponents.BATTERY_DATA.get(), BatteryData.empty());
        List<ItemStack> snapshot = new ArrayList<>(FluxiteBatteryBlockEntity.SLOT_COUNT);
        for (int i = 0; i < FluxiteBatteryBlockEntity.SLOT_COUNT; i++) {
            snapshot.add(getStackInSlot(i).copy());
        }
        batteryStack.set(ModDataComponents.BATTERY_DATA.get(), current.withItems(snapshot));
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot == FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT) {
            return stack.getItem() instanceof StorageUpgradeItem;
        }
        if (slot == FluxiteBatteryBlockEntity.CHARGE_SLOT) {
            IEnergyStorage energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            return energy != null && energy.canReceive();
        }
        return false;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot == FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT) return UpgradeTiers.STORAGE_MAX_STACK;
        return 1;
    }
}