package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** The fluxite lamp: a static glowing block that renders a 14x14x14 emissive cube from the
 *  fluxite_lamp.geo.json model and emits light like a lamp (light level 15). No energy, no GUI. */
public class FluxiteLampBlock extends BaseEntityBlock {

    public static final com.mojang.serialization.MapCodec<FluxiteLampBlock> CODEC =
            simpleCodec(FluxiteLampBlock::new);

    public FluxiteLampBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends FluxiteLampBlock> codec() {
        return CODEC;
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