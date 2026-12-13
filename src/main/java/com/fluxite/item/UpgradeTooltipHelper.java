package com.fluxite.item;

import net.neoforged.fml.loading.FMLEnvironment;

/** Common-side entry point for upgrade tooltips. The client class is only touched on a client,
 *  so dedicated servers never load it. */
public final class UpgradeTooltipHelper {

    private UpgradeTooltipHelper() {}

    public static String machineSpecificLine(String upgradeType) {
        if (!FMLEnvironment.dist.isClient()) return null;
        return com.fluxite.client.UpgradeTooltipClient.machineSpecificLine(upgradeType);
    }
}
