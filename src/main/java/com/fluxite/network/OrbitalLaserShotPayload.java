package com.fluxite.network;

import com.fluxite.FluxiteMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C: an orbital laser was fired at a block, broadcast to everyone nearby so they all see the
 *  same shot regardless of who pressed the key. Carries the beam's finished max width (blocks, from
 *  the firer's slotted power upgrades) and their network colour, since neither the block nor the
 *  firing player is otherwise known to the watching client. */
public record OrbitalLaserShotPayload(BlockPos pos, int color, float maxWidth) implements CustomPacketPayload {

    public static final Type<OrbitalLaserShotPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_shot"));

    public static final StreamCodec<FriendlyByteBuf, OrbitalLaserShotPayload> STREAM_CODEC =
            CustomPacketPayload.codec(OrbitalLaserShotPayload::write, OrbitalLaserShotPayload::new);

    public OrbitalLaserShotPayload(FriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readInt(), buf.readFloat());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(color);
        buf.writeFloat(maxWidth);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}