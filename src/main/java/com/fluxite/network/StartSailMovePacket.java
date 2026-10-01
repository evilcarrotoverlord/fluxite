package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> Server: "move the completed pixel at (srcFace, srcPixel) into the empty pixel at
 *  (dstFace, dstPixel)". Sent from the railgun menu's movement mode (right-click a complete,
 *  owned pixel, then left-click its destination). The server re-validates everything before
 *  creating the persistent SailMoveTask. */
public record StartSailMovePacket(BlockPos pos, int srcFace, int srcPixel, int dstFace, int dstPixel) implements CustomPacketPayload {
    public static final Type<StartSailMovePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "start_sail_move"));

    public static final StreamCodec<FriendlyByteBuf, StartSailMovePacket> STREAM_CODEC = CustomPacketPayload.codec(
        StartSailMovePacket::write,
        StartSailMovePacket::new
    );

    public StartSailMovePacket(FriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(srcFace);
        buf.writeVarInt(srcPixel);
        buf.writeVarInt(dstFace);
        buf.writeVarInt(dstPixel);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}