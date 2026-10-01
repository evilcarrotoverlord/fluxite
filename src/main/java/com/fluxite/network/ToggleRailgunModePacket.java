package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public class ToggleRailgunModePacket extends SimpleBlockPosPacket {
    public static final Type<ToggleRailgunModePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "toggle_railgun_mode"));

    public static final StreamCodec<FriendlyByteBuf, ToggleRailgunModePacket> STREAM_CODEC = CustomPacketPayload.codec(
        ToggleRailgunModePacket::write,
        ToggleRailgunModePacket::new
    );

    public ToggleRailgunModePacket(BlockPos pos) {
        super(pos);
    }

    public ToggleRailgunModePacket(FriendlyByteBuf buf) {
        super(buf);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
