package com.fluxite.client.model;

import com.fluxite.block.FluxiteFurnaceBlockEntity;

public class FluxiteFurnaceModel extends FluxiteBlockGeoModel<FluxiteFurnaceBlockEntity> {

    public FluxiteFurnaceModel() {
        super("fluxite_furnace", "geo/fluxite_furnace.geo.json", CUTOUT);
    }
}
