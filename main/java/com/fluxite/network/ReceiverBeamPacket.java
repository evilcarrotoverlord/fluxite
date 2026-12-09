package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C cosmetic sync: a receiver's sun-beam turned on/off, broadcast like the railgun fire
 *  effect so the beam is visible from as far away (no need for the block entity to be loaded).
 *  Carries the energy actually flowing in from the owner's Dyson network last tick
 *  ({@code ReceiverBlockEntity#lastChargedPerTick}) so the sky pass can size the beam by how much
 *  power is really going through it, without the tile entity. Deliberately NOT the structure's
 *  transfer-rate ceiling, which is a fixed number derived from transformer/ring counts and never
 *  reflects real throughput. The beam colour (0xRRGGBB) matches the owner's Dyson-sphere colour. */
public record ReceiverBeamPacket(BlockPos pos, boolean charging, long throughputPerTick, int color) implements CustomPacketPayload {
    public static final Type<ReceiverBeamPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "receiver_beam"));

    public static final StreamCodec<FriendlyByteBuf, ReceiverBeamPacket> STREAM_CODEC = CustomPacketPayload.codec(
            ReceiverBeamPacket::write,
            ReceiverBeamPacket::new
    );

    public ReceiverBeamPacket(FriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readBoolean(), buf.readVarLong(), buf.readInt());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeBoolean(charging);
        buf.writeVarLong(throughputPerTick);
        buf.writeInt(color);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}