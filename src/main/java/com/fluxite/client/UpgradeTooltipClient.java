package com.fluxite.client;

import net.minecraft.client.Minecraft;

/** Client-only half of the upgrade tooltip: keys off the screen the player currently has open. */
public final class UpgradeTooltipClient {

    private UpgradeTooltipClient() {}

    /** Returns a machine-specific explanation for the given upgrade type, or null if no machine
     *  that uses it is currently open. */
    public static String machineSpecificLine(String upgradeType) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof FluxiteAssemblerScreen)) return null;
        return switch (upgradeType) {
            case "storage" -> "Assembler: install in the battery slot to increase energy buffer";
            case "speed" -> "Assembler: install in an upgrade slot to speed up crafting";
            case "efficiency" -> "Assembler: install in an upgrade slot to reduce energy cost";
            default -> null;
        };
    }
}
