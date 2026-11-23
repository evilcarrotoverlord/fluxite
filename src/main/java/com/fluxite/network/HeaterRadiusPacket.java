package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HeaterRadiusPacket(BlockPos pos, int radius) implements CustomPacketPayload {
    public static final Type<HeaterRadiusPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "heater_radius"));

    public static final StreamCodec<FriendlyByteBuf, HeaterRadiusPacket> STREAM_CODEC = StreamCodec.of(
        (buf, pkt) -> { buf.writeBlockPos(pkt.pos); buf.writeInt(pkt.radius); },
        buf -> new HeaterRadiusPacket(buf.readBlockPos(), buf.readInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}