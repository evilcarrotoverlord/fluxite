package com.fluxite.menu;

import com.fluxite.block.FluxiteAssemblerBlockEntity;
import com.fluxite.inventory.AssemblerItemHandler;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Slot order: 0-7 inputs (octagon around the centre), 8 output (centre), 9 battery,
 *  10-11 upgrades (right-hand column), then the player's inventory. The coordinates here
 *  must match FluxiteAssemblerScreen's drawing constants. */
public class FluxiteAssemblerMenu extends AbstractContainerMenu {

    public final FluxiteAssemblerBlockEntity blockEntity;
    private final AssemblerItemHandler itemHandler;
    private final ContainerLevelAccess access;

    public FluxiteAssemblerMenu(int windowId, Inventory playerInv, FluxiteAssemblerBlockEntity blockEntity) {
        super(ModMenus.ASSEMBLER_MENU.get(), windowId);
        this.blockEntity = blockEntity;
        this.itemHandler = blockEntity.getItemHandler();
        this.access = blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;

        // 8 input slots in an octagon around the center output (index 8),
        // starting at the top and going clockwise. Pushed down from the top
        // of the panel so it doesn't overlap the title/energy bar text.
        int cx = 78;
        int cy = 74;
        int radius = 27;
        double[] anglesDeg = {90, 45, 0, -45, -90, -135, 180, 135};
        for (int i = 0; i < FluxiteAssemblerBlockEntity.INPUT_SLOT_COUNT; i++) {
            double rad = Math.toRadians(anglesDeg[i]);
            int sx = cx + (int) Math.round(radius * Math.cos(rad)) - 8;
            int sy = cy - (int) Math.round(radius * Math.sin(rad)) - 8;
            addSlot(new SlotItemHandler(itemHandler, i, sx, sy));
        }

        addSlot(new SlotItemHandler(itemHandler, FluxiteAssemblerBlockEntity.OUTPUT_SLOT, cx - 8, cy - 8) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false; // machine-writes-only, see AssemblerItemHandler
            }
        });

        // Top-right column: battery slot (powerslot.png look), then the 2
        // universal speed/efficiency upgrade slots (upgradeslot.png look).
        addSlot(new SlotItemHandler(itemHandler, FluxiteAssemblerBlockEntity.BATTERY_SLOT, 150, 20));
        addSlot(new SlotItemHandler(itemHandler, FluxiteAssemblerBlockEntity.UPGRADE_SLOT_A, 150, 40));
        addSlot(new SlotItemHandler(itemHandler, FluxiteAssemblerBlockEntity.UPGRADE_SLOT_B, 150, 58));

        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 142 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 200));
        }
    }

    /** Client-side factory used by the registered MenuType; reads the BlockPos written by openMenu(provider, pos). */
    public static FluxiteAssemblerMenu fromNetwork(int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = playerInv.player.level().getBlockEntity(pos);
        if (!(be instanceof FluxiteAssemblerBlockEntity assembler)) {
            throw new IllegalStateException("No Fluxite Assembler block entity at " + pos);
        }
        return new FluxiteAssemblerMenu(windowId, playerInv, assembler);
    }

    /** Routes the side popup's cycle buttons (forward id = BASE + Direction.ordinal(), reverse
     *  id = +100) through the vanilla generic container-button packet, as the Beacon/Loom GUIs do. */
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
        int machineSlotCount = FluxiteAssemblerBlockEntity.SLOT_COUNT;

        if (index < machineSlotCount) {
            // moving from a machine slot into player inventory
            if (!moveItemStackTo(original, machineSlotCount, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // moving from player inventory into the machine - battery upgrades go to
            // slot 9, speed/efficiency upgrades to slots 10-11, everything else tries inputs.
            boolean moved;
            if (original.getItem() instanceof StorageUpgradeItem) {
                moved = moveItemStackTo(original, FluxiteAssemblerBlockEntity.BATTERY_SLOT, FluxiteAssemblerBlockEntity.BATTERY_SLOT + 1, false);
            } else if (original.getItem() instanceof SpeedUpgradeItem || original.getItem() instanceof EfficiencyUpgradeItem) {
                moved = moveItemStackTo(original, FluxiteAssemblerBlockEntity.UPGRADE_SLOT_A, FluxiteAssemblerBlockEntity.UPGRADE_SLOT_B + 1, false);
            } else {
                moved = moveItemStackTo(original, 0, FluxiteAssemblerBlockEntity.INPUT_SLOT_COUNT, false);
            }
            if (!moved) return ItemStack.EMPTY;
        }

        if (original.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return moving;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.FLUXITE_ASSEMBLER.get());
    }
}
