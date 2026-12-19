package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> server when a pixel is selected on the Dyson Terminal's cube.
 *  kind: 0=sail, 1=frame, 2=laser (three independent targets). */
public record TargetTerminalPixelPacket(BlockPos pos, int face, int pixel, int kind) implements CustomPacketPayload {
	public static final Type<TargetTerminalPixelPacket> TYPE =
			new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "target_terminal_pixel"));

	public static final StreamCodec<FriendlyByteBuf, TargetTerminalPixelPacket> STREAM_CODEC = CustomPacketPayload.codec(
			TargetTerminalPixelPacket::write,
			TargetTerminalPixelPacket::new
	);

	public TargetTerminalPixelPacket(FriendlyByteBuf buf) {
		this(buf.readBlockPos(), buf.readInt(), buf.readInt(), buf.readInt());
	}

	public void write(FriendlyByteBuf buf) {
		buf.writeBlockPos(pos);
		buf.writeInt(face);
		buf.writeInt(pixel);
		buf.writeInt(kind);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
