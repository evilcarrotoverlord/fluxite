package com.fluxite.item;

import com.fluxite.client.FluxiteAssemblerScreen;
import com.fluxite.menu.ReceiverScreen;
import net.minecraft.client.Minecraft;

/** Provides machine-specific tooltip lines for upgrade items, so the tooltip changes based on
 *  which machine's GUI the player currently has open. */
public final class UpgradeTooltipHelper {

    private UpgradeTooltipHelper() {}

    /** Returns a machine-specific explanation for the given upgrade type, or null if no machine
     *  that uses it is currently open. */
    public static String machineSpecificLine(String upgradeType) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) return null;

        if (mc.screen instanceof FluxiteAssemblerScreen) {
            return switch (upgradeType) {
                case "storage" -> "Assembler: install in the battery slot to increase energy buffer";
                case "speed" -> "Assembler: install in an upgrade slot to speed up crafting";
                case "efficiency" -> "Assembler: install in an upgrade slot to reduce energy cost";
                default -> null;
            };
        }

        return null;
    }
}
