package com.fluxite.menu;

import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.minecraft.world.level.block.entity.BlockEntity;

public class RailgunMenu extends AbstractContainerMenu {
    public final RailgunBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public RailgunMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    public RailgunMenu(int containerId, Inventory playerInventory, BlockEntity entity) {
        super(ModMenus.RAILGUN_MENU.get(), containerId);
        if (entity instanceof RailgunBlockEntity be) {
            this.blockEntity = be;
        } else {
            throw new IllegalStateException("Incorrect block entity class");
        }
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        // Three ammo feed slots: sails, frames, lasers. Each accepts only its own item; automation
        // can insert into any of them (type-filtered).
        this.addSlot(new SlotItemHandler(blockEntity.itemHandler, 0, 184, 254));   // sails
        this.addSlot(new SlotItemHandler(blockEntity.itemHandler, 1, 202, 254));   // frames
        this.addSlot(new SlotItemHandler(blockEntity.itemHandler, 2, 220, 254));   // lasers

        // Add Player Inventory (centered under the cube: 9*18=162px wide)
        for (int i = 0; i < 3; ++i) {
            for (int j = 0; j < 9; ++j) {
                this.addSlot(new Slot(playerInventory, j + i * 9 + 9, 49 + j * 18, 288 + i * 18));
            }
        }

        // Add Player Hotbar
        for (int k = 0; k < 9; ++k) {
            this.addSlot(new Slot(playerInventory, k, 49 + k * 18, 342));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            itemstack = stack.copy();
            if (index < 3) {
                if (!this.moveItemStackTo(stack, 3, 39, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(stack, 0, 3, false)) {
                return ItemStack.EMPTY;
            }

            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == itemstack.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
        }

        return itemstack;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.RAILGUN.get());
    }
}
