package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C: a pixel selection was refused because that kind still has an unfinished target. */
public record TerminalTargetRejectedPacket(int kind) implements CustomPacketPayload {
	public static final Type<TerminalTargetRejectedPacket> TYPE =
			new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "terminal_target_rejected"));

	public static final StreamCodec<FriendlyByteBuf, TerminalTargetRejectedPacket> STREAM_CODEC = CustomPacketPayload.codec(
			TerminalTargetRejectedPacket::write,
			TerminalTargetRejectedPacket::new
	);

	public TerminalTargetRejectedPacket(FriendlyByteBuf buf) { this(buf.readVarInt()); }
	public void write(FriendlyByteBuf buf) { buf.writeVarInt(kind); }
	@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
