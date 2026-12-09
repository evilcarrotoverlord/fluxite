package com.fluxite.client.model;

import com.fluxite.block.FluxiteLampBlockEntity;

/** The lamp's GeckoLib model (geo/fluxite_lamp.geo.json). Static - no animated bones, so it needs
 *  no subclass of its own. */
public class FluxiteLampModel extends FluxiteBlockGeoModel<FluxiteLampBlockEntity> {

    public FluxiteLampModel() {
        super("fluxite_lamp", "geo/fluxite_lamp.geo.json", CUTOUT);
    }
}