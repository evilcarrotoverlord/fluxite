package com.fluxite.network;

import com.fluxite.FluxiteMod;
import com.fluxite.block.FluxmeterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** C2S: the user edited the caption shown under the fluxmeter's throughput readout. */
public record FluxmeterLabelPacket(BlockPos pos, String label) implements CustomPacketPayload {

	public static final Type<FluxmeterLabelPacket> TYPE =
			new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "fluxmeter_label"));

	public static final StreamCodec<FriendlyByteBuf, FluxmeterLabelPacket> STREAM_CODEC = StreamCodec.of(
			(buf, pkt) -> {
				buf.writeBlockPos(pkt.pos);
				buf.writeUtf(pkt.label, FluxmeterBlockEntity.MAX_LABEL_LENGTH);
			},
			buf -> new FluxmeterLabelPacket(buf.readBlockPos(),
					buf.readUtf(FluxmeterBlockEntity.MAX_LABEL_LENGTH))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
