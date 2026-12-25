package com.fluxite.client;

import com.fluxite.network.AbilitySlotPressPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends one AbilitySlotPressPayload per physical press (consumeClick debounces holds).
 *  Also forwards the press to ClientOrbitalLaserInput, which needs the same presses for the
 *  orbital laser's arm/confirm flow - the click queue can only be consumed once, so this
 *  handler has to stay the single owner of the ability-slot keybinds and pass them along. */
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class ClientAbilityInput {

    private ClientAbilityInput() {}

    private static final int HOLD_TICKS = 10;
    /** Slot of a drone key currently being timed or still held, else -1. */
    private static int droneSlot = -1;
    private static int droneTicks;
    private static boolean droneSent;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            droneSlot = -1;
            return;
        }

        for (int i = 0; i < ModKeyMappings.ABILITY_SLOTS.length; i++) {
            while (ModKeyMappings.ABILITY_SLOTS[i].consumeClick()) {
                if (i == droneSlot) continue; // key repeat while held
                if (isDrone(minecraft, i)) {
                    // Tap or hold is only known later.
                    droneSlot = i;
                    droneTicks = 0;
                    droneSent = false;
                    continue;
                }
                boolean shiftHeld = net.minecraft.client.gui.screens.Screen.hasShiftDown();
                PacketDistributor.sendToServer(new AbilitySlotPressPayload(i, shiftHeld));
                ClientOrbitalLaserInput.onSlotPressed(minecraft, i);
            }
        }
        tickDroneKey(minecraft);
    }

    /** For the drone module the packet's boolean means "held", not shift. */
    private static void tickDroneKey(Minecraft minecraft) {
        if (droneSlot < 0) return;
        if (ModKeyMappings.ABILITY_SLOTS[droneSlot].isDown()) {
            if (!droneSent && ++droneTicks >= HOLD_TICKS) {
                PacketDistributor.sendToServer(new AbilitySlotPressPayload(droneSlot, true));
                droneSent = true;
            }
            return;
        }
        if (!droneSent && minecraft.screen == null) {
            PacketDistributor.sendToServer(new AbilitySlotPressPayload(droneSlot, false));
        }
        droneSlot = -1;
    }

    private static boolean isDrone(Minecraft minecraft, int slot) {
        return com.fluxite.ability.AbilitySlotResolver.resolve(minecraft.player, slot)
                .map(r -> r.ability() instanceof com.fluxite.ability.FluxiteDroneAbility)
                .orElse(false);
    }
}
