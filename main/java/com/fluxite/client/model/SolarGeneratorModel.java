package com.fluxite.client.model;

import com.fluxite.block.SolarGeneratorBlockEntity;

/** The solar generator's GeckoLib model (geo/fluxite_solar_generator.geo.json). Static - no
 *  animated bones, so it needs no subclass of its own. */
public class SolarGeneratorModel extends FluxiteBlockGeoModel<SolarGeneratorBlockEntity> {

    public SolarGeneratorModel() {
        super("fluxite_solar_generator", "geo/fluxite_solar_generator.geo.json", CUTOUT);
    }
}