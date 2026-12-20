package com.fluxite.block;

import com.fluxite.menu.DysonTerminalMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class DysonTerminalBlock extends Block implements EntityBlock {
	// Matches the solid part of the geo model: thin plates and the 14x14 matrix core.
	// The plain full-cube shape left invisible collision at the corners and above the top plate.
	private static final VoxelShape SHAPE = Shapes.or(
			Block.box(0, 0, 0, 16, 2, 16),
			Block.box(0, 10, 0, 16, 12, 16),
			Block.box(1, 2, 1, 15, 10, 15));
	// Rough 8x8x8 hologram hitbox above the block when enabled.
	private static final VoxelShape SHAPE_WITH_HOLOGRAM = Shapes.or(SHAPE, Block.box(4, 16, 4, 12, 24, 12));

	public DysonTerminalBlock(Properties properties) {
		super(properties);
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new DysonTerminalBlockEntity(pos, state);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (!level.isClientSide() && placer instanceof Player player
				&& level.getBlockEntity(pos) instanceof DysonTerminalBlockEntity be) {
			be.owner = player.getUUID();
			be.setChanged();
			be.syncToClients();
		}
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer
				&& level.getBlockEntity(pos) instanceof DysonTerminalBlockEntity terminal) {
			if (terminal.owner == null) {
				terminal.owner = serverPlayer.getUUID();
				terminal.setChanged();
				terminal.syncToClients();
			} else if (!terminal.publicAccess && !terminal.owner.equals(serverPlayer.getUUID())) {
				serverPlayer.displayClientMessage(Component.literal("Only the owner can use this terminal"), true);
				return InteractionResult.FAIL;
			}
			serverPlayer.openMenu(new MenuProvider() {
				@Override
				public Component getDisplayName() {
					return Component.translatable("container.fluxite.dyson_terminal");
				}

				@Override
				public AbstractContainerMenu createMenu(int id, Inventory inv, Player p) {
					return new DysonTerminalMenu(id, inv, terminal);
				}
			}, pos);
		}
		return InteractionResult.sidedSuccess(level.isClientSide());
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return level.getBlockEntity(pos) instanceof DysonTerminalBlockEntity be && be.hologram ? SHAPE_WITH_HOLOGRAM : SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return getShape(state, level, pos, context);
	}

	@Override
	public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
		if (!state.is(newState.getBlock())) {
			BlockPos lightPos = pos.above();
			if (level.getBlockState(lightPos).is(net.minecraft.world.level.block.Blocks.LIGHT)) {
				level.removeBlock(lightPos, false);
			}
		}
		super.onRemove(state, level, pos, newState, movedByPiston);
	}
}
