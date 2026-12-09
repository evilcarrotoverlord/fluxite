package com.fluxite.client.model;

import com.fluxite.block.BatteryFaceMode;
import com.fluxite.block.FluxiteBatteryBlock;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import net.minecraft.core.Direction;
import software.bernie.geckolib.animation.AnimationState;

/** Battery model (geo/Battery.geo.json). Each face is a thin coloured plate bone named after the
 *  direction it faces ("top", "bottom", "north", "south", "east", "west"); geckolib mirrors the
 *  block entity's X axis, so the geo's "east" bone (authored at -X) shows up on the +X/east side,
 *  exactly like the cable. A plate hides when its face is DISABLED or when nothing energy-related
 *  is adjacent (FluxiteBatteryBlock#canConnect). The "charge bar" bone and frame stay visible. */
public class FluxiteBatteryModel extends FluxiteBlockGeoModel<FluxiteBatteryBlockEntity> {

    /** Direction -> side-plate bone name (direct mapping, see class javadoc). */
    private static final String[] SIDE_BONES = {
            "top", "bottom", "north", "south", "east", "west"
    };
    private static final Direction[] DIRECTIONS = {
            Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    // Translucent so the 1.6-size glass corners (inside "frame") keep their texture alpha.
    public FluxiteBatteryModel() {
        super("fluxite_battery", "geo/battery.geo.json", TRANSLUCENT);
    }

    @Override
    public void setCustomAnimations(FluxiteBatteryBlockEntity animatable, long instanceId, AnimationState<FluxiteBatteryBlockEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);

        var level = animatable.getLevel();
        var blockPos = animatable.getBlockPos();
        for (int i = 0; i < DIRECTIONS.length; i++) {
            Direction direction = DIRECTIONS[i];
            BatteryFaceMode mode = animatable.getFace(direction);
            // PUSH/PULL connectors are always visible, even with nothing attached (their plate
            // says what they do); NEUTRAL only shows its plate when something is actually joined.
            boolean show = mode != BatteryFaceMode.DISABLED
                    && (mode == BatteryFaceMode.PUSH || mode == BatteryFaceMode.PULL
                    || FluxiteBatteryBlock.canConnect(level, blockPos, direction));
            getBone(SIDE_BONES[i]).ifPresent(bone -> bone.setHidden(!show));
        }
    }
}