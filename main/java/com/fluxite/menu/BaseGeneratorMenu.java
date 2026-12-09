package com.fluxite.menu;

import com.fluxite.block.BaseGeneratorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.ItemStackHandler;



public abstract class BaseGeneratorMenu extends AbstractContainerMenu {

    public final BaseGeneratorBlockEntity blockEntity;
    protected final ItemStackHandler itemHandler;
    private final ContainerLevelAccess access;

    protected BaseGeneratorMenu(MenuType<?> type, int windowId, Inventory playerInv, BaseGeneratorBlockEntity blockEntity) {
        super(type, windowId);
        this.blockEntity = blockEntity;
        this.itemHandler = blockEntity.getItemHandler();
        this.access = blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;

        addMachineSlots();

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 106 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 164));
        }
    }

    protected abstract void addMachineSlots();
    protected abstract int getMachineSlotCount();
    protected abstract Block getBlock();

    protected static <T extends BaseGeneratorBlockEntity, M extends BaseGeneratorMenu> M fromNetwork(
            int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf,
            Class<T> beClass, TriFunction<Integer, Inventory, T, M> factory) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = playerInv.player.level().getBlockEntity(pos);
        if (!beClass.isInstance(be)) {
            throw new IllegalStateException("No " + beClass.getSimpleName() + " block entity at " + pos);
        }
        return factory.apply(windowId, playerInv, beClass.cast(be));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;

        ItemStack original = slot.getItem();
        ItemStack moving = original.copy();
        int machineSlotCount = getMachineSlotCount();

        if (index < machineSlotCount) {
            if (!moveItemStackTo(original, machineSlotCount, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!moveItemStackTo(original, 0, machineSlotCount, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (original.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return moving;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, getBlock());
    }
}
