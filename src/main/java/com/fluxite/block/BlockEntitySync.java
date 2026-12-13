package com.fluxite.block;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

public final class BlockEntitySync {
    private static final double SYNC_RANGE_SQR = 64.0 * 64.0;

    private BlockEntitySync() {}

    public static void syncToClients(BlockEntity be) {
        var level = be.getLevel();
        if (level == null || level.isClientSide()) return;
        level.sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Sends one pre-built block-entity packet to every player near enough to render this block. */
    public static void sendToTracking(BlockEntity be, Packet<? super ClientGamePacketListener> packet) {
        if (!(be.getLevel() instanceof ServerLevel level)) return;
        Vec3 center = Vec3.atCenterOf(be.getBlockPos());
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(center) <= SYNC_RANGE_SQR) {
                player.connection.send(packet);
            }
        }
    }
}
