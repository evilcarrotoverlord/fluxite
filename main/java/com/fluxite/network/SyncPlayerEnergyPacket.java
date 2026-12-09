package com.fluxite.network;

import com.fluxite.FluxiteMod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> one player: their own network's stored energy, capacity and generation rate
 *  (grown in DysonSphereSavedData#tick from totalSails). Cached in PlayerEnergyClientCache and
 *  read by RailgunScreen. */
public record SyncPlayerEnergyPacket(long storedEnergy, long capacity, long generationPerTick) implements CustomPacketPayload {
    public static final Type<SyncPlayerEnergyPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "sync_player_energy"));

    public static final StreamCodec<FriendlyByteBuf, SyncPlayerEnergyPacket> STREAM_CODEC = CustomPacketPayload.codec(
        SyncPlayerEnergyPacket::write,
        SyncPlayerEnergyPacket::new
    );

    public SyncPlayerEnergyPacket(FriendlyByteBuf buf) {
        this(buf.readLong(), buf.readLong(), buf.readLong());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeLong(storedEnergy);
        buf.writeLong(capacity);
        buf.writeLong(generationPerTick);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
