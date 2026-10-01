package com.fluxite.client;

import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

public final class DysonConfigScreenFactory {

	private DysonConfigScreenFactory() {}

	public static final IConfigScreenFactory WITH_CONFIG_SCREEN =
			(modContainer, parent) -> new DysonConfigScreen(parent);
}