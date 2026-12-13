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

public class SolarGeneratorBlock extends BaseGeneratorBlock {

    public static final BooleanProperty GENERATING = BooleanProperty.create("generating");

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 11, 0, 16, 12, 16),
            Block.box(1, 5, 1, 15, 11, 15),
            Block.box(2, 2, 2, 14, 5, 14),
            Block.box(4, 0, 4, 12, 2, 12));

    public static final com.mojang.serialization.MapCodec<SolarGeneratorBlock> CODEC = simpleCodec(SolarGeneratorBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends SolarGeneratorBlock> codec() {
        return CODEC;
    }

    public SolarGeneratorBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected BooleanProperty getActiveProperty() {
        return GENERATING;
    }

    @Override
    protected boolean carriesContentsInItem() {
        return true;
    }

    @Override
    protected BlockEntityType<? extends BaseGeneratorBlockEntity> getBlockEntityType() {
        return ModBlockEntities.SOLAR_GENERATOR.get();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SolarGeneratorBlockEntity(pos, state);
    }
}
