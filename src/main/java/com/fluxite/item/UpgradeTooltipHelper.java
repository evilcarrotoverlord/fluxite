package com.fluxite.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.List;

/** Common-side entry point for item tooltips. The client class is only touched on a client,
 *  so dedicated servers never load it. */
public final class UpgradeTooltipHelper {

	private UpgradeTooltipHelper() {}

	/** Appends the universal lines plus any line for the machine menu currently open. */
	public static void append(ItemStack stack, List<Component> tooltip, String kind, int tier) {
		if (!FMLEnvironment.dist.isClient()) return;
		com.fluxite.client.FluxiteTooltipClient.append(stack, tooltip, kind, tier);
	}
}
