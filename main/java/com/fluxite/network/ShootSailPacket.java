package com.fluxite.network;

import com.fluxite.FluxiteMod;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> server when a pixel is clicked on the GUI's cube. Despite the name (and the payload
 *  id), this doesn't fire a shot - it targets the railgun at {@code pos} at that pixel; the
 *  ongoing firing happens server-side on the railgun's tick. */
public record ShootSailPacket(BlockPos pos, int face, int pixel) implements CustomPacketPayload {
    public static final Type<ShootSailPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "shoot_sail"));

    public static final StreamCodec<FriendlyByteBuf, ShootSailPacket> STREAM_CODEC = CustomPacketPayload.codec(
        ShootSailPacket::write,
        ShootSailPacket::new
    );

    public ShootSailPacket(FriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readInt(), buf.readInt());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(face);
        buf.writeInt(pixel);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
