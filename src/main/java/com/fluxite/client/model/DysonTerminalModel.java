package com.fluxite.client.model;

import com.fluxite.block.DysonTerminalBlockEntity;

public class DysonTerminalModel extends FluxiteBlockGeoModel<DysonTerminalBlockEntity> {
	public DysonTerminalModel() {
		super("dyson_terminal", "geo/dyson_terminal.geo.json", CUTOUT);
	}
}
