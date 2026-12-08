package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FluxmeterLimitPacket(BlockPos pos, long limit) implements CustomPacketPayload {

	public static final Type<FluxmeterLimitPacket> TYPE =
			new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "fluxmeter_limit"));

	public static final StreamCodec<FriendlyByteBuf, FluxmeterLimitPacket> STREAM_CODEC = StreamCodec.of(
			(buf, pkt) -> {
				buf.writeBlockPos(pkt.pos);
				buf.writeLong(pkt.limit);
			},
			buf -> new FluxmeterLimitPacket(buf.readBlockPos(), buf.readLong())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
