package com.fluxite.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Sent server -> the marking player only (never broadcast): which entity is marked, or -1
 *  for none. No other client ever receives it, which is what keeps the overhead marker
 *  visible only to that player. */
public record MarkedEntityPayload(int entityId) implements CustomPacketPayload {

    public static final Type<MarkedEntityPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("fluxite", "marked_entity"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MarkedEntityPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, MarkedEntityPayload::entityId,
                    MarkedEntityPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
