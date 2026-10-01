package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** The infused capacitor: exactly the same capacitor storage/energy/upgrade-bay logic as the
 *  plain one ({@link BaseCapacitorBlockEntity}), but each block contributes 10x the capacity
 *  to a chained collector. Rendered via the infused_capacitor.geo.json model; the "emmisive"
 *  bone there always keeps a light glow (see InfusedCapacitorBlockEntityRenderer). */
public class InfusedCapacitorBlockEntity extends BaseCapacitorBlockEntity {
    /** 10x the plain capacitor's own capacity contribution. */
    public static final long BASE_CAPACITY = 10 * BaseCapacitorBlockEntity.BASE_CAPACITY;

    public InfusedCapacitorBlockEntity(BlockPos pos, BlockState blockState) {
        super(com.fluxite.registry.ModBlockEntities.INFUSED_CAPACITOR_BE.get(), pos, blockState);
    }

    @Override
    public long getCapacity() {
        return BASE_CAPACITY + getUpgradeBonus();
    }
}