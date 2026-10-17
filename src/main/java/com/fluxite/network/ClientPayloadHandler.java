package com.fluxite.network;

import com.fluxite.client.DysonSphereClientCache;
import com.fluxite.client.OrbitalLaserClientState;
import com.fluxite.client.PlayerEnergyClientCache;
import com.fluxite.client.RailgunFireEffectClientHandler;
import com.fluxite.client.ReceiverBeamClientHandler;
import com.fluxite.client.TotemEffectTracker;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ClientPayloadHandler {

    /** Server-pushed ore prices. Without these the client has no placed-feature registry to price
     *  against and the JEI page comes up empty on a dedicated server. */
    public static void handleSyncOreYield(SyncOreYieldPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> com.fluxite.data.OreYield.applySynced(packet.entries()));
    }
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

    public static void handleOrbitalLaserShot(OrbitalLaserShotPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) return;
            long gameTime = minecraft.level.getGameTime();
            OrbitalLaserClientState.addShot(payload.pos(), gameTime, payload.maxWidth(), payload.holdTicks(),
                    payload.color(), (gameTime % 360) / 60.0F, payload.portal(), minecraft.level);
        });
    }

    public static void handleOrbitalLaserFail(OrbitalLaserFailPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null) return;
            minecraft.player.displayClientMessage(payload.reason().message(), true);
        });
    }
}
