package com.fluxite.block;

import com.fluxite.menu.ReceiverMenu;
import com.fluxite.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Sits in a ring around the receiver. Each complete ring (radius 1 = 8 blocks, radius 2 =
 * 16, radius 3 = 24, radius 4 = 32) doubles the receiver's capacity and throughput - see
 * ReceiverBlockEntity#refreshStructureCapacity. Block state picks which bone set
 * of collector_extender.geo.json renders: "collector extender s-w" for straight
 * sides, "collector extender w" for corners.
 *
 * Rotation is GeckoLib's GeoBlockRenderer#rotateBlock driven entirely by FACING
 * (NORTH=180, SOUTH=90, EAST=0, WEST=270), so FACING is the per-slot preimage that
 * lands the authored pieces per the placement table: north/northwest/south/southeast
 * -> 90 ccw, west/southwest -> 180, northeast/east -> 90 cw.
 */
public class CollectorExtenderBlock extends Block implements EntityBlock {
    /** The model (collector_extender.geo.json) is a flat ring piece 14/16 of a block tall and
     *  roughly fills its cell, so the hitbox mirrors that instead of a full cube. A full-cube
     *  shape would make the occlusion shape full too, culling neighbouring blocks' faces against
     *  it and breaking the geo model's textures. The block still blocks light like a solid block
     *  (only directly under/around its footprint); the geo renderer samples the light above its
     *  own cell so the model never renders black. */
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);
    public static final BooleanProperty CORNER = BooleanProperty.create("corner");
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public CollectorExtenderBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(CORNER, false)
                .setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CORNER, FACING);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CollectorExtenderBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Blocks light like a solid block (light level drops to 0 at the block and below it), so
     *  sunlight does not pass through. The geo renderer compensates by lighting itself from the
     *  cell above, like a regular block's faces do. The occlusion shape stays the 14/16 hitbox,
     *  so neighbours only get ambient-occlusion shading under the actual footprint. */
    @Override
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return level.getMaxLightLevel();
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        // Find the connected receiver (same ±4 scan as calculateRingState).
        BlockPos receiverPos = findConnectedReceiver(level, pos);
        if (receiverPos == null) return InteractionResult.PASS;
        BlockEntity be = level.getBlockEntity(receiverPos);
        if (be instanceof ReceiverBlockEntity receiver) {
            player.openMenu(new MenuProvider() {
                @Override
                public Component getDisplayName() {
                    return Component.translatable("container.fluxite.receiver");
                }

                @Nullable
                @Override
                public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player p) {
                    return new ReceiverMenu(containerId, playerInventory, receiver);
                }
            }, receiverPos);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    /** Scans ±4 for a ReceiverBlock and returns its pos, or null. */
    private static @Nullable BlockPos findConnectedReceiver(Level level, BlockPos pos) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos check = pos.offset(dx, 0, dz);
                if (level.getBlockState(check).is(ModBlocks.RECEIVER.get())) return check;
            }
        }
        return null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return calculateRingState(context.getLevel(), context.getClickedPos(), this.defaultBlockState());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level, BlockPos currentPos, BlockPos facingPos) {
        return calculateRingState(level, currentPos, state);
    }

   private BlockState calculateRingState(LevelAccessor level, BlockPos pos, BlockState currentState) {
		// Scan wide enough for the outermost ring (radius 4) to find its receiver.
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				if (dx == 0 && dz == 0) continue;

				BlockPos checkPos = pos.offset(dx, 0, dz);
				if (level.getBlockState(checkPos).is(ModBlocks.RECEIVER.get())) {
					int cx = -dx;
					int cz = -dz;

					// GeckoLib yaw-rotates the model off FACING (rotateBlock: NORTH=180,
					// SOUTH=90, EAST=0, WEST=270), so FACING is the preimage of each slot's
					// desired turn. User table: N/NW/S/SE = 90 CCW, W/SW = 180,
					// NE/E = 90 CW.
					boolean isCorner = Math.abs(cx) == Math.abs(cz);
					Direction facing;
					if (isCorner) {
						if (cx < 0 && cz > 0) facing = Direction.NORTH;   // SW corner -> 180
						else if (cx > 0 && cz > 0) facing = Direction.WEST;   // SE corner -> 90 CCW
						else if (cx < 0 && cz < 0) facing = Direction.EAST;   // NW corner -> 90 CCW
						else facing = Direction.SOUTH;                              // NE corner -> 90 CW
					} else if (Math.abs(cx) > Math.abs(cz)) {
						facing = cx > 0 ? Direction.SOUTH : Direction.NORTH;   // E -> 90 CW, W -> 180
					} else {
						facing = cz < 0 ? Direction.EAST : Direction.WEST;   // N straight -> 0 yaw, S straight -> 270 yaw
					}

					return currentState.setValue(CORNER, isCorner).setValue(FACING, facing);
				}
			}
		}
		return currentState.setValue(CORNER, false).setValue(FACING, Direction.NORTH);
	}
}
