package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class GeneratorBlock extends BaseGeneratorBlock {

    public static final BooleanProperty BURNING = BooleanProperty.create("burning");

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 0, 0, 16, 11, 16),
            Block.box(4, 4, 14, 12, 12, 16),
            Block.box(4, 4, 0, 12, 12, 2),
            Block.box(0, 4, 4, 2, 12, 12),
            Block.box(14, 4, 4, 16, 12, 12),
            Block.box(2, 11, 2, 14, 12.4, 14),
            Block.box(3, 12.4, 3, 12, 16, 12));

    public static final com.mojang.serialization.MapCodec<GeneratorBlock> CODEC = simpleCodec(GeneratorBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends GeneratorBlock> codec() {
        return CODEC;
    }

    public GeneratorBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected BooleanProperty getActiveProperty() {
        return BURNING;
    }

    @Override
    protected BlockEntityType<? extends BaseGeneratorBlockEntity> getBlockEntityType() {
        return ModBlockEntities.GENERATOR.get();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GeneratorBlockEntity(pos, state);
    }
}
