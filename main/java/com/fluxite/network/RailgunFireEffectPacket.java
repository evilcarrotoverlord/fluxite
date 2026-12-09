package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public class RailgunFireEffectPacket extends SimpleBlockPosPacket {
    public static final Type<RailgunFireEffectPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "railgun_fire_effect"));

    public static final StreamCodec<FriendlyByteBuf, RailgunFireEffectPacket> STREAM_CODEC = CustomPacketPayload.codec(
            RailgunFireEffectPacket::write,
            RailgunFireEffectPacket::new
    );

    public RailgunFireEffectPacket(BlockPos pos) {
        super(pos);
    }

    public RailgunFireEffectPacket(FriendlyByteBuf buf) {
        super(buf);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
