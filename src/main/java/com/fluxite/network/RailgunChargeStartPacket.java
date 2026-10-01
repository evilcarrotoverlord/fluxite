package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public class RailgunChargeStartPacket extends SimpleBlockPosPacket {
    public static final Type<RailgunChargeStartPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "railgun_charge_start"));

    public static final StreamCodec<FriendlyByteBuf, RailgunChargeStartPacket> STREAM_CODEC = CustomPacketPayload.codec(
            RailgunChargeStartPacket::write,
            RailgunChargeStartPacket::new
    );

    public RailgunChargeStartPacket(BlockPos pos) {
        super(pos);
    }

    public RailgunChargeStartPacket(FriendlyByteBuf buf) {
        super(buf);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
