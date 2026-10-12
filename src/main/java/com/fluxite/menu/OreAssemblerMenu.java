package com.fluxite.menu;

import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.inventory.OreAssemblerItemHandler;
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

public class OreAssemblerMenu extends AbstractContainerMenu {

    public final OreAssemblerBlockEntity blockEntity;
    private final OreAssemblerItemHandler itemHandler;
    private final ContainerLevelAccess access;

    public OreAssemblerMenu(int windowId, Inventory playerInv, OreAssemblerBlockEntity blockEntity) {
        super(ModMenus.ORE_ASSEMBLER_MENU.get(), windowId);
        this.blockEntity = blockEntity;
        this.itemHandler = blockEntity.getItemHandler();
        this.access = blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;

        int cx = 88;
        int cy = 78;

        addSlot(new SlotItemHandler(itemHandler, OreAssemblerBlockEntity.ORE_SLOT, cx - 8, cy - 26));
        addSlot(new SlotItemHandler(itemHandler, OreAssemblerBlockEntity.OUTPUT_SLOT, cx - 8, cy + 18) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        addSlot(new SlotItemHandler(itemHandler, OreAssemblerBlockEntity.BATTERY_SLOT, 150, 20));
        addSlot(new SlotItemHandler(itemHandler, OreAssemblerBlockEntity.UPGRADE_SLOT_A, 150, 40));
        addSlot(new SlotItemHandler(itemHandler, OreAssemblerBlockEntity.UPGRADE_SLOT_B, 150, 58));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 142 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 200));
        }
    }

    /** Client-side factory used by the registered MenuType. */
    public static OreAssemblerMenu fromNetwork(int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = playerInv.player.level().getBlockEntity(pos);
        if (!(be instanceof OreAssemblerBlockEntity oreAssembler)) {
            throw new IllegalStateException("No Fluxite Ore Assembler block entity at " + pos);
        }
        return new OreAssemblerMenu(windowId, playerInv, oreAssembler);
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

        ItemStack original = slot.getItem();
        ItemStack moving = original.copy();
        int machineSlotCount = OreAssemblerBlockEntity.SLOT_COUNT;

        if (index < machineSlotCount) {
            if (!moveItemStackTo(original, machineSlotCount, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean moved;
            if (original.getItem() instanceof StorageUpgradeItem) {
                moved = moveItemStackTo(original, OreAssemblerBlockEntity.BATTERY_SLOT,
                        OreAssemblerBlockEntity.BATTERY_SLOT + 1, false);
            } else if (original.getItem() instanceof SpeedUpgradeItem || original.getItem() instanceof EfficiencyUpgradeItem) {
                moved = moveItemStackTo(original, OreAssemblerBlockEntity.UPGRADE_SLOT_A,
                        OreAssemblerBlockEntity.UPGRADE_SLOT_B + 1, false);
            } else {
                moved = moveItemStackTo(original, OreAssemblerBlockEntity.ORE_SLOT,
                        OreAssemblerBlockEntity.ORE_SLOT + 1, false);
            }
            if (!moved) return ItemStack.EMPTY;
        }

        if (original.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return moving;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.ORE_ASSEMBLER.get());
    }
}
