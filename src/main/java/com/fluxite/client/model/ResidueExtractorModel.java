package com.fluxite.client.model;

import com.fluxite.block.ResidueExtractorBlockEntity;

/** Geo model for the residue extractor. Uses the shared fluxite block atlas. */
public class ResidueExtractorModel extends FluxiteBlockGeoModel<ResidueExtractorBlockEntity> {
	public ResidueExtractorModel() {
		super("residue_extractor", "geo/residue_extractor.geo.json", CUTOUT);
	}
}
