package com.fluxite.menu;

import com.fluxite.block.FluxiteFurnaceBlockEntity;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Menu slots match the handler: 0-3 inputs, 4-7 outputs, 8 storage, 9-10 upgrades, then the player.
 *  Layout constants are shared with {@link FluxiteFurnaceScreen}. */
public class FluxiteFurnaceMenu extends AbstractContainerMenu {

    public static final int IMAGE_WIDTH = 176;
    public static final int IMAGE_HEIGHT = 206;
    public static final int LANE_X0 = 18;
    public static final int LANE_STEP = 32;
    public static final int INPUT_Y = 48;
    public static final int OUTPUT_Y = 92;
    public static final int UPGRADE_X = 150;
    public static final int INVENTORY_Y = 124;
    public static final int HOTBAR_Y = 182;

    public final FluxiteFurnaceBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    /** Client side. */
    public FluxiteFurnaceMenu(int id, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(id, playerInventory, playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    public FluxiteFurnaceMenu(int id, Inventory playerInventory, BlockEntity entity) {
        super(ModMenus.FLUXITE_FURNACE_MENU.get(), id);
        if (!(entity instanceof FluxiteFurnaceBlockEntity be)) {
            throw new IllegalStateException("No Fluxite Furnace block entity for this menu");
        }
        this.blockEntity = be;
        this.access = ContainerLevelAccess.create(be.getLevel(), be.getBlockPos());

        for (int lane = 0; lane < FluxiteFurnaceBlockEntity.LANES; lane++) {
            addSlot(new SlotItemHandler(be.getInventory(), lane, LANE_X0 + lane * LANE_STEP, INPUT_Y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return be.isSmeltable(stack);
                }
            });
        }
        for (int lane = 0; lane < FluxiteFurnaceBlockEntity.LANES; lane++) {
            addSlot(new SlotItemHandler(be.getInventory(), lane + FluxiteFurnaceBlockEntity.LANES,
                    LANE_X0 + lane * LANE_STEP, OUTPUT_Y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;   // results only
                }
            });
        }
        addSlot(new SlotItemHandler(be.getInventory(), FluxiteFurnaceBlockEntity.STORAGE_SLOT, UPGRADE_X, 48));
        addSlot(new SlotItemHandler(be.getInventory(), FluxiteFurnaceBlockEntity.UPGRADE_SLOT_A, UPGRADE_X, 70));
        addSlot(new SlotItemHandler(be.getInventory(), FluxiteFurnaceBlockEntity.UPGRADE_SLOT_B, UPGRADE_X, 92));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        int direction = id % FluxiteFurnaceBlockEntity.BUTTON_SIDE_MODE_REVERSE;
        if (direction < 0 || direction >= Direction.values().length) return false;
        this.blockEntity.cycleSideMode(Direction.values()[direction],
                id < FluxiteFurnaceBlockEntity.BUTTON_SIDE_MODE_REVERSE);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack moving = slot.getItem().copy();
        ItemStack copy = moving.copy();
        int machineEnd = FluxiteFurnaceBlockEntity.SLOT_COUNT;

        boolean moved;
        if (index < machineEnd) {
            moved = moveItemStackTo(moving, machineEnd, this.slots.size(), true);
        } else if (moving.getItem() instanceof StorageUpgradeItem) {
            moved = moveItemStackTo(moving, FluxiteFurnaceBlockEntity.STORAGE_SLOT,
                    FluxiteFurnaceBlockEntity.STORAGE_SLOT + 1, false);
        } else if (moving.getItem() instanceof SpeedUpgradeItem || moving.getItem() instanceof EfficiencyUpgradeItem) {
            moved = moveItemStackTo(moving, FluxiteFurnaceBlockEntity.UPGRADE_SLOT_A,
                    FluxiteFurnaceBlockEntity.UPGRADE_SLOT_B + 1, false);
        } else {
            moved = this.blockEntity.isSmeltable(moving)
                    && moveItemStackTo(moving, 0, FluxiteFurnaceBlockEntity.LANES, false);
        }
        if (!moved) return ItemStack.EMPTY;
        slot.setByPlayer(moving); // through the handler, so the change is saved
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.FLUXITE_FURNACE.get());
    }
}
