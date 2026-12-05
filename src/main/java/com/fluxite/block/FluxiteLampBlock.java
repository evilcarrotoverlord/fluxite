package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** The fluxite lamp: a static glowing block that renders from fluxite_lamp.geo.json and emits light
 *  like a lamp (light level 15). No energy, no GUI.
 *
 *  Orientation is FACING (where the model's front points) + SPIN (roll about that front axis, 0..3),
 *  i.e. all 24 ways a cube can be turned. Clicking a face with a wrench (ability_core/configurator)
 *  turns the whole block 90 degrees about that face, clockwise as seen from outside the face; sneaking
 *  turns it the other way. See {@link LampOrientation} for the maths. */
public class FluxiteLampBlock extends BaseEntityBlock {

	public static final DirectionProperty FACING = BlockStateProperties.FACING;
	/** Roll about the FACING axis in quarter turns. Without it, a click along the lamp's own axis could not turn it. */
	public static final IntegerProperty SPIN = IntegerProperty.create("spin", 0, 3);

	public static final com.mojang.serialization.MapCodec<FluxiteLampBlock> CODEC =
			simpleCodec(FluxiteLampBlock::new);

	public FluxiteLampBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any()
				.setValue(FACING, Direction.NORTH)
				.setValue(SPIN, 0));
	}

	@Override
	protected com.mojang.serialization.MapCodec<? extends FluxiteLampBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, SPIN);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return this.defaultBlockState()
				.setValue(FACING, context.getNearestLookingDirection().getOpposite())
				.setValue(SPIN, 0);
	}

	/** Structure / world rotation: a turn about the vertical axis, applied to the whole orientation. */
	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		// Rotation.ordinal(): NONE 0, CLOCKWISE_90 1, CLOCKWISE_180 2, COUNTERCLOCKWISE_90 3.
		// Clockwise seen from above is a negative turn about +Y.
		LampOrientation.State next = LampOrientation.transform(state.getValue(FACING), state.getValue(SPIN),
				LampOrientation.rot(Direction.Axis.Y, -rotation.ordinal()));
		return state.setValue(FACING, next.facing()).setValue(SPIN, next.spin());
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
											  Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
		if (!isConfigurator(stack)) {
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}
		if (!level.isClientSide()) {
			LampOrientation.State next = LampOrientation.rotateAroundFace(
					state.getValue(FACING), state.getValue(SPIN), hitResult.getDirection(), player.isShiftKeyDown());
			level.setBlock(pos, state.setValue(FACING, next.facing()).setValue(SPIN, next.spin()), Block.UPDATE_ALL);
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide());
	}

	private static boolean isConfigurator(ItemStack stack) {
		if (stack.is(com.fluxite.registry.ModItems.ABILITY_CORE.get())) return true;
		net.minecraft.resources.ResourceLocation id = stack.getItem().builtInRegistryHolder().key().location();
		String path = id.getPath();
		return path.contains("configurator") || path.contains("wrench");
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new FluxiteLampBlockEntity(pos, state);
	}
}