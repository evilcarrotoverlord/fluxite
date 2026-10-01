package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.util.SunPosition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/** One combined model for the whole railgun - base, head and rails (bone2/bone3) - in a single
 *  skeleton. The head is just a bone authored at its real pivot, so aiming it is one setRotX/setRotY
 *  per frame and GeckoLib composes the parent chain itself. */
public class RailgunModel extends DefaultedBlockGeoModel<RailgunBlockEntity> {

    private static final String HEAD_BONE = "railgun head";

    /** Time constant (in ticks) of the exponential ease used to smooth aim. Smaller = faster
     *  to the sun but more snap; larger = lazier sweep. 1.5 keeps the sunset/stock-return and
     *  sunrise/track-start swings visibly smooth instead of a snap. */
    private static final float AIM_SMOOTH_TAU = 1.5F;

    /** Hard cap on the ease applied in any single frame, so a big render gap (chunk reload,
     *  frame hitch) can never teleport - or "clip" - the head to its stock north pose. */
    private static final float MAX_FRAME_EASE = 0.08F;

    // Hoisted: the texture never changes, so the RenderType is rebuilt once, not per frame.
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    public RailgunModel() {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "railgun"));
    }

    @Override
    public ResourceLocation getModelResource(RailgunBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/railgun.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(RailgunBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(RailgunBlockEntity animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }

    /** Aims the railgun_head bone (and bone2/bone3, parented to it) at the sun by setting the
     *  bone's own yaw/pitch - no external pose math.
     *
     *  Tracking runs whenever the railgun is in the overworld AND the sun is above the horizon;
     *  being blocked from actually firing doesn't stop the barrel aiming (obstruction only
     *  stops shots, see RailgunBlockEntity#hasLineOfSightToSun). When the sun goes down the
     *  target returns to the rest pose and the head eases back instead of swinging under.
     *
     *  Solving Ry(yaw) * Rx(pitch) * (0,0,-1) = sunDir: GeckoLib applies Ry then Rx (see
     *  RenderUtil#rotateMatrixAroundBone), and for a non-directional block bone-local axes are
     *  world axes (-Z north, +X east, +Y up). That gives pitch = atan2(y, horizontal) and
     *  yaw = -atan2(x, -z), verified numerically against the vanilla sun path.
     *
     *  Client-only per-entity state on the block entity (aimYaw / aimPitch) eases the bone
     *  toward the solved target each frame, frame-rate independent, so there's no one-frame
     *  snapping when tracking starts, ends, or the sun crosses a yaw wrap boundary. */
    @Override
    public void setCustomAnimations(RailgunBlockEntity animatable, long instanceId, AnimationState<RailgunBlockEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);

        var headBone = getBone(HEAD_BONE).orElse(null);
        if (headBone == null) return;

        var level = animatable.getLevel();
        if (level == null) return;

        float timeOfDay = level.getTimeOfDay(animationState.getPartialTick());
        Vector3f sunDir = SunPosition.direction(timeOfDay);
        boolean tracking = animatable.isValidLocation() && sunDir.y > 0;

        float horizontal = (float) Math.sqrt(sunDir.x * sunDir.x + sunDir.z * sunDir.z);
        float targetYaw = tracking ? -(float) Math.atan2(sunDir.x, -sunDir.z) : 0f;
        float targetPitch = tracking ? (float) Math.atan2(sunDir.y, horizontal) : 0f;

        long now = level.getGameTime();
        if (animatable.lastAimUpdateTick == Long.MIN_VALUE) {
            animatable.lastAimUpdateTick = now;
        }
        float elapsedTicks = (now - animatable.lastAimUpdateTick) + animationState.getPartialTick();
        animatable.lastAimUpdateTick = now;
        float ease = Math.min(
                Math.max(1.0F - (float) Math.exp(-elapsedTicks / AIM_SMOOTH_TAU), 0F),
                MAX_FRAME_EASE);

        float yawDelta = (float) Math.atan2(
                Math.sin(targetYaw - animatable.aimYaw),
                Math.cos(targetYaw - animatable.aimYaw));
        animatable.aimYaw += yawDelta * ease;
        animatable.aimPitch += (targetPitch - animatable.aimPitch) * ease;

        headBone.setRotX(animatable.aimPitch);
        headBone.setRotY(animatable.aimYaw);
    }
}
