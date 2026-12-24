package com.fluxite.client;

import com.fluxite.network.BlinkLinePayload;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

/** The teleport "blip". Departure: the body's width snaps into a bright vertical line, which
 *  stretches and then collapses to a point. Arrival: the same thing played backwards. */
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class BlinkLineEffect {

    private static final float DURATION_TICKS = 6.0F;
    /** Fraction of the departure spent squashing into a line. */
    private static final float SQUASH = 0.25F;
    private static final float LINE_HALF_WIDTH = 0.02F;

    private static final RenderType GLOW = RenderType.create("fluxite_blink_line",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    private static final class Blip {
        final BlinkLinePayload data;
        final ClientLevel level;
        int age;

        Blip(BlinkLinePayload data, ClientLevel level) {
            this.data = data;
            this.level = level;
        }
    }

    private static final List<Blip> ACTIVE = new ArrayList<>();

    private BlinkLineEffect() {}

    /** Call on the client thread. */
    public static void start(BlinkLinePayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) ACTIVE.add(new Blip(payload, level));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        ACTIVE.removeIf(blip -> blip.level != mc.level || ++blip.age > DURATION_TICKS);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(GLOW);
        for (Blip blip : ACTIVE) {
            if (blip.level != mc.level) continue;
            draw(vc, blip.data, Mth.clamp((blip.age + partial) / DURATION_TICKS, 0.0F, 1.0F), camera);
        }
        buffers.endBatch(GLOW);
    }

    private static void draw(VertexConsumer vc, BlinkLinePayload data, float time, Vec3 camera) {
        float t = data.arrival() ? 1.0F - time : time;

        // Camera-relative centre of the body.
        float cx = (float) (data.x() - camera.x);
        float cy = (float) (data.y() + data.height() * 0.5F - camera.y);
        float cz = (float) (data.z() - camera.z);
        float distance = Mth.sqrt(cx * cx + cz * cz);
        // Standing inside the column (your own arrival in first person) would flood the screen.
        if (distance < 0.6F) return;
        // Horizontal axis at right angles to the view, so the ribbon always faces the camera.
        float sx = -cz / distance;
        float sz = cx / distance;

        float halfHeight;
        float halfWidth;
        if (t < SQUASH) {
            float u = easeOut(t / SQUASH);
            halfWidth = Mth.lerp(u, data.width() * 0.6F, LINE_HALF_WIDTH);
            halfHeight = Mth.lerp(u, data.height() * 0.5F, data.height() * 1.1F);
        } else {
            float u = (t - SQUASH) / (1.0F - SQUASH);
            halfWidth = LINE_HALF_WIDTH * (1.0F - 0.5F * u);
            halfHeight = Math.max(0.04F, data.height() * 1.1F * (1.0F - u * u * u));
        }

        int color = data.color();
        float r = ((color >> 16) & 0xFF) / 255.0F;
        float g = ((color >> 8) & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;

        ribbon(vc, cx, cy, cz, sx, sz, halfWidth * 2.0F, halfHeight * 1.05F, r, g, b, 0.45F, 0.0F);
        ribbon(vc, cx, cy, cz, sx, sz, halfWidth, halfHeight, 1.0F, 1.0F, 1.0F, 1.0F, 0.7F);

        // A short horizontal glint as the line closes to a point.
        if (t > 0.8F) {
            float u = (t - 0.8F) / 0.2F;
            ribbon(vc, cx, cy, cz, sx, sz, 0.15F + 0.45F * Mth.sin(u * Mth.PI), 0.022F, r, g, b, 1.0F, 0.5F);
        }
    }

    /** An upright ribbon: opaque for the {@code solid} share of its width, fading out to the sides and tips. */
    private static void ribbon(VertexConsumer vc, float cx, float cy, float cz, float sx, float sz,
                               float halfWidth, float halfHeight, float r, float g, float b, float alpha,
                               float solid) {
        float body = halfHeight * 0.85F;
        for (int side = -1; side <= 1; side += 2) {
            float ex = cx + sx * halfWidth * side;
            float ez = cz + sz * halfWidth * side;
            float ix = cx + sx * halfWidth * solid * side;
            float iz = cz + sz * halfWidth * solid * side;
            // solid centre
            vertex(vc, cx, cy - body, cz, r, g, b, alpha);
            vertex(vc, cx, cy + body, cz, r, g, b, alpha);
            vertex(vc, ix, cy + body, iz, r, g, b, alpha);
            vertex(vc, ix, cy - body, iz, r, g, b, alpha);
            // soft edge
            vertex(vc, ix, cy - body, iz, r, g, b, alpha);
            vertex(vc, ix, cy + body, iz, r, g, b, alpha);
            vertex(vc, ex, cy + body, ez, r, g, b, 0);
            vertex(vc, ex, cy - body, ez, r, g, b, 0);
            // top and bottom tips
            for (int end = -1; end <= 1; end += 2) {
                vertex(vc, cx, cy + body * end, cz, r, g, b, alpha);
                vertex(vc, cx, cy + halfHeight * end, cz, r, g, b, 0);
                vertex(vc, ex, cy + halfHeight * end, ez, r, g, b, 0);
                vertex(vc, ex, cy + body * end, ez, r, g, b, 0);
            }
        }
    }

    private static void vertex(VertexConsumer vc, float x, float y, float z, float r, float g, float b, float a) {
        vc.addVertex(x, y, z).setColor(r, g, b, a);
    }

    private static float easeOut(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }
}
