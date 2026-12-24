package com.fluxite.menu;

import com.fluxite.block.ResidueExtractorBlockEntity;
import com.fluxite.item.CrystallizedResidueItem;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Slot order: 0 crystal, 1 battery, 2-3 upgrades, 4-30 output, then the player's inventory. */
public class ResidueExtractorMenu extends AbstractContainerMenu {
    private static final int CRYSTAL = 0;
    private static final int BATTERY = 1;
    private static final int UPGRADES = 2;
    private static final int OUTPUTS = 4;
    private static final int MACHINE_SLOTS = OUTPUTS + ResidueExtractorBlockEntity.OUTPUT_SLOTS;

    public final ResidueExtractorBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public ResidueExtractorMenu(int windowId, Inventory playerInv, ResidueExtractorBlockEntity be) {
        super(ModMenus.RESIDUE_EXTRACTOR_MENU.get(), windowId);
        this.blockEntity = be;
        this.access = be.getLevel() != null ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos()) : ContainerLevelAccess.NULL;

        addSlot(new SlotItemHandler(be.getItems(), ResidueExtractorBlockEntity.INPUT_SLOT, 12, 48));
        addSlot(new SlotItemHandler(be.getItems(), ResidueExtractorBlockEntity.BATTERY_SLOT, 150, 20));
        addSlot(new SlotItemHandler(be.getItems(), ResidueExtractorBlockEntity.UPGRADE_SLOT_A, 150, 38));
        addSlot(new SlotItemHandler(be.getItems(), ResidueExtractorBlockEntity.UPGRADE_SLOT_B, 150, 56));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int index = ResidueExtractorBlockEntity.OUTPUT_START + col + row * 9;
                addSlot(new SlotItemHandler(be.getItems(), index, 8 + col * 18, 78 + row * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 142 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 200));
        }
    }

    public static ResidueExtractorMenu fromNetwork(int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = playerInv.player.level().getBlockEntity(pos);
        if (!(be instanceof ResidueExtractorBlockEntity extractor)) {
            throw new IllegalStateException("No Residue Extractor at " + pos);
        }
        return new ResidueExtractorMenu(windowId, playerInv, extractor);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        int dirIndex = id % 100;
        Direction[] values = Direction.values();
        if (dirIndex >= 0 && dirIndex < values.length) {
            blockEntity.cycleSideMode(values[dirIndex], id < 100);
            return true;
        }
        return super.clickMenuButton(player, id);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem().copy();
        ItemStack moving = original.copy();
        if (index < MACHINE_SLOTS) {
            if (!moveItemStackTo(moving, MACHINE_SLOTS, this.slots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean moved;
            if (moving.getItem() instanceof CrystallizedResidueItem) {
                moved = moveItemStackTo(moving, CRYSTAL, CRYSTAL + 1, false);
            } else if (moving.getItem() instanceof StorageUpgradeItem) {
                moved = moveItemStackTo(moving, BATTERY, BATTERY + 1, false);
            } else if (moving.getItem() instanceof SpeedUpgradeItem || moving.getItem() instanceof EfficiencyUpgradeItem) {
                moved = moveItemStackTo(moving, UPGRADES, UPGRADES + 2, false);
            } else {
                return ItemStack.EMPTY;
            }
            if (!moved) return ItemStack.EMPTY;
        }
        slot.setByPlayer(moving.isEmpty() ? ItemStack.EMPTY : moving);
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.RESIDUE_EXTRACTOR.get());
    }
}
