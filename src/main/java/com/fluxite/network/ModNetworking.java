package com.fluxite.network;

import com.fluxite.ability.AbilitySlotResolver;
import com.fluxite.client.ClientMarkerState;
import com.fluxite.network.ClientPayloadHandler;
import com.fluxite.network.RailgunChargeStartPacket;
import com.fluxite.network.RailgunFireEffectPacket;
import com.fluxite.network.ReceiverBeamColourPacket;
import com.fluxite.network.ReceiverBeamPacket;
import com.fluxite.network.ServerPayloadHandler;
import com.fluxite.network.SetMainReceiverPacket;
import com.fluxite.network.ShootSailPacket;
import com.fluxite.network.StartSailMovePacket;
import com.fluxite.network.SyncDysonSpherePacket;
import com.fluxite.network.SyncPlayerEnergyPacket;
import com.fluxite.network.ToggleRailgunModePacket;
import com.fluxite.network.UpdatePlayerColorPacket;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetworking {

    private ModNetworking() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(
                AbilitySlotPressPayload.TYPE,
                AbilitySlotPressPayload.STREAM_CODEC,
                ModNetworking::handleAbilitySlotPress
        );
        registrar.playToClient(
                MarkedEntityPayload.TYPE,
                MarkedEntityPayload.STREAM_CODEC,
                ModNetworking::handleMarkedEntity
        );

        // ─── Railgun (merged in from the standalone "fluxiterg" addon) ─────────
        registrar.playToClient(
                SyncDysonSpherePacket.TYPE,
                SyncDysonSpherePacket.STREAM_CODEC,
                ClientPayloadHandler::handleSyncDysonSphere
        );
        registrar.playToServer(
                UpdatePlayerColorPacket.TYPE,
                UpdatePlayerColorPacket.STREAM_CODEC,
                ServerPayloadHandler::handleUpdatePlayerColor
        );
        registrar.playToServer(
                ShootSailPacket.TYPE,
                ShootSailPacket.STREAM_CODEC,
                ServerPayloadHandler::handleShootSail
        );
        registrar.playToServer(
                StartSailMovePacket.TYPE,
                StartSailMovePacket.STREAM_CODEC,
                ServerPayloadHandler::handleStartSailMove
        );
        registrar.playToServer(
                ToggleRailgunModePacket.TYPE,
                ToggleRailgunModePacket.STREAM_CODEC,
                ServerPayloadHandler::handleToggleRailgunMode
        );
        registrar.playToServer(
                SetMainReceiverPacket.TYPE,
                SetMainReceiverPacket.STREAM_CODEC,
                ServerPayloadHandler::handleSetMainReceiver
        );
        registrar.playToServer(
                ReceiverBeamColourPacket.TYPE,
                ReceiverBeamColourPacket.STREAM_CODEC,
                ServerPayloadHandler::handleReceiverBeamColour
        );
        registrar.playToClient(
                SyncPlayerEnergyPacket.TYPE,
                SyncPlayerEnergyPacket.STREAM_CODEC,
                ClientPayloadHandler::handleSyncPlayerEnergy
        );
        registrar.playToClient(
                RailgunChargeStartPacket.TYPE,
                RailgunChargeStartPacket.STREAM_CODEC,
                ClientPayloadHandler::handleRailgunChargeStart
        );
        registrar.playToClient(
                RailgunFireEffectPacket.TYPE,
                RailgunFireEffectPacket.STREAM_CODEC,
                ClientPayloadHandler::handleRailgunFireEffect
        );
        registrar.playToClient(
                ReceiverBeamPacket.TYPE,
                ReceiverBeamPacket.STREAM_CODEC,
                ClientPayloadHandler::handleReceiverBeam
        );
        registrar.playToClient(
                TotemTriggerPacket.TYPE,
                TotemTriggerPacket.STREAM_CODEC,
                ClientPayloadHandler::handleTotemTrigger
        );
        registrar.playToServer(
                OrbitalLaserFirePayload.TYPE,
                OrbitalLaserFirePayload.STREAM_CODEC,
                ServerPayloadHandler::handleOrbitalLaserFire
        );
        registrar.playToServer(
                SetModuleModePayload.TYPE,
                SetModuleModePayload.STREAM_CODEC,
                ServerPayloadHandler::handleSetModuleMode
        );
        registrar.playToClient(
                OrbitalLaserShotPayload.TYPE,
                OrbitalLaserShotPayload.STREAM_CODEC,
                ClientPayloadHandler::handleOrbitalLaserShot
        );
        registrar.playToClient(
                OrbitalLaserFailPayload.TYPE,
                OrbitalLaserFailPayload.STREAM_CODEC,
                ClientPayloadHandler::handleOrbitalLaserFail
        );
    }

    private static void handleAbilitySlotPress(AbilitySlotPressPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                AbilitySlotResolver.resolve(serverPlayer, payload.slotIndex()).ifPresent(resolved ->
                        resolved.ability().onActivate(serverPlayer, resolved.context(), payload.shiftHeld()));
            }
        });
    }

    private static void handleMarkedEntity(MarkedEntityPayload payload, IPayloadContext context) {
        // ClientMarkerState has no client-only imports, so it's safe to reference from this
        // shared class; the body only ever runs on the client (playToClient guarantees it).
        context.enqueueWork(() -> ClientMarkerState.set(payload.entityId()));
    }
}
