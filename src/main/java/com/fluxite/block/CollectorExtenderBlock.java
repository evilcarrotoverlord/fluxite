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

public class CollectorExtenderBlock extends Block implements EntityBlock {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);
    public static final BooleanProperty CORNER = BooleanProperty.create("corner");
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final int MAX_RING = 5;
    private static boolean REFRESHING;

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
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;

        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CollectorExtenderBlockEntity extender && extender.isLinked()) {
            BlockPos receiverPos = extender.getLinkedReceiver();
            if (receiverPos != null && level.getBlockEntity(receiverPos) instanceof ReceiverBlockEntity receiver) {
                serverPlayer.openMenu(new MenuProvider() {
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
        }
        return InteractionResult.PASS;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        // The block being placed is not in the world yet, so pass it in as `self` - otherwise
        // the ring it is completing still reads as one piece short and the piece drops in
        // unbent, then snaps around a moment later once onPlace fires.
        return calculateRingState(context.getLevel(), pos, this.defaultBlockState(), pos);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level, BlockPos currentPos, BlockPos facingPos) {
        return calculateRingState(level, currentPos, state, null);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!isMoving) refreshAround(level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        super.onRemove(state, level, pos, newState, isMoving);
        if (!isMoving) refreshAround(level, pos);
    }

    /**
     * Re-links every extender that a change at {@code center} can affect.
     *
     * <p>Linking is decided per receiver, not per block: the last piece of a ring has to
     * re-link the pieces on the opposite side, which sit up to ten blocks away on a
     * radius-5 ring. Re-evaluating only the neighbourhood of the changed block left those
     * far pieces unlinked, so the receiver never counted the ring (and only replacing the
     * receiver, whose state changes cascade round the ring, appeared to fix it). Finding
     * the receivers in range and rebuilding each whole ring avoids that.
     *
     * <p>The guard stops the setBlock calls below from bouncing straight back in here.
     */
    static void refreshAround(Level level, BlockPos center) {
        if (level.isClientSide() || REFRESHING) return;
        REFRESHING = true;
        try {
            for (int dx = -MAX_RING; dx <= MAX_RING; dx++) {
                for (int dz = -MAX_RING; dz <= MAX_RING; dz++) {
                    BlockPos receiverPos = center.offset(dx, 0, dz);
                    if (level.getBlockState(receiverPos).is(ModBlocks.RECEIVER.get())) {
                        refreshReceiver(level, receiverPos);
                    }
                }
            }
        } finally {
            REFRESHING = false;
        }
    }

    /** Re-evaluates every extender in one receiver's ring area and pushes the new ring
     *  count/capacity to that receiver straight away instead of waiting for its poll. */
    private static void refreshReceiver(Level level, BlockPos receiverPos) {
        for (int dx = -MAX_RING; dx <= MAX_RING; dx++) {
            for (int dz = -MAX_RING; dz <= MAX_RING; dz++) {
                BlockPos pos = receiverPos.offset(dx, 0, dz);
                BlockState current = level.getBlockState(pos);
                if (!(current.getBlock() instanceof CollectorExtenderBlock)) continue;
                BlockState next = calculateRingState(level, pos, current, null);
                if (!next.equals(current)) {
                    level.setBlock(pos, next, Block.UPDATE_ALL);
                }
            }
        }
        if (level.getBlockEntity(receiverPos) instanceof ReceiverBlockEntity receiver) {
            receiver.refreshStructureCapacity();
        }
    }

    /**
 * @param self the position being placed, which is not in the world yet and so has to be
 *             counted as an extender by hand, or null when the block is already placed.
 */
    private static BlockState calculateRingState(LevelAccessor level, BlockPos pos, BlockState currentState,
                                                 @Nullable BlockPos self) {
        // Facing is decided by the nearest receiver in range alone, so a piece dropped into a
        // half-built ring bends into place straight away instead of waiting on the last piece.
        BlockPos receiverPos = findReceiverInRange(level, pos);
        if (level.getBlockEntity(pos) instanceof CollectorExtenderBlockEntity extender) {
            // Linking is stricter: it needs every ring from the receiver out to this piece's
            // own radius filled in, so a broken ring drops its links and stops opening menus.
            int radius = receiverPos == null
                    ? 0
                    : Math.max(Math.abs(receiverPos.getX() - pos.getX()),
                            Math.abs(receiverPos.getZ() - pos.getZ()));
            extender.setLinkedReceiver(radius > 0 && ringsFormedUpTo(level, receiverPos, radius, self)
                    ? receiverPos : null);
        }
        if (receiverPos == null) {
            return currentState.setValue(CORNER, false).setValue(FACING, Direction.NORTH);
        }

        int dx = receiverPos.getX() - pos.getX();
        int dz = receiverPos.getZ() - pos.getZ();
        boolean isCorner = Math.abs(dx) == Math.abs(dz);
        return currentState.setValue(CORNER, isCorner).setValue(FACING, facingFor(dx, dz, isCorner));
    }

    /** Closest receiver on the same level within MAX_RING, ignoring whether its rings are built. */
    private static @Nullable BlockPos findReceiverInRange(LevelAccessor level, BlockPos pos) {
        for (int radius = 1; radius <= MAX_RING; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    BlockPos candidate = pos.offset(dx, 0, dz);
                    if (level.getBlockState(candidate).is(ModBlocks.RECEIVER.get())) return candidate;
                }
            }
        }
        return null;
    }

    private static boolean ringsFormedUpTo(LevelAccessor level, BlockPos center, int upTo, @Nullable BlockPos self) {
        for (int radius = 1; radius <= upTo; radius++) {
            if (!isRingComplete(level, center, radius, self)) return false;
        }
        return true;
    }

    private static boolean isRingComplete(LevelAccessor level, BlockPos center, int radius, @Nullable BlockPos self) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                BlockPos check = center.offset(dx, 0, dz);
                if (self != null && check.equals(self)) continue;
                if (!(level.getBlockState(check).getBlock() instanceof CollectorExtenderBlock)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * FACING for each slot around a receiver, in terms of the piece's own offset from the
     * receiver. GeckoLib yaw-rotates the model off FACING (rotateBlock: NORTH=180, SOUTH=0,
     * WEST=90, EAST=270), so each entry is the preimage of the turn that slot needs.
     *
     * <p>Straight ("collector extender s-w") is authored reaching north+south, so it is used
     * unrotated on the east/west ring edges and turned a quarter on the north/south edges.
     * Corner ("collector extender w") is authored reaching north+west, so each corner takes the
     * turn that lands its two connectors on the two faces its ring neighbours sit on:
     * north-west wants north+east, north-east wants north+west, south-west wants south+east,
     * and south-east wants south+west.
     *
     * @param dx receiver.x - piece.x, so the piece's own offset from the receiver is -dx.
     */
    private static Direction facingFor(int dx, int dz, boolean isCorner) {
        int cx = -dx;
        int cz = -dz;
        if (isCorner) {
            if (cx < 0 && cz < 0) return Direction.EAST;    // north-west corner -> north+east
            if (cx > 0 && cz < 0) return Direction.SOUTH;   // north-east corner -> north+west
            if (cx < 0 && cz > 0) return Direction.NORTH;   // south-west corner -> south+east
            return Direction.WEST;                           // south-east corner -> south+west
        }
        if (Math.abs(cx) > Math.abs(cz)) {
            return cx > 0 ? Direction.SOUTH : Direction.NORTH;   // east edge -> unrotated, west edge -> half turn
        }
        return cz < 0 ? Direction.EAST : Direction.WEST;         // north edge -> quarter turn, south edge -> other quarter
    }
}
