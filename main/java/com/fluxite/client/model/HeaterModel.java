package com.fluxite.client.model;

import com.fluxite.block.HeaterBlockEntity;
import software.bernie.geckolib.animation.AnimationState;

public class HeaterModel extends FluxiteBlockGeoModel<HeaterBlockEntity> {
    public HeaterModel() {
        super("heater", "geo/heater.geo.json", CUTOUT);
    }
}