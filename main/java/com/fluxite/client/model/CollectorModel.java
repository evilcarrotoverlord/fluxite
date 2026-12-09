package com.fluxite.client.model;

import com.fluxite.block.ReceiverBlockEntity;

/** The collector's GeckoLib model (geo/collector.geo.json). Static - no animated bones, so it
 *  needs no subclass of its own. */
public class CollectorModel extends FluxiteBlockGeoModel<ReceiverBlockEntity> {

    public CollectorModel() {
        super("collector", "geo/collector.geo.json", CUTOUT);
    }
}