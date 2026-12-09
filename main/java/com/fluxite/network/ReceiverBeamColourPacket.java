package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public class ReceiverBeamColourPacket extends SimpleBlockPosPacket {
    public static final Type<ReceiverBeamColourPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "receiver_beam_colour"));

    public static final StreamCodec<FriendlyByteBuf, ReceiverBeamColourPacket> STREAM_CODEC = CustomPacketPayload.codec(
            ReceiverBeamColourPacket::write,
            ReceiverBeamColourPacket::new
    );

    public ReceiverBeamColourPacket(BlockPos pos) {
        super(pos);
    }

    public ReceiverBeamColourPacket(FriendlyByteBuf buf) {
        super(buf);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
