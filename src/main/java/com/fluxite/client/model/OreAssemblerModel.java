package com.fluxite.client.model;

import com.fluxite.block.OreAssemblerBlockEntity;

import software.bernie.geckolib.animation.AnimationState;

/**
 * Spins the drill.
 *
 * <p>Each of the six beam bones is pivoted on its own cube's centre, not on a shared hub, so they
 * are driven individually: rotating the empty {@code beams} parent would instead swing the whole
 * set around its own (offset) pivot and throw the arms off the ore. Spinning each bone in place is
 * what reads as a rotating drill head.
 *
 * <p>The spin axis is the axis each arm already points along - Y for the top and bottom bars, X
 * for the two side-on-the-x arms, Z for the two on z. Spinning everything about Y looked right for
 * the vertical pair but made the horizontal arms tumble end-over-end instead of boring into their
 * own axis.
 *
 * <p>Visibility and tint of the individual bones are handled in the renderer - hiding the
 * {@code ore} bone here would hide the beams with it, since GeckoLib skips a bone's whole subtree
 * when the bone is hidden.
 */
public class OreAssemblerModel extends FluxiteBlockGeoModel<OreAssemblerBlockEntity> {

    /** The six drill arms, in the order they appear in the geo file. */
    public static final String[] BEAM_BONES = {"west", "east", "top", "bottom", "north", "south"};

    public OreAssemblerModel() {
        super("ore_assembler", "geo/ore_assembler.geo.json", TRANSLUCENT);
    }

    @Override
    public void setCustomAnimations(OreAssemblerBlockEntity animatable, long instanceId,
                                    AnimationState<OreAssemblerBlockEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        float degrees = (float) Math.toDegrees(animatable.clientBeamAngle) % 360f;
        for (String name : BEAM_BONES) {
            final float angle = degrees;
            getBone(name).ifPresent(bone -> spin(bone, angle));
        }
    }

    /** Rotates a beam about the axis it extends along. */
    private static void spin(software.bernie.geckolib.cache.object.GeoBone bone, float angle) {
        switch (bone.getName()) {
            case "west", "east" -> bone.setRotX(angle);
            case "north", "south" -> bone.setRotZ(angle);
            default -> bone.setRotY(angle);
        }
    }
}