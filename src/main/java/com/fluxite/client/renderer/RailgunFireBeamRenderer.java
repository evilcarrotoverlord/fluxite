package com.fluxite.client.renderer;

import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.util.SunPosition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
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

    /** Charge rings are all one size: 4 pixels across, which fits the gap between the rails. */
    private static final double RING_RADIUS = 2.0 / 16.0;
    private static final double RING_SOFTNESS = 0.8 / 16.0;
    private static final int RING_COUNT = 4;
    /** Rings appear this far past the muzzle and travel back to the orb. */
    private static final double RING_LEAD = 0.5;
    private static final int BLAST_TICKS = 9;

    static void render(RailgunBlockEntity be, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource) {
        Level level = be.getLevel();
        if (level == null) return;

        long gameTime = level.getGameTime();
        boolean charging = gameTime < be.chargeEffectEndTime;
        float blastAge = be.shotEffectTime == Long.MIN_VALUE ? BLAST_TICKS
                : gameTime - be.shotEffectTime + partialTick;
        if (!charging && blastAge >= BLAST_TICKS) return;

        // The barrel always aims at the sun (RailgunModel), so the effect follows that line.
        Vector3f sunDir = SunPosition.direction(level.getTimeOfDay(partialTick));
        Vec3 dir = new Vec3(sunDir.x, sunDir.y, sunDir.z).normalize();
        // Anchored to the head bone pivot; GeckoLib centers block models at (0.5, _, 0.5).
        Vec3 pivot = new Vec3(0.5, HEAD_PIVOT_Y, 0.5);
        Vec3 muzzle = pivot.add(dir.scale(MUZZLE_OFFSET));
        // Where the beam starts, at the back of the barrel: the charge gathers here.
        Vec3 breech = pivot.add(dir.scale(BEAM_MUZZLE_OFFSET));

        BlockPos pos = be.getBlockPos();
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition().subtract(pos.getX(), pos.getY(), pos.getZ());
        Vec3 left = new Vec3(camera.getLeftVector());
        Vec3 up = new Vec3(camera.getUpVector());

        // Two axes across the barrel.
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-6) side = dir.cross(new Vec3(1, 0, 0));
        side = side.normalize();
        Vec3 across = dir.cross(side).normalize();

        Matrix4f m = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(GlowDraw.ADDITIVE);

        if (charging) {
            float progress = 1.0F - Mth.clamp(
                    (be.chargeEffectEndTime - gameTime - partialTick) / (float) RailgunBlockEntity.CHARGE_TICKS,
                    0.0F, 1.0F);
            float time = gameTime + partialTick;
            drawOrb(vc, m, breech, left, up, progress, time);
            drawRings(vc, m, breech, muzzle.add(dir.scale(RING_LEAD)), side, across, progress);
            drawRailArcs(vc, m, eye, side, across, breech, muzzle, progress,
                    RandomSource.create(gameTime * 31L + pos.asLong()));
        } else {
            drawBlast(vc, m, breech, dir, side, across, left, up, blastAge / BLAST_TICKS);
        }
    }

    /** The plasma ball at the back of the barrel: swells and whitens as the shot builds. */
    private static void drawOrb(VertexConsumer vc, Matrix4f m, Vec3 center, Vec3 left, Vec3 up,
                                float progress, float time) {
        float flicker = 1.0F + 0.12F * progress * (float) Math.sin(time * 4.3F);
        GlowDraw.disc(vc, m, center, left, up, (0.4F + 0.9F * progress * progress) * flicker,
                0.15F, 0.55F, 1.0F, 0.20F + 0.20F * progress);
        GlowDraw.disc(vc, m, center, left, up, (0.20F + 0.35F * progress) * flicker, 0.4F, 0.85F, 1.0F, 0.75F);
        GlowDraw.disc(vc, m, center, left, up, (0.08F + 0.18F * progress) * flicker, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Equal-sized rings running from the front of the barrel back into the orb, faster and faster. */
    private static void drawRings(VertexConsumer vc, Matrix4f m, Vec3 orb, Vec3 front, Vec3 side, Vec3 across,
                                  float progress) {
        for (int i = 0; i < RING_COUNT; i++) {
            float phase = (progress * progress * 3.0F + i / (float) RING_COUNT) % 1.0F;
            Vec3 center = front.lerp(orb, phase);
            float alpha = Mth.clamp(phase * 5.0F, 0.0F, 1.0F);
            GlowDraw.ring(vc, m, center, side, across, RING_RADIUS, RING_SOFTNESS, 0.45F, 0.9F, 1.0F, alpha);
        }
    }

    /** Lightning crawling along the rails. */
    private static void drawRailArcs(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 side, Vec3 across,
                                     Vec3 breech, Vec3 muzzle, float progress, RandomSource random) {
        int rails = 2 + Math.round(progress * 3.0F);
        for (int i = 0; i < rails; i++) {
            double offset = (i % 2 == 0 ? 1 : -1) * 0.22;
            Vec3 from = breech.add(side.scale(offset));
            Vec3 to = muzzle.add(side.scale(offset * 0.3)).add(across.scale((random.nextDouble() - 0.5) * 0.15));
            drawBolt(vc, m, eye, from, to, 0.16, progress, random);
        }
    }

    private static void drawBolt(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 from, Vec3 to, double jitter,
                                 float progress, RandomSource random) {
        Vec3 previous = from;
        for (int i = 1; i <= 5; i++) {
            Vec3 next = from.lerp(to, i / 5.0);
            if (i < 5) {
                next = next.add((random.nextDouble() - 0.5) * jitter, (random.nextDouble() - 0.5) * jitter,
                        (random.nextDouble() - 0.5) * jitter);
            }
            float alpha = 0.4F + 0.6F * progress;
            GlowDraw.streak(vc, m, eye, previous, next, 0.07, 0.2F, 0.6F, 1.0F, alpha, alpha);
            GlowDraw.streak(vc, m, eye, previous, next, 0.02, 1.0F, 1.0F, 1.0F, alpha, alpha);
            previous = next;
        }
    }

    /** Release: a white flash and shockwave rings punched out along the barrel. */
    private static void drawBlast(VertexConsumer vc, Matrix4f m, Vec3 muzzle, Vec3 dir, Vec3 side, Vec3 across,
                                  Vec3 left, Vec3 up, float t) {
        float fade = (1.0F - t) * (1.0F - t);
        GlowDraw.disc(vc, m, muzzle, left, up, 2.0F + 2.5F * t, 0.6F, 0.9F, 1.0F, fade);
        GlowDraw.disc(vc, m, muzzle, left, up, 0.9F * (1.0F - t) + 0.2F, 1.0F, 1.0F, 1.0F, fade);
        float ease = 1.0F - fade;
        for (int i = 0; i < 3; i++) {
            Vec3 center = muzzle.add(dir.scale(i * 0.9 + ease * 1.5));
            GlowDraw.ring(vc, m, center, side, across, 0.3 + ease * (3.2 - i * 0.8), 0.18,
                    0.55F, 0.9F, 1.0F, fade);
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
}
