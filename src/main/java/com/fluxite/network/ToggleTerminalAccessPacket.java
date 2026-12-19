package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ToggleTerminalAccessPacket(BlockPos pos) implements CustomPacketPayload {
	public static final Type<ToggleTerminalAccessPacket> TYPE =
			new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "toggle_terminal_access"));

	public static final StreamCodec<FriendlyByteBuf, ToggleTerminalAccessPacket> STREAM_CODEC = CustomPacketPayload.codec(
			ToggleTerminalAccessPacket::write,
			ToggleTerminalAccessPacket::new
	);

	public ToggleTerminalAccessPacket(FriendlyByteBuf buf) { this(buf.readBlockPos()); }
	public void write(FriendlyByteBuf buf) { buf.writeBlockPos(pos); }
	@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
