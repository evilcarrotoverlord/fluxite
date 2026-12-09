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

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;

        for (int i = 0; i < ModKeyMappings.ABILITY_SLOTS.length; i++) {
            while (ModKeyMappings.ABILITY_SLOTS[i].consumeClick()) {
                boolean shiftHeld = net.minecraft.client.gui.screens.Screen.hasShiftDown();
                PacketDistributor.sendToServer(new AbilitySlotPressPayload(i, shiftHeld));
                ClientOrbitalLaserInput.onSlotPressed(minecraft, i);
            }
        }
    }
}
