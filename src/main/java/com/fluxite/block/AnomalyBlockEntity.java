package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds no data; it only exists so the block has a renderer. */
public class AnomalyBlockEntity extends BlockEntity {

    public AnomalyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ANOMALY_BLOCK_BE.get(), pos, state);
    }
}
