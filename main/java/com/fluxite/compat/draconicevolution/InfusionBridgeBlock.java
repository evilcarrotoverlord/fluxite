package com.fluxite.compat.draconicevolution;

import com.brandon3055.draconicevolution.blocks.reactor.tileentity.TileReactorStabilizer;
import com.mojang.math.Axis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Clings to a reactor stabilizer with its bottom stuck against any of that stabilizer's faces:
 *  on top of it (floor), against a side (wall, hanging bottom-first), or under it (ceiling). It
 *  always rotates to the player - a wall mount yaws along the wall it is stuck to, floor and
 *  ceiling mount turn a full 4 ways. Collision mirrors the render through the same mount rotation
 *  applied to the model's "hitbox" bone. */
public class InfusionBridgeBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Direction of the stabilizer from the bridge; only meaningful for wall mounts. */
    public static final DirectionProperty BASE = DirectionProperty.create("base", Direction.Plane.HORIZONTAL);
    public static final EnumProperty<AttachFace> ATTACH_FACE = BlockStateProperties.ATTACH_FACE;

    // Model "hitbox" bone in world-neutral space (FACING=NORTH, FACE=FLOOR), px in [0..16],
    // mirrored to the render. Every box spans z in [5,11] and the set is symmetric about x=8, so
    // it is invariant under a 180-degree yaw and needs no per-FACING treatment beyond the pivot
    // math below.
    private static final double[][] BASE_SHAPES = {
            {5, 0, 5, 11, 6, 11},
            {11, 5, 5, 16, 11, 11},
            {0, 5, 5, 5, 11, 11},
            {2, 2, 5, 5, 5, 11},
            {11, 2, 5, 14, 5, 11}};

    public InfusionBridgeBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(BASE, Direction.NORTH)
                .setValue(ATTACH_FACE, AttachFace.FLOOR));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BASE, ATTACH_FACE);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InfusionBridgeBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state);
    }

    @Override
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return level.getMaxLightLevel();
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    /** Survives only while the exact stabilizer face it sticks to still holds a stabilizer: below
     *  for floor mounts, above for ceiling mounts, at BASE for wall mounts. */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction neighbor = switch (state.getValue(ATTACH_FACE)) {
            case CEILING -> Direction.UP;
            case WALL -> state.getValue(BASE);
            default -> Direction.DOWN;
        };
        return level.getBlockEntity(pos.relative(neighbor)) instanceof TileReactorStabilizer;
    }

    /** The bridge's bottom sticks to the clicked face of the stabilizer; its north/front side faces
     *  the player (wall mounts pivot so the bottom lands on the wall and yaw along it), and the
     *  ports end up on its sides. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        Direction lookOpposite = context.getHorizontalDirection().getOpposite();
        Direction clicked = context.getClickedFace();
        BlockState state;
        if (clicked.getAxis().isVertical()) {
            if (clicked == Direction.UP) {
                state = this.defaultBlockState()
                        .setValue(FACING, lookOpposite)
                        .setValue(ATTACH_FACE, AttachFace.FLOOR)
                        .setValue(BASE, Direction.NORTH);
            } else {
                // Hangs under the stabilizer, bottom against its underside.
                state = this.defaultBlockState()
                        .setValue(FACING, lookOpposite)
                        .setValue(ATTACH_FACE, AttachFace.CEILING)
                        .setValue(BASE, Direction.NORTH);
            }
        } else {
            // Bottom against the clicked side, yawed along the wall so it faces the player.
            Direction base = clicked.getOpposite();
            boolean cwVisible = base.getClockWise().getStepX() * lookOpposite.getStepX()
                    + base.getClockWise().getStepZ() * lookOpposite.getStepZ()
                    >= base.getCounterClockWise().getStepX() * lookOpposite.getStepX()
                    + base.getCounterClockWise().getStepZ() * lookOpposite.getStepZ();
            Direction facing = cwVisible ? base.getClockWise() : base.getCounterClockWise();
            state = this.defaultBlockState()
                    .setValue(FACING, facing)
                    .setValue(ATTACH_FACE, AttachFace.WALL)
                    .setValue(BASE, base);
        }
        return canSurvive(state, level, context.getClickedPos()) ? state : null;
    }

    /** When the stabilizer it clings to is removed the bridge breaks like a plant. */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos currentPos, BlockPos neighborPos) {
        if (!canSurvive(state, level, currentPos) && level instanceof ServerLevel serverLevel) {
            serverLevel.scheduleTick(currentPos, this, 2);
        }
        return state;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!canSurvive(state, level, pos)) {
            dropResources(state, level, pos);
            level.removeBlock(pos, false);
        }
    }

    /** Collision rotated to mirror the render: the mount rotation spins the model about the block
     *  centre line through px (8, 8, 8), exactly what the renderer applies. */
    private static VoxelShape shapeFor(BlockState state) {
        Vector3f pivot = new Vector3f(8, 8, 8);
        Quaternionf rotation = mountRotation(state.getValue(FACING), state.getValue(ATTACH_FACE), state.getValue(BASE));
        VoxelShape shape = null;
        for (double[] b : BASE_SHAPES) {
            double minX = 16, minY = 16, minZ = 16, maxX = 0, maxY = 0, maxZ = 0;
            for (int corner = 0; corner < 8; corner++) {
                Vector3f p = new Vector3f(
                        (float) ((corner & 1) == 0 ? b[0] : b[3]),
                        (float) ((corner & 2) == 0 ? b[1] : b[4]),
                        (float) ((corner & 4) == 0 ? b[2] : b[5]));
                p.sub(pivot).rotate(rotation).add(pivot);
                minX = Math.min(minX, p.x);
                maxX = Math.max(maxX, p.x);
                minY = Math.min(minY, p.y);
                maxY = Math.max(maxY, p.y);
                minZ = Math.min(minZ, p.z);
                maxZ = Math.max(maxZ, p.z);
            }
            VoxelShape box = Shapes.box(px(minX), px(minY), px(minZ), px(maxX), px(maxY), px(maxZ));
            shape = shape == null ? box : Shapes.or(shape, box);
        }
        return shape == null ? Shapes.block() : shape;
    }

    /** px in [0..16] into VoxelShape units in [0..1], clipping the overhang a pitched block carries. */
    private static double px(double v) {
        return Math.max(0, Math.min(16, v)) / 16.0;
    }

    /** The full model mount rotation for a placement: pitches the model so its bottom faces the
     *  stabilizer (DOWN for floor, BASE for a wall, UP for a ceiling mount), then yaws about that
     *  axis so the model's north face points along FACING - the direction the player is meant to
     *  see. FACING is always horizontal; for walls it must be perpendicular to BASE (placement
     *  guarantees it, anything else breaks when the stabilizer leaves). */
    public static Quaternionf mountRotation(Direction facing, AttachFace attachFace, Direction base) {
        Direction anchor = switch (attachFace) {
            case WALL -> base;
            case CEILING -> Direction.UP;
            default -> Direction.DOWN;
        };
        Quaternionf pitch = pitchTo(anchor);
        Vector3f front = new Vector3f(0, 0, -1).rotate(pitch);
        Vector3f want = dirToVec(facing);
        Vector3f axis = dirToVec(anchor);
        float angle = (float) Math.atan2(new Vector3f(front).cross(want).dot(axis), front.dot(want));
        return new Quaternionf().rotationAxis(angle, axis).mul(pitch);
    }

    /** Shortest rotation taking the model bottom (world DOWN) to the given anchor direction. */
    private static Quaternionf pitchTo(Direction anchor) {
        return switch (anchor) {
            case UP -> Axis.XP.rotationDegrees(180);
            case NORTH -> Axis.XP.rotationDegrees(90);
            case SOUTH -> Axis.XP.rotationDegrees(-90);
            case EAST -> Axis.ZP.rotationDegrees(90);
            case WEST -> Axis.ZP.rotationDegrees(-90);
            default -> new Quaternionf();
        };
    }

    private static Vector3f dirToVec(Direction dir) {
        return new Vector3f(dir.getStepX(), dir.getStepY(), dir.getStepZ());
    }
}