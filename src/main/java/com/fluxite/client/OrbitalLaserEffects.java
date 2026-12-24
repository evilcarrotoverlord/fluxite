package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.util.SunPosition;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The light-emitting half of the orbital laser's look, drawn on top of the base beam from
 *  {@link OrbitalLaserRenderHandler}.
 *
 *  <p>The base beam is two translucent layers, and translucent layers can only ever darken or tint
 *  what is behind them, so it reads as a coloured tube rather than as light. Everything here is
 *  <em>additive</em>: it adds light to the scene, so overlapping layers bloom towards white the way
 *  a real energy beam does. It is split into three passes, because each uses its own texture:
 *
 *  <ol>
 *   <li><b>Beam layers</b> - a white-hot core, two wide soft halos around the beam, and, while the
 *       three spin-in beams converge, a halo on each of them.</li>
 *   <li><b>Rings</b> - energy rings sliding down the beam towards the ground, a ring on the ground
 *       that closes in as the spin-in finishes, three shockwaves thrown out on impact and a slower
 *       pulse ring for as long as the beam holds.</li>
 *   <li><b>Glow sprites</b> - a charging flare during the spin-in, then a glowing pool on the
 *       ground, a camera-facing flare at the impact point and a bright flash on the landing tick.</li>
 *  </ol>
 *
 *  <p>The three passes must not be interleaved: asking the buffer source for a different render
 *  type ends the previous one, which would invalidate a consumer still held for it. Each pass takes
 *  its consumer once, draws every shot, then ends its own batch. Geometry is anchored to the beam
 *  the same way the base beam is (target + sun direction, or straight up for a portal shot), so the
 *  layers always sit on the drawn beam. */
final class OrbitalLaserEffects {

    private static final ResourceLocation BEAM_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/orbitallaser.png");
    private static final ResourceLocation GLOW_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/orbitallaser_glow.png");
    private static final ResourceLocation RING_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/orbitallaser_ring.png");

    private static final RenderType ADD_BEAM = additive("fluxite_orbital_add_beam", BEAM_TEXTURE, false);
    private static final RenderType ADD_RING = additive("fluxite_orbital_add_ring", RING_TEXTURE, true);
    private static final RenderType ADD_GLOW = additive("fluxite_orbital_add_glow", GLOW_TEXTURE, true);

    private static final int FULL_BRIGHT = 15728880;

    // Same values the base beam uses for its spin-in, so the halos sit on the same three columns.
    private static final float SPIN_START_RADIUS = 10.0F;
    private static final float SPIN_MIN_RADIUS = 0.05F;
    private static final float SPIN_TURNS = 2.0F;
    private static final int SPIN_BEAM_COUNT = 3;
    private static final float SCROLL_SPEED = 4.0F;
    private static final float V_TILE_BLOCKS = 16.0F;
    private static final float TAU = (float) (Math.PI * 2.0);

    /** The ring texture's bright band sits at this fraction of its half-size, so a ring of a given
     *  radius is drawn on a quad of {@code radius / RING_PEAK}. */
    private static final float RING_PEAK = 0.78F;

    // Energy rings running down the beam.
    private static final float TRAVEL_LENGTH = 110.0F;
    private static final int TRAVEL_RINGS = 9;
    private static final float TRAVEL_SPEED = 2.2F;

    // Shockwaves on impact.
    private static final int SHOCK_RINGS = 3;
    private static final float SHOCK_STAGGER_TICKS = 6.0F;
    private static final float SHOCK_LIFE_TICKS = 26.0F;
    private static final float FLASH_TICKS = 12.0F;
    private static final float PULSE_RING_TICKS = 24.0F;

    // Energy helixes winding up the beam.
    private static final int HELIX_STRANDS = 3;
    private static final int HELIX_BEADS = 44;
    private static final float HELIX_LENGTH = 64.0F;

