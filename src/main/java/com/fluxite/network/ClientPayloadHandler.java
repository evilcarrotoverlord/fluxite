package com.fluxite.network;

import com.fluxite.client.DysonSphereClientCache;
import com.fluxite.client.PlayerEnergyClientCache;
import com.fluxite.client.RailgunFireEffectClientHandler;
import com.fluxite.client.ReceiverBeamClientHandler;
import com.fluxite.client.TotemEffectTracker;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ClientPayloadHandler {

    public static void handleSyncDysonSphere(SyncDysonSpherePacket payload, IPayloadContext context) {
        context.enqueueWork(() -> DysonSphereClientCache.update(payload.grid(), payload.playerColors(), payload.playerNames(), payload.sunSizeMultiplier(), payload.gridSize(), payload.moves()));
    }

    public static void handleSyncPlayerEnergy(SyncPlayerEnergyPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> PlayerEnergyClientCache.update(payload.storedEnergy(), payload.capacity(), payload.generationPerTick()));
    }

    public static void handleRailgunChargeStart(RailgunChargeStartPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> RailgunFireEffectClientHandler.handleChargeStart(payload.pos()));
    }

    public static void handleRailgunFireEffect(RailgunFireEffectPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> RailgunFireEffectClientHandler.handle(payload.pos()));
    }

    public static void handleReceiverBeam(ReceiverBeamPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> ReceiverBeamClientHandler.handle(payload));
    }

    public static void handleTotemTrigger(TotemTriggerPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> TotemEffectTracker.start(payload.entityId(), payload.playerUuid()));
    }
}
