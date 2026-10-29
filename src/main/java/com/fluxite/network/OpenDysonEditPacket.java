package com.fluxite.network;

import com.fluxite.FluxiteMod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: open the admin Dyson sphere editor screen. */
public record OpenDysonEditPacket() implements CustomPacketPayload {
    public static final Type<OpenDysonEditPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "open_dyson_edit"));

    public static final StreamCodec<FriendlyByteBuf, OpenDysonEditPacket> STREAM_CODEC = StreamCodec.of(
            (buf, pkt) -> {},
            buf -> new OpenDysonEditPacket()
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}