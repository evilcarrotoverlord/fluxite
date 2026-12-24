package com.fluxite.network;

import com.fluxite.client.BlinkLineEffect;
import com.fluxite.client.DysonSphereClientCache;
import com.fluxite.client.OrbitalLaserClientState;
import com.fluxite.client.PlayerEnergyClientCache;
import com.fluxite.client.RailgunFireEffectClientHandler;
import com.fluxite.client.ReceiverBeamClientHandler;
import com.fluxite.client.TotemEffectTracker;
import net.minecraft.client.Minecraft;
import com.fluxite.menu.DysonEditScreen;
import com.fluxite.menu.DysonTerminalScreen;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ClientPayloadHandler {

    /** Server-pushed ore prices. Without these the client has no placed-feature registry to price
     *  against and the JEI page comes up empty on a dedicated server. */
    public static void handleSyncOreYield(SyncOreYieldPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            int size = packet.entries().size();
            com.fluxite.data.OreYield.applySynced(packet.entries());
            // Persist immediately. JEI builds its list once at init and keeps it, so whether
            // this packet beat that init is a race; the cache means the NEXT launch does not
            // depend on the answer.
            com.fluxite.data.OreYield.saveCache();            com.mojang.logging.LogUtils.getLogger()
                    .info("[Fluxite] received " + size + " ore prices from the server");
        });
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
            // A reason that carries a number (the recharge countdown) renders it; the rest ignore it.
        var reason = payload.reason();
        var message = payload.value() > 0 ? reason.message(payload.value()) : reason.message();
        minecraft.player.displayClientMessage(message, true);
        });
    }

    public static void handleBlinkLine(BlinkLinePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> BlinkLineEffect.start(payload));
    }

    public static void handleOpenDysonEdit(OpenDysonEditPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null) return;
            minecraft.setScreen(new DysonEditScreen());
        });
    }

    public static void handleTerminalTargetRejected(TerminalTargetRejectedPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().screen instanceof DysonTerminalScreen screen) {
                screen.showBlockedTarget(payload.kind());
            }
        });
    }
}
