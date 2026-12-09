package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The only block allowed to pull energy out of a receiver structure. Only placeable
 *  against the side of a capacitor and pops off if the capacitor is removed. FACING is
 *  the direction from the transformer toward the connected capacitor; GeckoLib's
 *  rotateBlock lands that direction on the model-south (+Z) end so the connection end
 *  presses against the capacitor and the glass (-Z) points outward. */
public class TransformerBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** Core silhouette per facing from transformer.geo.json: body [-6,1,1]/[12,14,6] and
     *  connection plate [-4,4,7]/[8,8,1], rotated by the renderer's 180° + GeckoLib rotateBlock
     *  (SOUTH=identity, NORTH=180°, EAST=+90°, WEST=-90°).
     *  The 4x4 glass stem is deliberately EXCLUDED - it is too thin to be worth aiming at and
     *  left a phantom hitbox poking out of the block. Thin frame/radiator fins are excluded too.
     *  The geo model still draws the stem; only the hitbox drops it. */
    private static final VoxelShape[] SHAPES = new VoxelShape[4];
    static {
        SHAPES[Direction.NORTH.get2DDataValue()] = Shapes.or(
                Block.box(2, 1, 1, 14, 15, 7),
                Block.box(4, 4, 0, 12, 12, 1));
        SHAPES[Direction.SOUTH.get2DDataValue()] = Shapes.or(
                Block.box(2, 1, 9, 14, 15, 15),
                Block.box(4, 4, 15, 12, 12, 16));
        SHAPES[Direction.WEST.get2DDataValue()] = Shapes.or(
                Block.box(1, 1, 2, 7, 15, 14),
                Block.box(0, 4, 4, 1, 12, 12));
        SHAPES[Direction.EAST.get2DDataValue()] = Shapes.or(
                Block.box(9, 1, 2, 15, 15, 14),
                Block.box(15, 4, 4, 16, 12, 12));
    }

    public TransformerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** Only places against the side of a capacitor: the transformer occupies the cell beyond
     *  the clicked face and the clicked block must be a capacitor. Denies top/bottom faces.
     *
     *  When placing against a solid block, getClickedPos() is the cell the transformer will occupy
     *  (the block clicked, offset by the face), so the capacitor sits one cell back along the
     *  opposite face. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (!face.getAxis().isHorizontal()) return null;
        BlockPos capacitorPos = context.getClickedPos().relative(face.getOpposite());
        if (!(context.getLevel().getBlockState(capacitorPos).getBlock() instanceof BaseCapacitorBlock)) return null;
        return this.defaultBlockState().setValue(FACING, face.getOpposite());
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.relative(state.getValue(FACING))).getBlock() instanceof BaseCapacitorBlock;
    }

    /** Renders via geo/transformer.geo.json; the cube_all block model is only kept for
     *  block-break particles. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    /** Breaks the transformer when the capacitor it is attached to goes away. */
    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level, BlockPos currentPos, BlockPos facingPos) {
        return this.canSurvive(state, level, currentPos) ? state : Blocks.AIR.defaultBlockState();
    }

    /** Invalidate cached receiver when neighbor structure changes. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof TransformerBlockEntity transformer) {
            transformer.invalidateReceiverCache();
        }
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (level1, pos, state1, blockEntity) -> {
            if (blockEntity instanceof TransformerBlockEntity transformer) {
                TransformerBlockEntity.tick(level1, pos, state1, transformer);
            }
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TransformerBlockEntity(pos, state);
    }
}

