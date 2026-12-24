package com.fluxite.client.model;

import com.fluxite.block.FluxiteContainerBlockEntity;

public class FluxiteContainerModel extends FluxiteBlockGeoModel<FluxiteContainerBlockEntity> {

    public FluxiteContainerModel() {
        super("fluxite_container", "geo/fluxite_container.geo.json", CUTOUT);
    }
}
