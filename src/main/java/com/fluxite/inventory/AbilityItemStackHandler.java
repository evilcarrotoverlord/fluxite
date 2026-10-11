package com.fluxite.inventory;

import com.fluxite.ability.AbilityRegistry;
import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.AbilityModuleData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.item.AbilityModuleItem;
import com.fluxite.item.DamageUpgradeItem;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.ResistorNodeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/** Backs the Ability Core's 18 slots with the stack's AbilityCoreData component, so the item
 *  stays the single source of truth while the menu is open.
 *
 *  <p>The 3 expansion slots under each ability slot are only usable while that ability slot
 *  holds a module. Every module item carries its own {@link AbilityModuleData} (its saved
 *  upgrades): placing a module restores those upgrades into the core's expansion slots, and
 *  removing it stores them back on the module. While a module is slotted the core's expansion
 *  slots stay the in-core authority and the module component is a live mirror, kept in sync on
 *  every expansion change, plus the persistent copy used when the module leaves the core. */
public class AbilityItemStackHandler extends ItemStackHandler {

    private final ItemStack coreStack;
    private boolean loading = false;

    public AbilityItemStackHandler(ItemStack coreStack) {
        super(UpgradeTiers.TOTAL_SLOT_COUNT);
        this.coreStack = coreStack;
        loadFromStack();
    }

