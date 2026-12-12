package com.fluxite.menu;

import com.fluxite.block.FluxmeterBlockEntity;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public class FluxmeterMenu extends AbstractContainerMenu {

	public final FluxmeterBlockEntity blockEntity;
	private final ContainerLevelAccess access;

	public FluxmeterMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
		this(containerId, playerInventory, playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
	}

	public FluxmeterMenu(int containerId, Inventory playerInventory, BlockEntity entity) {
		super(ModMenus.FLUXMETER_MENU.get(), containerId);
		if (entity instanceof FluxmeterBlockEntity meter) {
			this.blockEntity = meter;
		} else {
			throw new IllegalStateException("Incorrect block entity class");
		}
		this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

		for (int row = 0; row < 3; ++row) {
			for (int col = 0; col < 9; ++col) {
				this.addSlot(new net.minecraft.world.inventory.Slot(playerInventory,
						col + row * 9 + 9, 8 + col * 18, 116 + row * 18));
			}
		}
		for (int col = 0; col < 9; ++col) {
			this.addSlot(new net.minecraft.world.inventory.Slot(playerInventory, col, 8 + col * 18, 174));
		}
	}

	@Override
	public boolean clickMenuButton(Player player, int id) {
		if (id == FluxmeterBlockEntity.BUTTON_TOGGLE_LIMIT) {
			blockEntity.toggleLimit();
			return true;
		}
		int base = id >= FluxmeterBlockEntity.BUTTON_SIDE_MODE_REVERSE
				? FluxmeterBlockEntity.BUTTON_SIDE_MODE_REVERSE : FluxmeterBlockEntity.BUTTON_SIDE_MODE_BASE;
		int index = id - base;
		Direction[] values = Direction.values();
		if (index >= 0 && index < values.length) {
			blockEntity.cycleFace(values[index], base == FluxmeterBlockEntity.BUTTON_SIDE_MODE_BASE);
			return true;
		}
		return super.clickMenuButton(player, id);
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(this.access, player, ModBlocks.FLUXMETER.get());
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	public BlockPos pos() {
		return blockEntity.getBlockPos();
	}
}
