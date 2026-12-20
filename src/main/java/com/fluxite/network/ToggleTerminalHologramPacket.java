package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ToggleTerminalHologramPacket(BlockPos pos) implements CustomPacketPayload {
	public static final Type<ToggleTerminalHologramPacket> TYPE =
			new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "toggle_terminal_hologram"));

	public static final StreamCodec<FriendlyByteBuf, ToggleTerminalHologramPacket> STREAM_CODEC = CustomPacketPayload.codec(
			ToggleTerminalHologramPacket::write,
			ToggleTerminalHologramPacket::new
	);

	public ToggleTerminalHologramPacket(FriendlyByteBuf buf) { this(buf.readBlockPos()); }
	public void write(FriendlyByteBuf buf) { buf.writeBlockPos(pos); }
	@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