    private void loadFromStack() {
        loading = true; // suppress write-back while we populate from existing data
        try {
            AbilityCoreData data = coreStack.getOrDefault(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
            List<ItemStack> items = data.items();
            for (int i = 0; i < UpgradeTiers.TOTAL_SLOT_COUNT && i < items.size(); i++) {
                setStackInSlot(i, items.get(i).copy());
            }
        } finally {
            loading = false;
        }
    }

    @Override
    protected void onContentsChanged(int slot) {
        super.onContentsChanged(slot);
        // Without this guard, every read-only construction of this handler (the per-tick
        // ability check, tooltip rendering) would rewrite the component from its own load,
        // forcing a needless resync every tick.
        if (loading) return;
        AbilityCoreData current = coreStack.getOrDefault(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
        List<ItemStack> snapshot = new ArrayList<>(UpgradeTiers.TOTAL_SLOT_COUNT);
        for (int i = 0; i < UpgradeTiers.TOTAL_SLOT_COUNT; i++) {
            snapshot.add(getStackInSlot(i).copy());
        }
        coreStack.set(ModDataComponents.ABILITY_CORE_DATA.get(), current.withItems(snapshot));

        if (isExpansionSlot(slot)) {
            syncModuleFromExpansion(expansionIndexFor(slot));
        }
    }

    // ---------------------------------------------------------------
    // Module upgrade persistence
    // ---------------------------------------------------------------

    private static boolean isModule(ItemStack stack) {
        return !stack.isEmpty() && AbilityRegistry.isAbilityItem(stack.getItem());
    }

    /** The expansion row (0..3) an expansion handler slot belongs to. */
    private static int expansionIndexFor(int expansionSlot) {
        return (expansionSlot - UpgradeTiers.EXPANSION_SLOT_START) / UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY;
    }

    /** The ability handler slot (2..5) above a given expansion slot. */
    private static int parentAbilitySlotFor(int expansionSlot) {
        return UpgradeTiers.ABILITY_SLOT_START + expansionIndexFor(expansionSlot);
    }

    /** Copies a row's 3 core expansion slots onto that row's module item. While slotted this is
     *  a live mirror; it is also the persistent copy used once the module leaves the core. */
    private void syncModuleFromExpansion(int expansionIndex) {
        ItemStack module = getStackInSlot(UpgradeTiers.ABILITY_SLOT_START + expansionIndex);
        if (!isModule(module)) return;
        List<ItemStack> saved = new ArrayList<>(UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY);
        int expStart = UpgradeTiers.expansionStartFor(expansionIndex);
        for (int e = 0; e < UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY; e++) {
            saved.add(getStackInSlot(expStart + e).copy());
        }
        // Carry the module's own fire mode across the rewrite. Rebuilding from the expansion slots alone
        // would hand the single-argument constructor, which defaults destructionMode to false - so
        // the toggle would be silently reset the moment the row next synced, and a module taken out
        // and put back would forget how its owner had set it.
        AbilityModuleData existing = module.get(ModDataComponents.ABILITY_MODULE_DATA.get());
        module.set(ModDataComponents.ABILITY_MODULE_DATA.get(), new AbilityModuleData(saved,
                existing != null && existing.destructionMode()));
    }

    /** Fills a row's core expansion slots from the module's saved upgrades. A module without a
     *  saved component leaves the current expansion contents untouched (avoids wiping legacy
     *  chips on a fresh module roaming into a row that still has leftovers). */
    private void restoreModuleIntoExpansion(int expansionIndex, ItemStack module) {
        AbilityModuleData data = module.get(ModDataComponents.ABILITY_MODULE_DATA.get());
        if (data == null) return;
        int expStart = UpgradeTiers.expansionStartFor(expansionIndex);
        for (int e = 0; e < UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY; e++) {
            ItemStack chip = e < data.items().size() ? data.items().get(e) : ItemStack.EMPTY;
            stacks.set(expStart + e, chip.copy());
        }
        onContentsChanged(expStart);
    }

    /** Empties a row's core expansion slots (its module left the ability slot). */
    private void clearExpansion(int expansionIndex) {
        int expStart = UpgradeTiers.expansionStartFor(expansionIndex);
        for (int e = 0; e < UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY; e++) {
            stacks.set(expStart + e, ItemStack.EMPTY);
        }
        onContentsChanged(expStart);
    }

    /** Reconciles a row after its ability slot changed. Place -> restore saved upgrades;
     *  remove -> empty the row. Skipped while loading from the stack's existing component. */
    private void refreshModuleRow(int abilitySlotIndex) {
        if (loading) return;
        ItemStack module = getStackInSlot(abilitySlotIndex);
        int expansionIndex = abilitySlotIndex - UpgradeTiers.ABILITY_SLOT_START;
        if (isModule(module)) {
            restoreModuleIntoExpansion(expansionIndex, module);
        } else {
            clearExpansion(expansionIndex);
        }
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ItemStack result = super.insertItem(slot, stack, simulate);
        if (!simulate && isAbilitySlot(slot)) {
            refreshModuleRow(slot);
        }
        return result;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack before = getStackInSlot(slot);
        boolean wasModule = !simulate && isAbilitySlot(slot) && isModule(before);
        if (wasModule) {
            syncModuleFromExpansion(slot - UpgradeTiers.ABILITY_SLOT_START); // save before removal
        }
        ItemStack extracted = super.extractItem(slot, amount, simulate);
        if (wasModule && getStackInSlot(slot).isEmpty()) {
            refreshModuleRow(slot);
        }
        return extracted;
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        if (isAbilitySlot(slot)) {
            ItemStack old = getStackInSlot(slot);
            if (isModule(old)) {
                syncModuleFromExpansion(slot - UpgradeTiers.ABILITY_SLOT_START);
            }
            super.setStackInSlot(slot, stack);
            refreshModuleRow(slot);
            return;
        }
        super.setStackInSlot(slot, stack);
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot == UpgradeTiers.STORAGE_SLOT_INDEX) return UpgradeTiers.STORAGE_MAX_STACK;
        if (slot == UpgradeTiers.DEFENSE_SLOT_INDEX) return 1;
        if (isExpansionSlot(slot)) {
            // Upgrades ride their parent module's stack cap: Warp/Drone hold a 16-stack, Blink
            // stays unique. The slot limit answers the handler's own inserts AND shift-clicks.
            ItemStack module = getStackInSlot(parentAbilitySlotFor(slot));
            if (!isModule(module)) return 0;
            // A module with fewer expansion slots than the core reserves must not accept a chip in
            // the ones it does not have. A limit of 0 is what makes both a direct click and a
            // shift-click refuse, so the slots are locked rather than merely undrawn.
            int indexInRow = (slot - UpgradeTiers.EXPANSION_SLOT_START)
                    % UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY;
            if (indexInRow >= AbilityModuleItem.expansionSlotsOf(module)) return 0;
            return module.getMaxStackSize();
        }
        // Ability slots hold a single ability item, except modulars that stack by design
        // (Warp/Drone cap at 16 so a full warp stack can unlock cross-dimension warping).
        // An empty slot still needs the cap so a fresh insert isn't clamped to 1.
        return getStackInSlot(slot).isEmpty() ? UpgradeTiers.ABILITY_MODULE_MAX_STACK : getStackInSlot(slot).getMaxStackSize();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot == UpgradeTiers.STORAGE_SLOT_INDEX) {
            return stack.getItem() instanceof StorageUpgradeItem;
        }
        if (slot == UpgradeTiers.DEFENSE_SLOT_INDEX) {
            return stack.getItem() instanceof ResistorNodeItem;
        }
        if (isAbilitySlot(slot)) {
            return AbilityRegistry.isAbilityItem(stack.getItem());
        }
        if (isExpansionSlot(slot)) {
            if (!isModule(getStackInSlot(parentAbilitySlotFor(slot)))) return false; // disabled without a module
            return stack.getItem() instanceof DamageUpgradeItem
                    || stack.getItem() instanceof EfficiencyUpgradeItem
                    || stack.getItem() instanceof SpeedUpgradeItem;
        }
        return false;
    }

    public static boolean isAbilitySlot(int slot) {
        return slot >= UpgradeTiers.ABILITY_SLOT_START && slot < UpgradeTiers.ABILITY_SLOT_START + UpgradeTiers.ABILITY_SLOT_COUNT;
    }

    public static boolean isExpansionSlot(int slot) {
        return slot >= UpgradeTiers.EXPANSION_SLOT_START && slot < UpgradeTiers.TOTAL_SLOT_COUNT;
    }
}