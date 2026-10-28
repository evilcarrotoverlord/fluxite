package com.fluxite.network;

import com.fluxite.FluxiteMod;
import com.fluxite.ability.OrbitalLaserFailure;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C: the server refused a shot, and why. Only ever sent to the player who asked, so the
 *  rejection is a private message rather than something every nearby client renders.
 *
 *  <p>The reason travels as a varint ordinal rather than a string, so a mismatched client cannot
 *  be fed a translation key it does not have. The read is bounds-checked because an
 *  out-of-range ordinal would otherwise index straight past the enum's values. */
public record OrbitalLaserFailPayload(OrbitalLaserFailure reason, int value) implements CustomPacketPayload {

    /** No number to report - the reason's message needs no argument. */
    public OrbitalLaserFailPayload(OrbitalLaserFailure reason) {
        this(reason, 0);
    }

    private static final OrbitalLaserFailure[] VALUES = OrbitalLaserFailure.values();

    public static final Type<OrbitalLaserFailPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_fail"));

    public static final StreamCodec<FriendlyByteBuf, OrbitalLaserFailPayload> STREAM_CODEC =
            CustomPacketPayload.codec(OrbitalLaserFailPayload::write, OrbitalLaserFailPayload::new);

    public OrbitalLaserFailPayload(FriendlyByteBuf buf) {
        this(fromOrdinal(buf.readVarInt()), buf.readVarInt());
    }

    public OrbitalLaserFailPayload {
        if (reason == null) reason = OrbitalLaserFailure.NOT_SLOTTED;
        if (value < 0) value = 0;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(reason.ordinal());
        // Seconds still to wait, for the reasons that report one (the recharge cooldown).
        buf.writeVarInt(Math.max(0, value));
    }

    private static OrbitalLaserFailure fromOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : OrbitalLaserFailure.NOT_SLOTTED;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}