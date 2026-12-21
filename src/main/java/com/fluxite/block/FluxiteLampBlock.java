package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** A dye-coloured fluxite lamp with six layouts.
 *
 *  CONFIG cycles 0..5:
 *    0 = layout 1, as authored
 *    1 = layout 1, 1config1 lowered 2 pixels
 *    2 = layout 1, 1config1 and 1config2 lowered 2 pixels
 *    3 = layout 2, both config bones off
 *    4 = layout 2 with 2config1 on
 *    5 = layout 2 with 2config2 on
 *
 *  The four side bones appear when a block is placed next to that side. */
public class FluxiteLampBlock extends BaseEntityBlock {

	public static final IntegerProperty CONFIG = IntegerProperty.create("config", 0, 5);
	public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
	public static final BooleanProperty EAST = BlockStateProperties.EAST;
	public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
	public static final BooleanProperty WEST = BlockStateProperties.WEST;

	/** Layout 2 with 2config1 on ("mode 2 config1"). Used by freshly placed lamps and the held item. */
	public static final int DEFAULT_CONFIG = 4;

	public static final com.mojang.serialization.MapCodec<FluxiteLampBlock> CODEC =
			simpleCodec(FluxiteLampBlock::new);

	private final DyeColor dyeColor;

	/** Defaults to the craftable cyan lamp; registered coloured blocks use the other constructor. */
	public FluxiteLampBlock(Properties properties) {
		this(DyeColor.CYAN, properties);
	}

	public FluxiteLampBlock(DyeColor dyeColor, Properties properties) {
		super(properties);
		this.dyeColor = dyeColor;
		this.registerDefaultState(this.stateDefinition.any()
				.setValue(CONFIG, DEFAULT_CONFIG)
				.setValue(NORTH, false)
				.setValue(EAST, false)
				.setValue(SOUTH, false)
				.setValue(WEST, false));
	}

	@Override
	protected com.mojang.serialization.MapCodec<? extends FluxiteLampBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(CONFIG, NORTH, EAST, SOUTH, WEST);
	}

	public DyeColor getDyeColor() {
		return dyeColor;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return withAdjacency(this.defaultBlockState(), context.getLevel(), context.getClickedPos());
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
								   BlockPos neighborPos, boolean movedByPiston) {
		if (level.isClientSide()) return;
		BlockState updated = withAdjacency(state, level, pos);
		if (updated != state) {
			level.setBlock(pos, updated, Block.UPDATE_CLIENTS);
		}
	}

	@Override
	public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		super.onPlace(state, level, pos, oldState, movedByPiston);
		LampGroups.invalidate(level);
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
		super.onRemove(state, level, pos, newState, movedByPiston);
		LampGroups.invalidate(level);
	}

	private static BlockState withAdjacency(BlockState state, Level level, BlockPos pos) {
		return state
				.setValue(NORTH, hasNeighbor(level, pos, Direction.NORTH))
				.setValue(EAST, hasNeighbor(level, pos, Direction.EAST))
				.setValue(SOUTH, hasNeighbor(level, pos, Direction.SOUTH))
				.setValue(WEST, hasNeighbor(level, pos, Direction.WEST));
	}

	private static boolean hasNeighbor(Level level, BlockPos pos, Direction direction) {
		return !level.getBlockState(pos.relative(direction)).isAir();
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
											  Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
		if (stack.getItem() instanceof DyeItem dyeItem) {
			return recolor(dyeItem.getDyeColor(), stack, state, level, pos, player);
		}
		if (!isConfigurator(stack)) {
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}
		if (!level.isClientSide()) {
			int next = (state.getValue(CONFIG) + 1) % 6;
			level.setBlock(pos, state.setValue(CONFIG, next), Block.UPDATE_ALL);
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide());
	}

	private static ItemInteractionResult recolor(DyeColor color, ItemStack stack, BlockState state, Level level,
												 BlockPos pos, Player player) {
		BlockState target = com.fluxite.registry.ModBlocks.lamp(color).get().defaultBlockState();
		if (target.getBlock() == state.getBlock()) {
			return ItemInteractionResult.sidedSuccess(level.isClientSide());
		}
		if (!level.isClientSide()) {
			BlockState recolored = target
					.setValue(CONFIG, state.getValue(CONFIG))
					.setValue(NORTH, state.getValue(NORTH))
					.setValue(EAST, state.getValue(EAST))
					.setValue(SOUTH, state.getValue(SOUTH))
					.setValue(WEST, state.getValue(WEST));
			level.setBlock(pos, recolored, Block.UPDATE_ALL);
			level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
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
