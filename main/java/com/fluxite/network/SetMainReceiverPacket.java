package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public class SetMainReceiverPacket extends SimpleBlockPosPacket {
    public static final Type<SetMainReceiverPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "set_main_receiver"));

    public static final StreamCodec<FriendlyByteBuf, SetMainReceiverPacket> STREAM_CODEC = CustomPacketPayload.codec(
        SetMainReceiverPacket::write,
        SetMainReceiverPacket::new
    );

    public SetMainReceiverPacket(BlockPos pos) {
        super(pos);
    }

    public SetMainReceiverPacket(FriendlyByteBuf buf) {
        super(buf);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
