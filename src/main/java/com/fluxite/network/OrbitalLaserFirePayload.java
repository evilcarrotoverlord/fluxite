package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** C2S: the player confirmed a target and wants the orbital laser fired at it. Sent on the second
 *  press of the ability-slot key, carrying the block that was highlighted at that moment. The
 *  server re-validates the position (range and loaded chunk) before broadcasting the shot, so the
 *  client can't ask for a beam anywhere in the world. */
public record OrbitalLaserFirePayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<OrbitalLaserFirePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_fire"));

    public static final StreamCodec<FriendlyByteBuf, OrbitalLaserFirePayload> STREAM_CODEC =
            CustomPacketPayload.codec(OrbitalLaserFirePayload::write, OrbitalLaserFirePayload::new);

    public OrbitalLaserFirePayload(FriendlyByteBuf buf) {
        this(buf.readBlockPos());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}