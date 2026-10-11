package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** C2S: the player toggled an ability module's own fire mode from the Ability Core screen.
 *
 *  <p>This has to be a packet because the core screen is a client-side GUI over a menu whose
 *  {@code coreStack} is {@code player.getItemInHand(hand)} on <em>both</em> sides. Mutating the
 *  client's copy of the core would never reach the server, so the mode would appear to toggle and
 *  then quietly reset on the next sync - or the next time the screen was opened. The server applies
 *  the change to the real item, and the normal container sync brings it back. */
public record SetModuleModePayload(int abilitySlotIndex, boolean destructionMode)
        implements CustomPacketPayload {

    public static final Type<SetModuleModePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "set_module_mode"));

    public static final StreamCodec<FriendlyByteBuf, SetModuleModePayload> STREAM_CODEC =
            CustomPacketPayload.codec(SetModuleModePayload::write, SetModuleModePayload::new);

    public SetModuleModePayload(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readBoolean());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(abilitySlotIndex);
        buf.writeBoolean(destructionMode);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
