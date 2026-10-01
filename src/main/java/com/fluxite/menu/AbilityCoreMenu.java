package com.fluxite.menu;

import com.fluxite.data.UpgradeTiers;
import com.fluxite.inventory.AbilityItemStackHandler;
import com.fluxite.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/** The Ability Core's menu: its 18 slots (see UpgradeTiers) plus the player's inventory.
 *
 *  The backing handler is deliberately named `itemHandler`, not `slots` -
 *  AbstractContainerMenu already declares a public `slots` field (the List&lt;Slot&gt;), and
 *  shadowing it breaks quickMoveStack()/moveItemStackTo() and menu.slots reads. */
public class AbilityCoreMenu extends AbstractContainerMenu {

    private final AbilityItemStackHandler itemHandler;
    public final ItemStack coreStack;

    public AbilityCoreMenu(int windowId, Inventory playerInv, InteractionHand hand) {
        super(ModMenus.ABILITY_CORE_MENU.get(), windowId);
        Player player = playerInv.player;
        this.coreStack = player.getItemInHand(hand);
        this.itemHandler = new AbilityItemStackHandler(coreStack);

        // Storage slot (1)
        addSlot(new SlotItemHandler(itemHandler, UpgradeTiers.STORAGE_SLOT_INDEX, 26, 20));

        // Defense slot (1) - directly under the battery slot, Resistor Node only
        addSlot(new SlotItemHandler(itemHandler, UpgradeTiers.DEFENSE_SLOT_INDEX, 26, 44));

        // Ability slots (4) with their 3 expansion slots each, laid out in a column
        for (int a = 0; a < UpgradeTiers.ABILITY_SLOT_COUNT; a++) {
            int abilitySlotIndex = UpgradeTiers.ABILITY_SLOT_START + a;
            int x = 62 + a * 26;
            addSlot(new SlotItemHandler(itemHandler, abilitySlotIndex, x, 20));

            int expansionStart = UpgradeTiers.expansionStartFor(a);
            for (int e = 0; e < UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY; e++) {
                addSlot(new SlotItemHandler(itemHandler, expansionStart + e, x, 44 + e * 18));
            }
        }

        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 106 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 164));
        }
    }

    /** Client-side factory used by the registered MenuType; reads the hand written by the server. */
    public static AbilityCoreMenu fromNetwork(int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        InteractionHand hand = buf.readEnum(InteractionHand.class);
        return new AbilityCoreMenu(windowId, playerInv, hand);
    }

    public AbilityItemStackHandler getSlotsHandler() {
        return itemHandler;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;

        ItemStack original = slot.getItem();
        ItemStack moving = original.copy();
        int upgradeSlotCount = UpgradeTiers.TOTAL_SLOT_COUNT;

        if (index < upgradeSlotCount) {
            // moving from an upgrade slot into player inventory
            if (!moveItemStackTo(original, upgradeSlotCount, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // moving from player inventory into the first valid upgrade slot
            if (!moveItemStackTo(original, 0, upgradeSlotCount, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (original.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return moving;
    }

    @Override
    public boolean stillValid(Player player) {
        return !coreStack.isEmpty();
    }
}
