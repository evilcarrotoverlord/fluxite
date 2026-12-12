package com.fluxite.client.model;

import com.fluxite.block.GeneratorBlockEntity;
import software.bernie.geckolib.animation.AnimationState;

/** The fuel-burning generator's GeckoLib model (geo/fluxite_generator.geo.json). While burning,
 *  the eight piston bones (piston_1..8, two banks of four) stroke 3px down in sequence like a real
 *  engine's crank; at rest they sit fully up. Bone offset lives in the bone's own space (geo
 *  pixels), so it rotates with the block. Uses translucent rendering for the shared fluxiteblock.png glass. */
public class GeneratorModel extends FluxiteBlockGeoModel<GeneratorBlockEntity> {

    /** Full piston stroke, in geo pixels (3 px = 3/16 block). Negative setPosY = translate down
     *  into the machine body (RenderUtil.translateMatrixToBone negates posX only, so negating Y
     *  here moves the bone downward in world space). */
    private static final float STROKE_PX = 3f;
    /** Full down-and-up cycle in ticks (1 second); each piston lags the previous by a quarter. */
    private static final float CYCLE_TICKS = 20f;

    public GeneratorModel() {
        super("fluxite_generator", "geo/fluxite_generator.geo.json", TRANSLUCENT);
    }

    @Override
    public void setCustomAnimations(GeneratorBlockEntity animatable, long instanceId,
                                    AnimationState<GeneratorBlockEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);

        boolean burning = animatable.isBurning();
        float stroke = burning ? STROKE_PX : 0f;
        if (stroke <= 0f) {
            for (int i = 1; i <= 8; i++) {
                getBone("piston_" + i).ifPresent(bone -> bone.setPosY(0f));
            }
            return;
        }

        float t = (float) (animationState.getAnimationTick() + animationState.getPartialTick());
        float phase = t / CYCLE_TICKS;
        for (int i = 1; i <= 8; i++) {
            // pistons 5-8 are the second bank and repeat the first bank's four phases.
            float pistonPhase = (phase + ((i - 1) % 4) * 0.25f) % 1f;
            // 0 -> full stroke -> 0 over one cycle; cam-dwell keeps the piston parked at the
            // bottom briefly between strokes, reading more like a real engine than a sine.
            float p = (float) Math.sin(pistonPhase * Math.PI);
            float depth = stroke * p * p;
            getBone("piston_" + i).ifPresent(bone -> bone.setPosY(-depth));
        }
    }
}