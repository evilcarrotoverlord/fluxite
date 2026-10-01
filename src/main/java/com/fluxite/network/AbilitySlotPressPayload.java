package com.fluxite.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Sent client -> server when one of the 4 ability-slot keybinds is pressed. shiftHeld lets
 *  one key do two things, e.g. Fluxite Warp: shift+press bookmarks, plain press warps. */
public record AbilitySlotPressPayload(int slotIndex, boolean shiftHeld) implements CustomPacketPayload {

    public static final Type<AbilitySlotPressPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("fluxite", "ability_slot_press"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AbilitySlotPressPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, AbilitySlotPressPayload::slotIndex,
                    ByteBufCodecs.BOOL, AbilitySlotPressPayload::shiftHeld,
                    AbilitySlotPressPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
