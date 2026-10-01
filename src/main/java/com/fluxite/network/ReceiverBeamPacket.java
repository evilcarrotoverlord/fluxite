package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C cosmetic sync: a receiver's sun-beam turned on/off, broadcast like the railgun fire
 *  effect so the beam is visible from as far away (no need for the block entity to be loaded).
 *  Carries the transfer rate so the sky pass can size the beam without the tile entity, and the
 *  beam colour (0xRRGGBB) so it matches the owner's Dyson-sphere colour on screen. */
public record ReceiverBeamPacket(BlockPos pos, boolean charging, long transferRatePerTick, int color) implements CustomPacketPayload {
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
        buf.writeVarLong(transferRatePerTick);
        buf.writeInt(color);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}