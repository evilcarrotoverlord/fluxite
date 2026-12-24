package com.fluxite.menu;

import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import com.fluxite.block.FluxiteContainerBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import com.fluxite.inventory.ContainerItemHandler;

/** Slots 0-127 are the container (16 columns x 8 rows), then the player's inventory.
 *  The coordinates must match {@link FluxiteContainerScreen}'s drawing constants. */
public class FluxiteContainerMenu extends AbstractContainerMenu {

    public static final int COLUMNS = 16;
    public static final int ROWS = 8;
    public static final int GRID_X = 8;
    public static final int GRID_Y = 26;
    public static final int IMAGE_WIDTH = GRID_X * 2 + COLUMNS * 18;           // 304
    public static final int INVENTORY_X = (IMAGE_WIDTH - 9 * 18) / 2;           // centred under the grid
    public static final int INVENTORY_LABEL_Y = GRID_Y + ROWS * 18 + 8;
    public static final int INVENTORY_Y = INVENTORY_LABEL_Y + 12;
    public static final int HOTBAR_Y = INVENTORY_Y + 58;
    public static final int IMAGE_HEIGHT = HOTBAR_Y + 18 + 8;

    public final FluxiteContainerBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    /** Client side: reads the block position the server wrote with openMenu(provider, pos). */
    public FluxiteContainerMenu(int id, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(id, playerInventory, playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    public FluxiteContainerMenu(int id, Inventory playerInventory, BlockEntity entity) {
        super(ModMenus.FLUXITE_CONTAINER_MENU.get(), id);
        if (!(entity instanceof FluxiteContainerBlockEntity be)) {
            throw new IllegalStateException("No Fluxite Container block entity for this menu");
        }
        this.blockEntity = be;
        this.access = ContainerLevelAccess.create(be.getLevel(), be.getBlockPos());

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                addSlot(new SlotItemHandler(be.getInventory(), col + row * COLUMNS, GRID_X + col * 18 + 1, GRID_Y + row * 18 + 1) {
                    @Override
                    public int getMaxStackSize(ItemStack stack) {
                        return stack.getMaxStackSize() * ContainerItemHandler.STACK_MULTIPLIER;
                    }
                });
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, INVENTORY_X + col * 18 + 1, INVENTORY_Y + row * 18 + 1));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18 + 1, HOTBAR_Y + 1));
        }

        // Only the server counts viewers (the client menu is built from the network packet).
        if (!playerInventory.player.level().isClientSide) be.viewerOpened();
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) this.blockEntity.viewerClosed();
    }

    /** Vanilla's swap moves a whole slot into the cursor or hotbar, which must never happen with
     *  more than a normal stack. */
    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        if (slotId >= 0 && slotId < FluxiteContainerBlockEntity.SLOTS) {
            ItemStack held = this.slots.get(slotId).getItem();
            if (held.getCount() > held.getMaxStackSize()) {
                if (type == ClickType.SWAP) {
                    // Number key onto an empty hotbar slot: take one normal stack.
                    if (player.getInventory().getItem(button).isEmpty()) {
                        player.getInventory().setItem(button,
                                this.blockEntity.getInventory().extractItem(slotId, held.getMaxStackSize(), false));
                    }
                    return;
                }
                if (type == ClickType.PICKUP && !getCarried().isEmpty()
                        && !ItemStack.isSameItemSameComponents(held, getCarried())) {
                    return;
                }
            }
        }
        super.clicked(slotId, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem();
        ItemStack copy = original.copy();
        int containerEnd = FluxiteContainerBlockEntity.SLOTS;

        if (index < containerEnd) {
            // Move up to one normal stack, then take what moved out through the handler.
            ItemStack moving = original.copyWithCount(Math.min(original.getCount(), original.getMaxStackSize()));
            int before = moving.getCount();
            if (!moveItemStackTo(moving, containerEnd, this.slots.size(), true)) return ItemStack.EMPTY;
            this.blockEntity.getInventory().extractItem(index, before - moving.getCount(), false);
        } else {
            // Top up matching stacks first, then use empty slots (also works for unstackables).
            ItemStackHandler inventory = this.blockEntity.getInventory();
            ItemStack rest = original.copy();
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < containerEnd && !rest.isEmpty(); i++) {
                    if (inventory.getStackInSlot(i).isEmpty() == (pass == 1)) rest = inventory.insertItem(i, rest, false);
                }
            }
            if (rest.getCount() == original.getCount()) return ItemStack.EMPTY;
            slot.setByPlayer(rest);
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.FLUXITE_CONTAINER.get());
    }
}
