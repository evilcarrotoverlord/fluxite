package com.fluxite.menu;

import com.fluxite.block.DysonTerminalBlockEntity;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public class DysonTerminalMenu extends AbstractContainerMenu {
	public final DysonTerminalBlockEntity blockEntity;
	private final ContainerLevelAccess access;

	public DysonTerminalMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
		this(containerId, playerInventory, playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
	}

	public DysonTerminalMenu(int containerId, Inventory playerInventory, BlockEntity entity) {
		super(ModMenus.DYSON_TERMINAL_MENU.get(), containerId);
		if (entity instanceof DysonTerminalBlockEntity be) {
			this.blockEntity = be;
		} else {
			throw new IllegalStateException("Incorrect block entity class");
		}
		this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(this.access, player, ModBlocks.DYSON_TERMINAL.get());
	}
}
