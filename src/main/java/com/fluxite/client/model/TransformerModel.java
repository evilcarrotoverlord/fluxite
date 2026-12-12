package com.fluxite.client.model;

import com.fluxite.block.TransformerBlockEntity;
import software.bernie.geckolib.animation.AnimationState;

import java.util.HashMap;
import java.util.Map;

/** The transformer's model (geo/transformer.geo.json). The renderer flips the block 180 degrees
 *  and then applies GeckoLib's per-facing yaw, so the model's +Z end (the connection plate) always
 *  lands against the capacitor. The body renders cutout; only the dedicated "glass" bone is
 *  redrawn translucent so the semi-transparent glazing in fluxiteblock.png shows through.
 *
 *  The "energy" bone is the connector rod on the model-north (-Z) face. Its authored position is
 *  the rest state; when a cable or power-accepting device sits in front of the rod it slides 6px
 *  forward (smoothly) toward the neighbour. Because the offset is in the bone's own space it
 *  rotates with the block. */
public class TransformerModel extends FluxiteBlockGeoModel<TransformerBlockEntity> {

    private static final float ENERGY_SHIFT_PX = 6f; // full slide north, in geo pixels (6/16 block)
    private static final float SLIDE_SPEED = 4f; // how fast the rod eases out, per second

    /** Per-instance ease progress toward the target (1 = fully slid out). */
    private final Map<Long, Float> boneProgress = new HashMap<>();
    private final Map<Long, Double> lastTimes = new HashMap<>();

    public TransformerModel() {
        super("transformer", "geo/transformer.geo.json", CUTOUT);
    }

    @Override
    public void setCustomAnimations(TransformerBlockEntity animatable, long instanceId,
                                    AnimationState<TransformerBlockEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);

        boolean linked = animatable.getCableLink() != null;
        double now = System.nanoTime() / 1e9;
        double last = lastTimes.getOrDefault(instanceId, now);
        lastTimes.put(instanceId, now);
        float prev = boneProgress.getOrDefault(instanceId, 0f);
        float target = linked ? 1f : 0f;
        float eased;
        if (target != prev) {
            float delta = (float) Math.min(now - last, 0.1);
            float next = target > prev
                    ? Math.min(target, prev + delta * SLIDE_SPEED)
                    : Math.max(target, prev - delta * SLIDE_SPEED);
            boneProgress.put(instanceId, next);
            eased = next * next * (3f - 2f * next); // smoothstep
        } else {
            eased = prev;
        }

        getBone("energy").ifPresent(bone -> bone.setPosZ(-ENERGY_SHIFT_PX * eased));
    }
}
