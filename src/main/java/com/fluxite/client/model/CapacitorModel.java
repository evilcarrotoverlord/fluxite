package com.fluxite.client.model;

import com.fluxite.block.BaseCapacitorBlockEntity;

/** One class for all three capacitor variants (plain / infused / synaptic); the registry name is
 *  the only difference, and it drives both the asset id and the geo file name. */
public class CapacitorModel<T extends BaseCapacitorBlockEntity> extends FluxiteBlockGeoModel<T> {

    public CapacitorModel(String registryName) {
        super(registryName, "geo/" + registryName + ".geo.json", CUTOUT);
    }
}