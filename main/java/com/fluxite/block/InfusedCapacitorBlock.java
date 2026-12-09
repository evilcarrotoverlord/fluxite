package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The infused capacitor block - identical shape and interactions to the plain capacitor
 *  (upgrade bay by right-clicking), but each of its blocks contributes 10x the capacity to
 *  the chained collector (ReceiverBlockEntity counts infused column blocks separately). */
public class InfusedCapacitorBlock extends BaseCapacitorBlock {
    private static final VoxelShape MAIN_SHAPE = Shapes.or(
            Block.box(0, 2, 2, 16, 14, 14),
            Block.box(2, 0, 2, 14, 16, 14),
            Block.box(2, 2, 0, 14, 14, 16));

    public InfusedCapacitorBlock(Properties properties) {
        super(properties);
    }

    public static VoxelShape getMainShape() {
        return MAIN_SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InfusedCapacitorBlockEntity(pos, state);
    }
}