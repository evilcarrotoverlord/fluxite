package com.fluxite.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class BlockEntitySync {
    private BlockEntitySync() {}

    public static void syncToClients(BlockEntity be) {
        var level = be.getLevel();
        if (level == null || level.isClientSide()) return;
        level.sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), Block.UPDATE_CLIENTS);
    }
}
