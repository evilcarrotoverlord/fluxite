package com.fluxite.client.renderer;

import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.util.SunPosition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Pre-shot charge arcs/particles drawn on the block-entity render pass, plus the world-space
 *  helpers SunBeamRenderHandler uses to draw the fired sun-beam from the AFTER_SKY pass (which is
 *  not per-block culled, so the shot stays visible flying overhead even when the railgun sits
 *  behind the player). Both anchor to the barrel tip-line of railgun.geo.json's railgun_head
 *  bone: pivot [0, 21.5, 0] with the rail cubes running out to z=-17, i.e. 17/16 blocks of barrel
 *  past the pivot along the aim direction. The charge crackle plays around the real muzzle; the
 *  fired beam starts half a block further back, inside the barrel, so shots read as coming out of
 *  it, and its tip chases the sun cube's centre (camera-relative sunDirection*SUN_DISTANCE, see
 *  SunBeamRenderHandler.sunlightContact) so it always lands on the sun wherever the viewing player
 *  stands. */
public final class RailgunFireBeamRenderer {

    private RailgunFireBeamRenderer() {}

    private static final float PARTICLE_TRAIL_MAX_DISTANCE = 80.0F;

    /** railgun.geo.json head bone pivot Y, Blockbench units -> blocks. */
    private static final float HEAD_PIVOT_Y = 21.5F / 16F;
    /** Barrel tip distance past the pivot (rails reach z=-17); the charge arcs and muzzle
     *  flash sparkle around this point. */
    private static final float MUZZLE_OFFSET = 17F / 16F;
    /** Where the shot actually starts - a full block behind the muzzle plus 3 pixels forward
     *  (so 13 pixels inside the barrel) to come out of the barrel rather than spawn at its tip. */
    private static final float BEAM_MUZZLE_OFFSET = MUZZLE_OFFSET - 1.0F + 3F / 16F;

    private static final float CHARGE_MIN_RADIUS = 0.5F;
    private static final float CHARGE_MAX_RADIUS = 1.8F;
    private static final int CHARGE_ARC_MAX_COUNT = 4;
    private static final float CHARGE_ARC_HALF_WIDTH = 0.035F;

    static void render(RailgunBlockEntity be, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource) {
        Level level = be.getLevel();
        if (level == null) return;

        long gameTime = level.getGameTime();
        // The barrel always aims at the sun (RailgunModel), so the charge arcs cluster at the
        // muzzle along that same direction.
        Vector3f sunDir = SunPosition.direction(level.getTimeOfDay(partialTick));
        Vec3 direction = new Vec3(sunDir.x, sunDir.y, sunDir.z);

        // Anchored to the head bone pivot; GeckoLib centers block models at (0.5, _, 0.5).
        Vec3 localMuzzle = new Vec3(0.5, HEAD_PIVOT_Y, 0.5).add(direction.scale(MUZZLE_OFFSET));
        Vec3 worldMuzzle = new Vec3(
                be.getBlockPos().getX() + 0.5,
                be.getBlockPos().getY() + HEAD_PIVOT_Y,
                be.getBlockPos().getZ() + 0.5
        ).add(direction.scale(MUZZLE_OFFSET));

        if (gameTime < be.chargeEffectEndTime) {
            float progress = 1.0F - Mth.clamp(
                    (be.chargeEffectEndTime - gameTime - partialTick) / (float) RailgunBlockEntity.CHARGE_TICKS,
                    0.0F, 1.0F);

            poseStack.pushPose();
            drawChargeArcs(poseStack, bufferSource.getBuffer(RenderType.lightning()),
                    localMuzzle, level.random, progress);
            poseStack.popPose();

            if (level.isClientSide() && be.lastChargeParticleSpawnTime != gameTime) {
                be.lastChargeParticleSpawnTime = gameTime;
                spawnChargeSparks(level, worldMuzzle, progress);
            }
        }
    }

