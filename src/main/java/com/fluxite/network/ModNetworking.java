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
import com.fluxite.network.TargetTerminalPixelPacket;
import com.fluxite.network.TerminalTargetRejectedPacket;
import com.fluxite.network.ToggleTerminalAccessPacket;
import com.fluxite.network.ToggleTerminalHologramPacket;
import com.fluxite.network.ToggleRailgunModePacket;
import com.fluxite.network.HeaterRadiusPacket;
import com.fluxite.network.FluxmeterLimitPacket;
import com.fluxite.network.FluxmeterLabelPacket;
import com.fluxite.network.OpenDysonEditPacket;
import com.fluxite.network.DysonEditTogglePacket;
import com.fluxite.network.UpdatePlayerColorPacket;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetworking {

    private ModNetworking() {}

    /**
     * Registers a client-bound payload.
     *
     * <p>The handlers live in {@link ClientPayloadHandler}, which touches
     * {@code net.minecraft.client.Minecraft} and therefore {@code ClientLevel}. Creating a method
     * reference to one of its methods runs the LambdaMetafactory bootstrap, which force-loads the
     * declaring class and verifies its bodies - and {@code ClientLevel} is stamped
     * {@code DEDICATED_SERVER}-invalid. Loading this class on a dedicated server therefore dies with
     * {@code BootstrapMethodError: Attempted to load class ClientLevel for invalid dist
     * DEDICATED_SERVER} before the mod can finish loading.
     *
     * <p>So on a server we register a no-op instead. It can never run: a server never receives a
     * playToClient packet. The alternative - keeping the registrations unconditional and trusting
     * lazy linking - does not work, because the method reference itself is what triggers the load.
     */
private static <T extends CustomPacketPayload> void playToClient(
            PayloadRegistrar registrar,
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
java.util.function.Supplier<IPayloadHandler<T>> handler) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            registrar.playToClient(type, codec, handler.get());
        } else {
            registrar.playToClient(type, codec, (payload, context) -> { });
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(
                AbilitySlotPressPayload.TYPE,
                AbilitySlotPressPayload.STREAM_CODEC,
                ModNetworking::handleAbilitySlotPress
        );
        playToClient(registrar, 
                MarkedEntityPayload.TYPE,
                MarkedEntityPayload.STREAM_CODEC,
                () -> ModNetworking::handleMarkedEntity
        );

        // ─── Railgun (merged in from the standalone "fluxiterg" addon) ─────────
        playToClient(registrar, 
                SyncDysonSpherePacket.TYPE,
                SyncDysonSpherePacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleSyncDysonSphere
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
                TargetTerminalPixelPacket.TYPE,
                TargetTerminalPixelPacket.STREAM_CODEC,
                ServerPayloadHandler::handleTargetTerminalPixel
        );
        registrar.playToServer(
                ToggleTerminalAccessPacket.TYPE,
                ToggleTerminalAccessPacket.STREAM_CODEC,
                ServerPayloadHandler::handleToggleTerminalAccess
        );
        registrar.playToServer(
                ToggleTerminalHologramPacket.TYPE,
                ToggleTerminalHologramPacket.STREAM_CODEC,
                ServerPayloadHandler::handleToggleTerminalHologram
        );
        playToClient(registrar,
                TerminalTargetRejectedPacket.TYPE,
                TerminalTargetRejectedPacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleTerminalTargetRejected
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
                HeaterRadiusPacket.TYPE,
                HeaterRadiusPacket.STREAM_CODEC,
                ServerPayloadHandler::handleHeaterRadius
        );
        registrar.playToServer(
                FluxmeterLimitPacket.TYPE,
                FluxmeterLimitPacket.STREAM_CODEC,
                ServerPayloadHandler::handleFluxmeterLimit
        );
        registrar.playToServer(
                FluxmeterLabelPacket.TYPE,
                FluxmeterLabelPacket.STREAM_CODEC,
                ServerPayloadHandler::handleFluxmeterLabel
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
playToClient(registrar, 
                SyncOreYieldPacket.TYPE,
                SyncOreYieldPacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleSyncOreYield
        );
        playToClient(registrar, 
                SyncPlayerEnergyPacket.TYPE,
                SyncPlayerEnergyPacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleSyncPlayerEnergy
        );
        playToClient(registrar, 
                RailgunChargeStartPacket.TYPE,
                RailgunChargeStartPacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleRailgunChargeStart
        );
        playToClient(registrar, 
                RailgunFireEffectPacket.TYPE,
                RailgunFireEffectPacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleRailgunFireEffect
        );
        playToClient(registrar, 
                ReceiverBeamPacket.TYPE,
                ReceiverBeamPacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleReceiverBeam
        );
        playToClient(registrar, 
                TotemTriggerPacket.TYPE,
                TotemTriggerPacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleTotemTrigger
        );
        playToClient(registrar, 
                OpenDysonEditPacket.TYPE,
                OpenDysonEditPacket.STREAM_CODEC,
                () -> ClientPayloadHandler::handleOpenDysonEdit
        );
        registrar.playToServer(
                DysonEditTogglePacket.TYPE,
                DysonEditTogglePacket.STREAM_CODEC,
                ServerPayloadHandler::handleDysonEditToggle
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
        playToClient(registrar, 
                OrbitalLaserShotPayload.TYPE,
                OrbitalLaserShotPayload.STREAM_CODEC,
                () -> ClientPayloadHandler::handleOrbitalLaserShot
        );
        playToClient(registrar, 
                OrbitalLaserFailPayload.TYPE,
                OrbitalLaserFailPayload.STREAM_CODEC,
                () -> ClientPayloadHandler::handleOrbitalLaserFail
        );
        playToClient(registrar,
                BlinkLinePayload.TYPE,
                BlinkLinePayload.STREAM_CODEC,
                () -> ClientPayloadHandler::handleBlinkLine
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
