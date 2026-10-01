package com.fluxite.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Sent server -> victim + tracking clients when the Fluxite Core totem triggers: which
 *  player entity to run the reveal/glow sequence on, and whose skin (by UUID) to pull. */
public record TotemTriggerPacket(int entityId, UUID playerUuid) implements CustomPacketPayload {

    public static final Type<TotemTriggerPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("fluxite", "totem_trigger"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TotemTriggerPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, TotemTriggerPacket::entityId,
                    ByteBufCodecs.STRING_UTF8, p -> p.playerUuid().toString(),
                    (id, uuid) -> new TotemTriggerPacket(id, UUID.fromString(uuid))
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
