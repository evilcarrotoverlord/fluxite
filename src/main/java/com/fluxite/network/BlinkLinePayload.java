package com.fluxite.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server -> nearby clients: play one vertical-line blip. {@code x,y,z} is the entity's feet. */
public record BlinkLinePayload(double x, double y, double z, float width, float height,
                               int color, boolean arrival) implements CustomPacketPayload {

    public static final int DEFAULT_COLOR = 0x40D8FF;
    private static final double SEND_RADIUS = 64.0;

    public static final Type<BlinkLinePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("fluxite", "blink_line"));

    public static final StreamCodec<ByteBuf, BlinkLinePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeFloat(p.width);
                buf.writeFloat(p.height);
                buf.writeInt(p.color);
                ByteBufCodecs.BOOL.encode(buf, p.arrival);
            },
            buf -> new BlinkLinePayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readFloat(), buf.readInt(), ByteBufCodecs.BOOL.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Sends a blip sized to {@code entity}, standing at {@code feet} in {@code level}. */
    public static void play(ServerLevel level, Vec3 feet, Entity entity, boolean arrival) {
        PacketDistributor.sendToPlayersNear(level, null, feet.x, feet.y, feet.z, SEND_RADIUS,
                new BlinkLinePayload(feet.x, feet.y, feet.z, entity.getBbWidth(), entity.getBbHeight(),
                        DEFAULT_COLOR, arrival));
    }
}
