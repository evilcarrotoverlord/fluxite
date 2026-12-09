package com.fluxite.network;

import com.fluxite.FluxiteMod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record UpdatePlayerColorPacket(int color) implements CustomPacketPayload {
    public static final Type<UpdatePlayerColorPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "update_player_color"));
    
    public static final StreamCodec<FriendlyByteBuf, UpdatePlayerColorPacket> STREAM_CODEC = CustomPacketPayload.codec(
        UpdatePlayerColorPacket::write,
        UpdatePlayerColorPacket::new
    );

    public UpdatePlayerColorPacket(FriendlyByteBuf buf) {
        this(buf.readInt());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeInt(this.color);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
