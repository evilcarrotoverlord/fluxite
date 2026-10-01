package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The synaptic capacitor block - identical shape and interactions to the plain capacitor,
 *  but each block contributes 100x the capacity to the chained collector. */
public class SynapticCapacitorBlock extends BaseCapacitorBlock {
    private static final VoxelShape GLASS_SHAPE = Shapes.box(0.015625, 0.015625, 0.015625, 0.984375, 0.984375, 0.984375);

    public static VoxelShape getGlassShape() {
        return GLASS_SHAPE;
    }

    public SynapticCapacitorBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return GLASS_SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return GLASS_SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SynapticCapacitorBlockEntity(pos, state);
    }
}
