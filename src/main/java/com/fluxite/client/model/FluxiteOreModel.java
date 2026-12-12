package com.fluxite.client.model;

import com.fluxite.block.FluxiteOreBlockEntity;

/** Geo model for both fluxite ore variants. The renderer swaps in the stone/deepslate shell
 *  texture and the emissive fluxite core per bone, so this model only needs to locate the geo. */
public class FluxiteOreModel extends FluxiteBlockGeoModel<FluxiteOreBlockEntity> {

	public FluxiteOreModel() {
		super("fluxite_ore", "geo/fluxite_ore.geo.json", CUTOUT);
	}
}