    // The sun itself, drawn as a flare at the far end of a sun-fed beam.
    private static final float SUN_FLARE_DISTANCE = 250.0F;
    private static final float SUN_FLARE_SIZE = 26.0F;

    // The dome of light thrown up by the landing.
    private static final float DOME_TICKS = 16.0F;
    private static final int DOME_LAT = 6;
    private static final int DOME_LON = 20;
    private static final float[] DOME_COS = new float[DOME_LON + 1];
    private static final float[] DOME_SIN = new float[DOME_LON + 1];
    static {
        for (int j = 0; j <= DOME_LON; j++) {
            float theta = j * TAU / DOME_LON;
            DOME_COS[j] = (float) Math.cos(theta);
            DOME_SIN[j] = (float) Math.sin(theta);
        }
    }

    private OrbitalLaserEffects() {}

    /** One shot's per-frame numbers, worked out once and shared by all three passes. */
    private static final class Frame {
        OrbitalLaserClientState.Shot shot;
        float elapsed;
        /** Ticks since the thick beam began; negative while the spin-in is still running. */
        float thick;
        Vector3f centre;
        Vector3f ground;
        Vector3f dir;
        Vector3f origin;
        Vector3f base;
        float r;
        float g;
        float b;
        /** Current half-width of the thick beam, 0 during the spin-in. */
        float halfWidth;
        float fullHalf;
        /** halfWidth as a fraction of the full width: fades the effects in with the swell and out with the shrink. */
        float frac;
    }

