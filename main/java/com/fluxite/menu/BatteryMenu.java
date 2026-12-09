package com.fluxite.menu;

import com.fluxite.block.BatteryFaceMode;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.data.BatteryData;
import com.fluxite.inventory.BatteryItemHandler;
import com.fluxite.inventory.BatteryItemStackHandler;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;

/** The Fluxite Battery's menu, shared by the placed block and the held item. Slot order: 0
 *  storage-cell upgrade slot, 1 charge slot, then the player's inventory. The face buttons send
 *  vanilla clickMenuButton messages: ids 0-5 cycle a face forward (DISABLED -> NEUTRAL -> PUSH ->
 *  PULL), ids 100-105 cycle it backwards. On the block the mode writes through to its face map;
 *  on the held item it rewrites the stack's BatteryData component. */
public class BatteryMenu extends AbstractContainerMenu {

    public final FluxiteBatteryBlockEntity blockEntity;
    public final InteractionHand hand;
    public final ItemStack batteryStack;

    private final BatteryItemHandler blockHandler;
    private final BatteryItemStackHandler stackHandler;
    private final ContainerLevelAccess access;

    /** Block-backed: the battery placed in the world. */
    public BatteryMenu(int windowId, Inventory playerInv, FluxiteBatteryBlockEntity blockEntity) {
        super(ModMenus.BATTERY_MENU.get(), windowId);
        this.blockEntity = blockEntity;
        this.hand = null;
        this.batteryStack = ItemStack.EMPTY;
        this.blockHandler = blockEntity.getItemHandler();
        this.stackHandler = null;
        this.access = blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;
        addBatterySlots();
        addPlayerSlots(playerInv);
    }

    /** Item-backed: the battery held in the given hand. */
    public BatteryMenu(int windowId, Inventory playerInv, InteractionHand hand) {
        super(ModMenus.BATTERY_MENU.get(), windowId);
        this.blockEntity = null;
        this.hand = hand;
        this.batteryStack = playerInv.player.getItemInHand(hand);
        this.blockHandler = null;
        this.stackHandler = new BatteryItemStackHandler(batteryStack);
        this.access = ContainerLevelAccess.NULL;
        addBatterySlots();
        addPlayerSlots(playerInv);
    }

    /** Client-side factory: reads the flavor byte written by the server (0 = block, 1 = hand). */
    public static BatteryMenu fromNetwork(int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        byte flavor = buf.readByte();
        if (flavor == 0) {
            BlockPos pos = buf.readBlockPos();
            BlockEntity be = playerInv.player.level().getBlockEntity(pos);
            if (!(be instanceof FluxiteBatteryBlockEntity battery)) {
                throw new IllegalStateException("No Fluxite Battery block entity at " + pos);
            }
            return new BatteryMenu(windowId, playerInv, battery);
        }
        InteractionHand hand = buf.readEnum(InteractionHand.class);
        return new BatteryMenu(windowId, playerInv, hand);
    }

    private void addBatterySlots() {
        addSlot(new SlotItemHandler(getHandler(), FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT, 8, 24));
        addSlot(new SlotItemHandler(getHandler(), FluxiteBatteryBlockEntity.CHARGE_SLOT, 70, 24));
    }

    private void addPlayerSlots(Inventory playerInv) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 106 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 164));
        }
    }

    /** Unified accessor over whichever handler backs this menu (block vs. held item). */
    public net.neoforged.neoforge.items.IItemHandler getHandler() {
        return blockHandler != null ? blockHandler : stackHandler;
    }

    /** True when this menu edits a placed block (false = held item). */
    public boolean isBlockMode() {
        return blockEntity != null;
    }

    /** Face-button clicks: 0-5 forward, 100-105 reverse, id%100 == Direction#get3DDataValue. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        int directionIndex = id % 100;
        boolean reverse = id >= 100;
        Direction direction = Direction.from3DDataValue(directionIndex);
        if (blockEntity != null) {
            blockEntity.cycleFace(direction, reverse);
            return true;
        }
        if (batteryStack.has(ModDataComponents.BATTERY_DATA.get())) {
            BatteryData current = batteryStack.getOrDefault(ModDataComponents.BATTERY_DATA.get(), BatteryData.empty());
            int[] faces = current.faces().clone();
            BatteryFaceMode mode = BatteryFaceMode.values()[faces[directionIndex]];
            BatteryFaceMode next = reverse ? mode.previous() : mode.next();
            faces[directionIndex] = next.ordinal();
            batteryStack.set(ModDataComponents.BATTERY_DATA.get(), current.withFaces(faces));
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;

        ItemStack original = slot.getItem();
        ItemStack moving = original.copy();
        int machineSlotCount = FluxiteBatteryBlockEntity.SLOT_COUNT;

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
        if (blockEntity != null) {
            return stillValid(access, player, ModBlocks.FLUXITE_BATTERY.get());
        }
        return !batteryStack.isEmpty();
    }
}