package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** The synaptic capacitor: 10x the infused capacitor's capacity (100x the plain one). */
public class SynapticCapacitorBlockEntity extends BaseCapacitorBlockEntity {
    public static final long BASE_CAPACITY = 10 * InfusedCapacitorBlockEntity.BASE_CAPACITY;

    public SynapticCapacitorBlockEntity(BlockPos pos, BlockState blockState) {
        super(com.fluxite.registry.ModBlockEntities.SYNAPTIC_CAPACITOR_BE.get(), pos, blockState);
    }

    @Override
    public long getCapacity() {
        return BASE_CAPACITY + getUpgradeBonus();
    }
}