    /** World-space origin of the fired beam: the barrel line half a block back from the muzzle (the
     *  same clamp the old per-BE beam used), so shots read as coming out of the barrel. */
    public static Vec3 shotStartWorld(BlockPos pos, Vector3f sunDir) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + HEAD_PIVOT_Y, pos.getZ() + 0.5)
                .add(new Vec3(sunDir.x, sunDir.y, sunDir.z).scale(BEAM_MUZZLE_OFFSET));
    }

    /** Two concentric 3D beams from {@code start} growing toward the sun point, drawn from
     *  the sky pass so the shot is never per-block culled. Each beam is a rectangular prism
     *  (4 sides + tip) that tapers toward the end. */
    public static void drawShotBeam(PoseStack poseStack, MultiBufferSource bufferSource,
                                    Vec3 start, Vec3 sunContact, float grow, float alpha) {
        Vec3 beamVec = sunContact.subtract(start);
        Vec3 tip = start.add(beamVec.scale(grow));

        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        drawBeam3D(poseStack, vc, start, tip, beamVec, 0.90F, 0.98F, 1.0F, 0.90F * alpha, 0.032F);
        drawBeam3D(poseStack, vc, start, tip, beamVec, 0.55F, 0.85F, 1.0F, 0.35F * alpha, 0.08F);
    }

    /** Muzzle flash burst plus a sparkling trail, called by the sky pass at most once per tick. */
    public static void spawnShotParticles(Level level, Vec3 start, Vec3 sunContact, float ticksElapsed) {
        Vec3 beamVec = sunContact.subtract(start);
        Vec3 beamDir = beamVec.normalize();
        Vec3 worldTip = start.add(beamDir.scale(Math.min(beamVec.length(), PARTICLE_TRAIL_MAX_DISTANCE)));
        spawnParticles(level, start, beamDir, worldTip, ticksElapsed);
    }

    /** A 3D beam: a rectangular prism from {@code from} to {@code to} that tapers toward the tip.
     *  Drawn as 4 side quads + a tip quad so it has real volume from any angle. */
    private static void drawBeam3D(PoseStack poseStack, VertexConsumer vc, Vec3 from, Vec3 to, Vec3 dir,
                                   float r, float g, float b, float a, float halfWidth) {
        if (a <= 0.001F || to.distanceToSqr(from) < 1.0E-4) return;
        Matrix4f mat = poseStack.last().pose();

        Vec3 side1 = dir.cross(new Vec3(0, 1, 0));
        if (side1.lengthSqr() < 1.0E-6) side1 = dir.cross(new Vec3(1, 0, 0));
        side1 = side1.normalize();
        Vec3 side2 = dir.cross(side1).normalize();

        float tipWidth = halfWidth * 0.35F;

        Vec3 b0 = from.subtract(side1.scale(halfWidth)).subtract(side2.scale(halfWidth));
        Vec3 b1 = from.add(side1.scale(halfWidth)).subtract(side2.scale(halfWidth));
        Vec3 b2 = from.add(side1.scale(halfWidth)).add(side2.scale(halfWidth));
        Vec3 b3 = from.subtract(side1.scale(halfWidth)).add(side2.scale(halfWidth));

        Vec3 t0 = to.subtract(side1.scale(tipWidth)).subtract(side2.scale(tipWidth));
        Vec3 t1 = to.add(side1.scale(tipWidth)).subtract(side2.scale(tipWidth));
        Vec3 t2 = to.add(side1.scale(tipWidth)).add(side2.scale(tipWidth));
        Vec3 t3 = to.subtract(side1.scale(tipWidth)).add(side2.scale(tipWidth));

        addQuad(vc, mat, b0, b1, t1, t0, r, g, b, a);
        addQuad(vc, mat, b1, b2, t2, t1, r, g, b, a);
        addQuad(vc, mat, b2, b3, t3, t2, r, g, b, a);
        addQuad(vc, mat, b3, b0, t0, t3, r, g, b, a);
        addQuad(vc, mat, t0, t1, t2, t3, r, g, b, a);
    }

    private static void addQuad(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                float r, float g, float bl, float alpha) {
        addVertex(vc, mat, a, r, g, bl, alpha);
        addVertex(vc, mat, b, r, g, bl, alpha);
        addVertex(vc, mat, c, r, g, bl, alpha);
        addVertex(vc, mat, d, r, g, bl, alpha);
    }

    private static void addVertex(VertexConsumer vc, Matrix4f mat, Vec3 pos, float r, float g, float b, float a) {
        vc.addVertex(mat, (float) pos.x, (float) pos.y, (float) pos.z).setColor(r, g, b, a);
    }

    /** Muzzle flash burst plus a sparkling trail along the beam. Called at most once per game
     *  tick by the caller (render() runs per frame). */
    private static void spawnParticles(Level level, Vec3 muzzle, Vec3 dir, Vec3 tip, float ticksElapsed) {
        RandomSource random = level.random;

        if (ticksElapsed < 1.0F) {
            for (int i = 0; i < 18; i++) {
                double spread = 0.12;
                level.addParticle(ParticleTypes.END_ROD,
                        muzzle.x + (random.nextDouble() - 0.5) * spread,
                        muzzle.y + (random.nextDouble() - 0.5) * spread,
                        muzzle.z + (random.nextDouble() - 0.5) * spread,
                        dir.x * 0.4, dir.y * 0.4, dir.z * 0.4);
            }
            for (int i = 0; i < 10; i++) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        muzzle.x, muzzle.y, muzzle.z,
                        (random.nextDouble() - 0.5) * 0.3,
                        (random.nextDouble() - 0.5) * 0.3,
                        (random.nextDouble() - 0.5) * 0.3);
            }
        }

        Vec3 span = tip.subtract(muzzle);
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(0.55F, 0.85F, 1.0F), 1.4F);
        for (int i = 0; i < 3; i++) {
            Vec3 p = muzzle.add(span.scale(random.nextDouble()));
            level.addParticle(dust, p.x, p.y, p.z, 0, 0, 0);
        }
        Vec3 trailPoint = muzzle.add(span.scale(random.nextDouble()));
        level.addParticle(ParticleTypes.END_ROD, trailPoint.x, trailPoint.y, trailPoint.z, 0, 0, 0);
    }

    /** Jagged two-segment arcs converging on the muzzle, re-drawn every frame so they crackle. */
    private static void drawChargeArcs(PoseStack poseStack, VertexConsumer vc, Vec3 localMuzzle,
                                       RandomSource random, float progress) {
        int count = 1 + Math.round(progress * (CHARGE_ARC_MAX_COUNT - 1));
        float alpha = 0.45F + progress * 0.5F;

        for (int i = 0; i < count; i++) {
            Vec3 from = shellPoint(localMuzzle, random);
            Vec3 dir = localMuzzle.subtract(from).normalize();
            // Jittered midpoint so each bolt reads as jagged rather than a straight line.
            Vec3 mid = from.add(localMuzzle.subtract(from).scale(0.5))
                    .add((random.nextDouble() - 0.5) * 0.12, (random.nextDouble() - 0.5) * 0.12,
                            (random.nextDouble() - 0.5) * 0.12);

            drawBeam3D(poseStack, vc, from, mid, dir, 0.75F, 0.92F, 1.0F, alpha, CHARGE_ARC_HALF_WIDTH);
            drawBeam3D(poseStack, vc, mid, localMuzzle, dir, 0.75F, 0.92F, 1.0F, alpha, CHARGE_ARC_HALF_WIDTH);
        }
    }

    /** Sparks drifting in toward the muzzle from the same shell as the arcs, once per tick. */
    private static void spawnChargeSparks(Level level, Vec3 worldMuzzle, float progress) {
        RandomSource random = level.random;
        int count = 1 + Math.round(progress * 3.0F);

        for (int i = 0; i < count; i++) {
            Vec3 spawnPos = shellPoint(worldMuzzle, random);
            Vec3 towardMuzzle = worldMuzzle.subtract(spawnPos).normalize();
            double speed = 0.08 + progress * 0.12;

            level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    spawnPos.x, spawnPos.y, spawnPos.z,
                    towardMuzzle.x * speed, towardMuzzle.y * speed, towardMuzzle.z * speed);
        }
    }

    private static Vec3 shellPoint(Vec3 center, RandomSource random) {
        double theta = random.nextDouble() * Math.PI * 2.0;
        double phi = Math.acos(2.0 * random.nextDouble() - 1.0);
        double radius = CHARGE_MIN_RADIUS + random.nextDouble() * (CHARGE_MAX_RADIUS - CHARGE_MIN_RADIUS);
        return center.add(
                radius * Math.sin(phi) * Math.cos(theta),
                radius * Math.cos(phi),
                radius * Math.sin(phi) * Math.sin(theta));
    }
}