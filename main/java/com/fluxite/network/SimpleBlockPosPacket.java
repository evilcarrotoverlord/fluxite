package com.fluxite.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public abstract class SimpleBlockPosPacket implements CustomPacketPayload {

    protected final BlockPos pos;

    protected SimpleBlockPosPacket(BlockPos pos) {
        this.pos = pos;
    }

    protected SimpleBlockPosPacket(FriendlyByteBuf buf) {
        this(buf.readBlockPos());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
    }

    public BlockPos pos() {
        return pos;
    }
}
