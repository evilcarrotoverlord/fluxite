package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C: an orbital laser was fired at a block, broadcast to everyone nearby so they all see the
 *  same shot regardless of who pressed the key. Carries the beam's finished max width (blocks, from
 *  the firer's slotted power upgrades), how long it holds that width (ticks), and their network
 *  colour - none of which the watching client can work out on its own. */
public record OrbitalLaserShotPayload(BlockPos pos, int color, float maxWidth, int holdTicks)
        implements CustomPacketPayload {

    public static final Type<OrbitalLaserShotPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_shot"));

    public static final StreamCodec<FriendlyByteBuf, OrbitalLaserShotPayload> STREAM_CODEC =
            CustomPacketPayload.codec(OrbitalLaserShotPayload::write, OrbitalLaserShotPayload::new);

    public OrbitalLaserShotPayload(FriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readInt(), buf.readFloat(), buf.readVarInt());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(color);
        buf.writeFloat(maxWidth);
        buf.writeVarInt(holdTicks);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}