package com.fluxite.client.model;

import com.fluxite.compat.draconicevolution.InfusionBridgeBlockEntity;

/** The DE compat bridge's GeckoLib model (geo/infusion_bridge.geo.json). Static - no animated
 *  bones, so it needs no subclass of its own. */
public class InfusionBridgeModel extends FluxiteBlockGeoModel<InfusionBridgeBlockEntity> {

    public InfusionBridgeModel() {
        super("infusion_bridge", "geo/infusion_bridge.geo.json", TRANSLUCENT);
    }
}