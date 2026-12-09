package com.fluxite.network;

import com.fluxite.FluxiteMod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> server: toggle a Dyson sphere pixel full/empty in the admin editor. */
public record DysonEditTogglePacket(int face, int pixel) implements CustomPacketPayload {
    public static final Type<DysonEditTogglePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "dyson_edit_toggle"));

    public static final StreamCodec<FriendlyByteBuf, DysonEditTogglePacket> STREAM_CODEC = CustomPacketPayload.codec(
            DysonEditTogglePacket::write,
            DysonEditTogglePacket::new
    );

    public DysonEditTogglePacket(FriendlyByteBuf buf) {
        this(buf.readInt(), buf.readInt());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeInt(face);
        buf.writeInt(pixel);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}