package com.fluxite.network;

import com.fluxite.FluxiteMod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/** Server -> one player: how fast every {@code c:ores} block grows, priced off the server's own
 *  worldgen registries.
 *
 *  <p>This exists because the client cannot work the numbers out for itself. Pricing an ore means
 *  reading {@code minecraft:placed_feature} and {@code minecraft:biome}, and the placed-feature
 *  registry is server-only data a client is never sent - so a client connected to a dedicated
 *  server saw an empty table and every ore priced as invalid, which left JEI with an empty page
 *  and quietly hid the category. A singleplayer client happens to have those registries locally,
 *  which is why the page worked there and nowhere else.
 *
 *  <p>Values are {@code [biomeCount, tries, clusterSize, perTick]} per block. */
public record SyncOreYieldPacket(Map<ResourceLocation, float[]> entries) implements CustomPacketPayload {

    public static final Type<SyncOreYieldPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "sync_ore_yield"));

    public static final StreamCodec<FriendlyByteBuf, SyncOreYieldPacket> STREAM_CODEC =
            CustomPacketPayload.codec(SyncOreYieldPacket::write, SyncOreYieldPacket::new);

    public SyncOreYieldPacket(FriendlyByteBuf buf) {
        this(read(buf));
    }

    /** Reads the map before the constructor runs - a record's first statement has to delegate. */
    private static Map<ResourceLocation, float[]> read(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        Map<ResourceLocation, float[]> read = new LinkedHashMap<>(Math.max(4, count));
        for (int i = 0; i < count; i++) {
            ResourceLocation id = buf.readResourceLocation();
            read.put(id, new float[]{
                    buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readVarInt()});
        }
        return Map.copyOf(read);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(entries.size());
        for (var entry : entries.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            float[] v = entry.getValue();
            buf.writeVarInt(Math.round(v[0]));
            buf.writeFloat(v[1]);
            buf.writeFloat(v[2]);
            buf.writeVarInt(Math.round(v[3]));
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}