    private static RenderType additive(String name, ResourceLocation texture, boolean blur) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.RENDERTYPE_BEACON_BEAM_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(texture, blur, false))
                .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .setCullState(RenderStateShard.NO_CULL)
                .createCompositeState(false);
        return RenderType.create(name, DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 256, state);
    }

    static void render(MultiBufferSource.BufferSource buffers, Vec3 camera,
                       List<OrbitalLaserClientState.Shot> shots, Level level,
                       long gameTime, float partialTick) {
        if (shots.isEmpty()) return;

        List<Frame> frames = buildFrames(camera, shots, level, gameTime, partialTick);
        if (frames.isEmpty()) return;

        Minecraft minecraft = Minecraft.getInstance();
        Camera cam = minecraft.gameRenderer.getMainCamera();
        Vector3f left = new Vector3f(cam.getLeftVector());
        Vector3f up = new Vector3f(cam.getUpVector());
        Matrix4f matrix = new PoseStack().last().pose();
        float time = gameTime + partialTick;

        float farBlocks = (float) (minecraft.options.getEffectiveRenderDistance() * 64.0);
        float reach = Math.max(SunPosition.SUN_DISTANCE, farBlocks * 0.95F);

        // The beam must not fade into the fog, exactly as in the base pass.
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1_000_000f);
        RenderSystem.setShaderFogEnd(2_000_000f);
        try {
            VertexConsumer beam = buffers.getBuffer(ADD_BEAM);
            for (Frame f : frames) beamLayers(beam, matrix, f, reach, time, gameTime, partialTick);
            buffers.endBatch(ADD_BEAM);

            VertexConsumer ring = buffers.getBuffer(ADD_RING);
            for (Frame f : frames) rings(ring, matrix, f, time);
            buffers.endBatch(ADD_RING);

            VertexConsumer glow = buffers.getBuffer(ADD_GLOW);
            for (Frame f : frames) glowSprites(glow, matrix, f, left, up, time);
            buffers.endBatch(ADD_GLOW);
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
        }
    }

    private static List<Frame> buildFrames(Vec3 camera, List<OrbitalLaserClientState.Shot> shots, Level level,
                                           long gameTime, float partialTick) {
        List<Frame> frames = new ArrayList<>(shots.size());
        Vector3f sunDirection = SunPosition.direction(level.getTimeOfDay(partialTick));

        for (OrbitalLaserClientState.Shot shot : shots) {
            float elapsed = (gameTime - shot.startTime) + partialTick;
            if (elapsed < 0.0F) continue;

            Frame f = new Frame();
            f.shot = shot;
            f.elapsed = elapsed;
            f.thick = elapsed - OrbitalLaserAbility.SPIN_TICKS;
            f.fullHalf = shot.maxWidth * 0.5F;
            f.halfWidth = f.thick >= 0.0F
                    ? OrbitalLaserRenderHandler.thickHalfWidth(f.thick, shot.maxWidth, shot.holdTicks) : 0.0F;
            // Once the beam has shrunk away there is nothing left to light.
            if (f.thick >= 0.0F && f.halfWidth <= 0.0F) continue;
            f.frac = f.fullHalf > 0.0F ? Math.min(1.0F, f.halfWidth / f.fullHalf) : 0.0F;

            f.centre = new Vector3f(
                    (float) (shot.pos.getX() + 0.5 - camera.x),
                    (float) (shot.pos.getY() + 0.5 - camera.y),
                    (float) (shot.pos.getZ() + 0.5 - camera.z));
            // Just above the top face of the target block, so ground effects do not z-fight it.
            f.ground = new Vector3f(f.centre.x, f.centre.y + 0.52F, f.centre.z);

            int cutDepth = OrbitalLaserAbility.cutDepth(shot.pos.getY(), level.getMinBuildHeight(),
                    f.fullHalf, shot.holdTicks);
            float extension = OrbitalLaserAbility.BASE_EXTENSION + cutDepth;

            if (shot.portal) {
                BlockPos anchor = SkyPortalState.anchorFor(shot.pos, level.getMaxBuildHeight());
                f.origin = new Vector3f(
                        (float) (anchor.getX() + 0.5 - camera.x),
                        (float) (anchor.getY() + 0.5 - camera.y),
                        (float) (anchor.getZ() + 0.5 - camera.z));
                f.dir = new Vector3f(0.0F, 1.0F, 0.0F);
            } else {
                f.origin = new Vector3f(sunDirection).mul(SunPosition.SUN_DISTANCE);
                f.dir = sunDirection;
            }
            f.base = new Vector3f(f.centre).sub(new Vector3f(f.dir).mul(extension));

            f.r = ((shot.color >> 16) & 0xFF) / 255.0F;
            f.g = ((shot.color >> 8) & 0xFF) / 255.0F;
            f.b = (shot.color & 0xFF) / 255.0F;
            frames.add(f);
        }
        return frames;
    }

    // ── Pass 1: beam layers ──────────────────────────────────────────────────

    private static void beamLayers(VertexConsumer c, Matrix4f matrix, Frame f, float reach, float time,
                                   long gameTime, float partialTick) {
        float phase = (float) Math.floorMod(gameTime, 40) + partialTick;
        float rotationDeg = phase * 2.25F - 45.0F;
        float spinCos = (float) Math.cos(rotationDeg * 0.0174532925F);
        float spinSin = (float) Math.sin(rotationDeg * 0.0174532925F);

        if (f.thick < 0.0F) {
            // Spin-in: a soft halo and a hot thread on each of the three converging columns.
            float progress = Math.min(1.0F, f.elapsed / OrbitalLaserAbility.SPIN_TICKS);
            float radius = SPIN_START_RADIUS * (1.0F - progress);
            if (radius < SPIN_MIN_RADIUS) return;

            float angle = (f.shot.phaseOffset + progress * SPIN_TURNS) * TAU;
            Vector3f[] frame = OrbitalLaserRenderHandler.perpendicularFrame(f.origin);
            float scroll = scrollOffset(phase, 3.0F);
            float haloAlpha = 0.16F + 0.30F * progress;
            for (int i = 0; i < SPIN_BEAM_COUNT; i++) {
                float beamAngle = angle + i * (TAU / SPIN_BEAM_COUNT);
                Vector3f foot = new Vector3f(f.base)
                        .add(new Vector3f(frame[0]).mul((float) Math.cos(beamAngle) * radius))
                        .add(new Vector3f(frame[1]).mul((float) Math.sin(beamAngle) * radius));
                Vector3f top = OrbitalLaserRenderHandler.farPointFrom(f.origin, reach, foot);
                if (top.lengthSquared() < 1e-4f) continue;
                layer(c, matrix, foot, top, 0.30F, f.r, f.g, f.b, haloAlpha, scroll, 1.0F, spinSin, spinCos);
                layer(c, matrix, foot, top, 0.06F, mix(f.r), mix(f.g), mix(f.b), 0.95F, scroll, 3.0F,
                        spinSin, spinCos);
            }
            return;
        }

        float hw = f.halfWidth;
        // A slow breathing in the width, two incommensurate sines so it never visibly loops.
        float pulse = 1.0F + 0.045F * (float) Math.sin(time * 0.85F) + 0.03F * (float) Math.sin(time * 2.1F + 1.3F);
        Vector3f top = OrbitalLaserRenderHandler.farPointFrom(f.origin, reach, f.base);
        if (top.lengthSquared() < 1e-4f) return;

        // Halos stay a bounded distance wider than the beam, so a very wide beam does not bloom
        // into an enormous cloud.
        float inner = (hw + Math.min(hw * 0.5F, 3.0F)) * pulse;
        float outer = (hw + Math.min(hw * 1.4F, 7.0F)) * pulse;
        float hot = Math.max(0.06F, hw * 0.5F) * pulse;
        layer(c, matrix, f.base, top, outer, f.r, f.g, f.b, 0.07F, scrollOffset(phase, -1.0F), 0.5F, spinSin, spinCos);
        layer(c, matrix, f.base, top, inner, f.r, f.g, f.b, 0.20F, scrollOffset(phase, 1.0F), 1.0F, spinSin, spinCos);
        layer(c, matrix, f.base, top, hot, mix(f.r), mix(f.g), mix(f.b), 0.90F, scrollOffset(phase, 3.0F), 3.0F,
                spinSin, spinCos);
    }

    /** The base beam's v-scroll, with the speed scaled by a whole number so the 40 tick wrap stays
     *  seamless (the texture repeats every whole unit of v). */
    private static float scrollOffset(float phase, float speedMultiplier) {
        float scroll = -phase * SCROLL_SPEED * speedMultiplier;
        return (float) (scroll * 0.2F - Math.floor(scroll * 0.1F));
    }

    /** One additive cylinder from base along top. */
    private static void layer(VertexConsumer c, Matrix4f matrix, Vector3f base, Vector3f top, float radius,
                              float r, float g, float b, float alpha, float vScroll, float vTiling,
                              float spinSin, float spinCos) {
        float tiles = top.length() / V_TILE_BLOCKS;
        OrbitalLaserRenderHandler.addBeaconColumn(c, matrix, base, top, radius, r, g, b, alpha,
                vScroll, tiles * vTiling + vScroll, OrbitalLaserRenderHandler.tilesAcross(radius),
                spinSin, spinCos);
    }

    /** A colour pushed most of the way to white: what the hottest part of the beam looks like. */
    private static float mix(float channel) {
        return channel + (1.0F - channel) * 0.82F;
    }

    // ── Pass 2: rings ────────────────────────────────────────────────────────

    private static void rings(VertexConsumer c, Matrix4f matrix, Frame f, float time) {
        if (f.thick < 0.0F) {
            // The spin-in's three columns touch down on a circle that closes towards the target.
            float progress = Math.min(1.0F, f.elapsed / OrbitalLaserAbility.SPIN_TICKS);
            float radius = SPIN_START_RADIUS * (1.0F - progress);
            if (radius < SPIN_MIN_RADIUS) return;
            float alpha = 0.18F + 0.55F * progress;
            flatRing(c, matrix, f.ground, radius, f.r, f.g, f.b, alpha);
            return;
        }

        float hw = f.halfWidth;
        float frac = f.frac;

        // Energy sliding down the beam, one ring per slot, fading out with height.
        Vector3f[] frame = OrbitalLaserRenderHandler.perpendicularFrame(f.dir);
        float spacing = TRAVEL_LENGTH / TRAVEL_RINGS;
        float ringRadius = hw * 1.25F + 0.5F;
        for (int k = 0; k < TRAVEL_RINGS; k++) {
            float travelled = (time * TRAVEL_SPEED + k * spacing) % TRAVEL_LENGTH;
            float d = TRAVEL_LENGTH - travelled;
            float fade = (1.0F - d / TRAVEL_LENGTH);
            fade = (float) Math.pow(fade, 0.8) * Math.min(1.0F, d / 4.0F);
            float alpha = 0.55F * frac * fade;
            if (alpha < 0.01F) continue;
            Vector3f p = new Vector3f(f.centre).add(new Vector3f(f.dir).mul(d));
            float s = ringRadius / RING_PEAK;
            quad(c, matrix, p.x, p.y, p.z,
                    frame[0].x * s, frame[0].y * s, frame[0].z * s,
                    frame[1].x * s, frame[1].y * s, frame[1].z * s,
                    mix(f.r), mix(f.g), mix(f.b), alpha);
        }

        // Three shockwaves thrown out across the ground on impact.
        float maxReach = Math.min(f.shot.maxWidth * 1.5F + 8.0F, 36.0F);
        for (int k = 0; k < SHOCK_RINGS; k++) {
            float t = (f.thick - k * SHOCK_STAGGER_TICKS) / SHOCK_LIFE_TICKS;
            if (t <= 0.0F || t >= 1.0F) continue;
            float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
            float radius = f.fullHalf + ease * maxReach;
            float alpha = (float) Math.pow(1.0F - t, 1.5) * 0.9F;
            float white = 0.5F * (1.0F - t);
            flatRing(c, matrix, f.ground, radius,
                    f.r + (1.0F - f.r) * white, f.g + (1.0F - f.g) * white, f.b + (1.0F - f.b) * white, alpha);
        }

        // For as long as the beam holds, a gentler ring keeps rolling outwards.
        if (f.thick > SHOCK_LIFE_TICKS * 0.7F) {
            float t = (f.thick % PULSE_RING_TICKS) / PULSE_RING_TICKS;
            float radius = hw * (1.0F + 1.6F * t) + 0.5F;
            float alpha = 0.40F * frac * (1.0F - t);
            flatRing(c, matrix, f.ground, radius, f.r, f.g, f.b, alpha);
        }
    }

    private static void flatRing(VertexConsumer c, Matrix4f matrix, Vector3f at, float radius,
                                 float r, float g, float b, float alpha) {
        if (alpha < 0.01F) return;
        float s = radius / RING_PEAK;
        quad(c, matrix, at.x, at.y, at.z, s, 0.0F, 0.0F, 0.0F, 0.0F, s, r, g, b, alpha);
    }

    // ── Pass 3: glow sprites ─────────────────────────────────────────────────

    private static void glowSprites(VertexConsumer c, Matrix4f matrix, Frame f, Vector3f left, Vector3f up,
                                    float time) {
        if (f.thick < 0.0F) {
            // Charging: a flare at the target that swells and brightens as the columns close in.
            float progress = Math.min(1.0F, f.elapsed / OrbitalLaserAbility.SPIN_TICKS);
            float p2 = progress * progress;
            float flicker = 0.9F + 0.1F * (float) Math.sin(time * (1.0F + progress * 3.0F));
            float size = 0.6F + 4.0F * p2;
            facing(c, matrix, f.ground, left, up, size, mix(f.r), mix(f.g), mix(f.b), (0.30F + 0.60F * p2) * flicker);
            // The sun answers: its flare swells as the strike is charged.
            sunFlare(c, matrix, f, left, up, 0.25F + 0.75F * p2, flicker);
            return;
        }

        float hw = f.halfWidth;
        float frac = f.frac;
        float flicker = 0.9F + 0.1F * (float) Math.sin(time * 0.7F);

        // A glowing pool on the ground under the beam.
        float pool = hw * 2.2F + 1.2F;
        flatGlow(c, matrix, f.ground, pool, f.r, f.g, f.b, 0.32F * frac * flicker);

        // A flare at the impact point that always faces the camera.
        float flare = Math.min(hw * 2.6F + 2.0F, 30.0F);
        facing(c, matrix, f.ground, left, up, flare, mix(f.r), mix(f.g), mix(f.b), 0.45F * frac * flicker);

        sunFlare(c, matrix, f, left, up, 0.6F + 0.4F * frac, flicker);
        helix(c, matrix, f, left, up, time);

        // A dome of light thrown up over the crater as the beam lands.
        if (f.thick < DOME_TICKS) {
            float t = f.thick / DOME_TICKS;
            float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
            float radius = f.fullHalf + 2.0F + ease * Math.min(f.shot.maxWidth * 1.2F + 6.0F, 28.0F);
            float alpha = (1.0F - t) * (1.0F - t) * 0.40F;
            dome(c, matrix, f.ground, radius, mix(f.r), mix(f.g), mix(f.b), alpha);
        }

        // The landing tick: a big white flash that blooms and dies in a fraction of a second.
        if (f.thick < FLASH_TICKS) {
            float t = f.thick / FLASH_TICKS;
            float size = Math.min(f.fullHalf * 5.0F + 8.0F, 50.0F) * (0.5F + 0.5F * t);
            float alpha = (1.0F - t) * (1.0F - t) * 0.9F;
            facing(c, matrix, f.ground, left, up, size, 1.0F, 1.0F, 1.0F, alpha);
        }
    }

    /** The sun as a glowing disc at the far end of the beam, so a strike visibly draws on it. Only for
     *  a sun-fed beam that is above the horizon; a portal shot comes from a rift, not the sun. */
    private static void sunFlare(VertexConsumer c, Matrix4f matrix, Frame f, Vector3f left, Vector3f up,
                                 float strength, float flicker) {
        if (f.shot.portal || f.dir.y <= 0.02F) return;
        Vector3f at = new Vector3f(f.centre).add(new Vector3f(f.dir).mul(SUN_FLARE_DISTANCE));
        facing(c, matrix, at, left, up, SUN_FLARE_SIZE * strength, mix(f.r), mix(f.g), mix(f.b),
                0.55F * strength * flicker);
    }

    /** Three strands of glowing beads winding up the beam, alternate strands turning the other way.
     *  Each bead is a small camera-facing sprite; they overlap into a continuous line. */
    private static void helix(VertexConsumer c, Matrix4f matrix, Frame f, Vector3f left, Vector3f up, float time) {
        Vector3f[] frame = OrbitalLaserRenderHandler.perpendicularFrame(f.dir);
        float radius = f.halfWidth * 1.35F + 0.9F;
        float hr = mix(f.r);
        float hg = mix(f.g);
        float hb = mix(f.b);
        Vector3f at = new Vector3f();
        for (int strand = 0; strand < HELIX_STRANDS; strand++) {
            float turn = (strand & 1) == 0 ? 1.0F : -1.0F;
            float offset = strand * TAU / HELIX_STRANDS;
            for (int i = 0; i < HELIX_BEADS; i++) {
                float d = i * (HELIX_LENGTH / HELIX_BEADS);
                float fade = 1.0F - d / HELIX_LENGTH;
                float alpha = 0.70F * f.frac * fade;
                if (alpha < 0.02F) continue;
                float angle = d * 0.30F * turn + time * 0.25F * turn + offset;
                float cos = (float) Math.cos(angle) * radius;
                float sin = (float) Math.sin(angle) * radius;
                at.set(f.centre.x + f.dir.x * d + frame[0].x * cos + frame[1].x * sin,
                        f.centre.y + f.dir.y * d + frame[0].y * cos + frame[1].y * sin,
                        f.centre.z + f.dir.z * d + frame[0].z * cos + frame[1].z * sin);
                facing(c, matrix, at, left, up, 0.35F + 0.30F * fade, hr, hg, hb, alpha);
            }
        }
    }

    /** A hemisphere of additive light over {@code at}, brightest at the rim and fading towards the top. */
    private static void dome(VertexConsumer c, Matrix4f matrix, Vector3f at, float radius,
                             float r, float g, float b, float alpha) {
        if (alpha < 0.01F) return;
        float halfPi = (float) (Math.PI / 2.0);
        for (int i = 0; i < DOME_LAT; i++) {
            float phi0 = i * halfPi / DOME_LAT;
            float phi1 = (i + 1) * halfPi / DOME_LAT;
            float y0 = (float) Math.sin(phi0) * radius;
            float y1 = (float) Math.sin(phi1) * radius;
            float r0 = (float) Math.cos(phi0) * radius;
            float r1 = (float) Math.cos(phi1) * radius;
            float a0 = alpha * (1.0F - 0.7F * (phi0 / halfPi));
            float a1 = alpha * (1.0F - 0.7F * (phi1 / halfPi));
            for (int j = 0; j < DOME_LON; j++) {
                vertex(c, matrix, at.x + DOME_COS[j] * r0, at.y + y0, at.z + DOME_SIN[j] * r0, r, g, b, a0, 0.5F, 0.5F);
                vertex(c, matrix, at.x + DOME_COS[j + 1] * r0, at.y + y0, at.z + DOME_SIN[j + 1] * r0, r, g, b, a0, 0.5F, 0.5F);
                vertex(c, matrix, at.x + DOME_COS[j + 1] * r1, at.y + y1, at.z + DOME_SIN[j + 1] * r1, r, g, b, a1, 0.5F, 0.5F);
                vertex(c, matrix, at.x + DOME_COS[j] * r1, at.y + y1, at.z + DOME_SIN[j] * r1, r, g, b, a1, 0.5F, 0.5F);
            }
        }
    }

    private static void flatGlow(VertexConsumer c, Matrix4f matrix, Vector3f at, float radius,
                                 float r, float g, float b, float alpha) {
        if (alpha < 0.01F) return;
        quad(c, matrix, at.x, at.y, at.z, radius, 0.0F, 0.0F, 0.0F, 0.0F, radius, r, g, b, alpha);
    }

    /** A sprite centred on {@code at} that always faces the camera. */
    private static void facing(VertexConsumer c, Matrix4f matrix, Vector3f at, Vector3f left, Vector3f up,
                               float size, float r, float g, float b, float alpha) {
        if (alpha < 0.01F) return;
        quad(c, matrix, at.x, at.y, at.z,
                left.x * size, left.y * size, left.z * size,
                up.x * size, up.y * size, up.z * size, r, g, b, alpha);
    }

    // ── Geometry ─────────────────────────────────────────────────────────────

    /** A quad centred on (cx, cy, cz) spanning +/- A and +/- B, textured corner to corner. */
    private static void quad(VertexConsumer c, Matrix4f m, float cx, float cy, float cz,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float r, float g, float b, float a) {
        vertex(c, m, cx - ax - bx, cy - ay - by, cz - az - bz, r, g, b, a, 0.0F, 0.0F);
        vertex(c, m, cx + ax - bx, cy + ay - by, cz + az - bz, r, g, b, a, 1.0F, 0.0F);
        vertex(c, m, cx + ax + bx, cy + ay + by, cz + az + bz, r, g, b, a, 1.0F, 1.0F);
        vertex(c, m, cx - ax + bx, cy - ay + by, cz - az + bz, r, g, b, a, 0.0F, 1.0F);
    }

    private static void vertex(VertexConsumer c, Matrix4f m, float x, float y, float z,
                               float r, float g, float b, float a, float u, float v) {
        c.addVertex(m, x, y, z)
                .setColor(r, g, b, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
    }
}
