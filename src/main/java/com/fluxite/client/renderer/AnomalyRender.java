package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The "anomalous mass" look, usable by items, entities and block entity renderers. The geometry
 *  wobbles on the CPU; the surface pattern comes from the rendertype_anomaly core shader.
 *  Centre the pose stack before calling. */
public final class AnomalyRender {

    private static final int GRID = 10;
    private static ShaderInstance shader;

    public static final RenderType TYPE = RenderType.create("fluxite_anomaly",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    private static final RenderType CORE_FALLBACK = RenderType.entityTranslucentEmissive(
            ResourceLocation.fromNamespaceAndPath("fluxite", "textures/entity/anomaly_core.png"));
    private static final RenderType HAZE_FALLBACK = RenderType.entityTranslucentEmissive(
            ResourceLocation.fromNamespaceAndPath("fluxite", "textures/entity/anomaly_haze.png"));

    private AnomalyRender() {}

    public static void setShader(ShaderInstance instance) {
        shader = instance;
    }

    /** A writhing blob of the given radius, with a faint haze around it. */
    public static void mass(PoseStack poseStack, MultiBufferSource buffers, float radius) {
        mass(poseStack, buffers, radius, false);
    }

    /** @param gui true in GUIs, where the custom shader works even with a shader pack on */
    public static void mass(PoseStack poseStack, MultiBufferSource buffers, float radius, boolean gui) {
        if (!gui && shaderPackInUse()) {
            texturedShell(poseStack, buffers.getBuffer(CORE_FALLBACK), radius, 1.0F, 0.2F, 255);
            texturedShell(poseStack, buffers.getBuffer(HAZE_FALLBACK), radius * 1.35F, 1.0F, 0.3F, 160);
            return;
        }
        VertexConsumer vc = buffers.getBuffer(TYPE);
        Matrix4f mat = poseStack.last().pose();
        shell(vc, mat, radius, 1.0F, 0.2F, 255);
        shell(vc, mat, radius * 1.35F, 1.0F, 0.3F, 110);
    }

    /** A full block of the same material, origin at the block's corner. */
    public static void block(PoseStack poseStack, MultiBufferSource buffers) {
        block(poseStack, buffers, false);
    }

    /** @param gui true in GUIs, where the custom shader works even with a shader pack on */
    public static void block(PoseStack poseStack, MultiBufferSource buffers, boolean gui) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        if (!gui && shaderPackInUse()) {
            texturedShell(poseStack, buffers.getBuffer(CORE_FALLBACK), 0.5F, 0.0F, 0.04F, 255);
            texturedShell(poseStack, buffers.getBuffer(HAZE_FALLBACK), 0.56F, 0.15F, 0.12F, 150);
            poseStack.popPose();
            return;
        }
        VertexConsumer vc = buffers.getBuffer(TYPE);
        Matrix4f mat = poseStack.last().pose();
        shell(vc, mat, 0.5F, 0.0F, 0.04F, 255);
        shell(vc, mat, 0.56F, 0.15F, 0.12F, 100);
        poseStack.popPose();
    }

    /** Shader packs hide custom core shaders in the world, so ask Iris through its API. */
    private static boolean shaderPackInUse() {
        if (!ModList.get().isLoaded("iris")) return false;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            return (Boolean) api.getMethod("isShaderPackInUse").invoke(instance);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** Same geometry with a scrolling texture on a vanilla render type. */
    private static void texturedShell(PoseStack poseStack, VertexConsumer vc, float radius,
                                      float roundness, float wobble, int alpha) {
        float time = (Util.getMillis() % 1_000_000L) / 1000.0F;
        int step = (int) (time * 7.0F);
        PoseStack.Pose pose = poseStack.last();
        for (int face = 0; face < 6; face++) {
            for (int i = 0; i < GRID; i++) {
                for (int j = 0; j < GRID; j++) {
                    // A few quads jump elsewhere in the texture, like the shader's tears.
                    boolean tear = Math.floorMod((face * 31 + i * 17 + j * 13 + step * 7) * 0x45d9f3b >> 8, 14) == 0;
                    float shift = tear ? 0.37F : 0.0F;
                    for (int corner = 0; corner < 4; corner++) {
                        int ci = i + (corner == 1 || corner == 2 ? 1 : 0);
                        int cj = j + (corner >= 2 ? 1 : 0);
                        Vector3f p = position(face, ci, cj, radius, roundness, wobble, time);
                        vc.addVertex(pose.pose(), p.x, p.y, p.z)
                                .setColor(255, tear ? 150 : 255, 255, alpha)
                                .setUv(ci / (float) GRID + face * 0.17F + time * 0.09F + shift,
                                        cj / (float) GRID - time * 0.06F + shift)
                                .setOverlay(OverlayTexture.NO_OVERLAY)
                                .setLight(LightTexture.FULL_BRIGHT)
                                .setNormal(pose, 0.0F, 1.0F, 0.0F);
                    }
                }
            }
        }
    }

    private static Vector3f cubePoint(int face, int i, int j) {
        float a = i * 2.0F / GRID - 1.0F;
        float b = j * 2.0F / GRID - 1.0F;
        float s = face % 2 == 0 ? 1.0F : -1.0F;
        return new Vector3f(face < 2 ? s : a, face >= 2 && face < 4 ? s : (face < 2 ? a : b),
                face >= 4 ? s : b);
    }

    private static Vector3f direction(int face, int i, int j) {
        return cubePoint(face, i, j).normalize();
    }

    private static Vector3f position(int face, int i, int j, float radius, float roundness,
                                     float wobble, float time) {
        Vector3f cube = cubePoint(face, i, j);
        float x = cube.x, y = cube.y, z = cube.z;
        Vector3f d = direction(face, i, j);
        float dx = d.x, dy = d.y, dz = d.z;

        float noise = Mth.sin(dx * 4.1F + time * 2.3F) * Mth.sin(dy * 3.7F - time * 1.7F)
                + Mth.sin(dz * 5.3F + time * 3.1F) * 0.6F
                + Mth.sin((dx + dy - dz) * 7.0F - time * 4.0F) * 0.35F;
        float size = radius * (1.0F + wobble * noise);
        return new Vector3f(Mth.lerp(roundness, x, dx) * size, Mth.lerp(roundness, y, dy) * size,
                Mth.lerp(roundness, z, dz) * size);
    }

    /** @param roundness 0 = cube, 1 = sphere */
    private static void shell(VertexConsumer vc, Matrix4f mat, float radius, float roundness,
                              float wobble, int alpha) {
        float time = (Util.getMillis() % 1_000_000L) / 1000.0F;
        for (int face = 0; face < 6; face++) {
            for (int i = 0; i < GRID; i++) {
                for (int j = 0; j < GRID; j++) {
                    point(vc, mat, face, i, j, radius, roundness, wobble, alpha, time);
                    point(vc, mat, face, i + 1, j, radius, roundness, wobble, alpha, time);
                    point(vc, mat, face, i + 1, j + 1, radius, roundness, wobble, alpha, time);
                    point(vc, mat, face, i, j + 1, radius, roundness, wobble, alpha, time);
                }
            }
        }
    }

    /** Displacement depends only on the direction, so the six faces stay sealed at their edges. */
    private static void point(VertexConsumer vc, Matrix4f mat, int face, int i, int j, float radius,
                              float roundness, float wobble, int alpha, float time) {
        Vector3f p = position(face, i, j, radius, roundness, wobble, time);
        Vector3f d = direction(face, i, j);

        vc.addVertex(mat, p.x, p.y, p.z).setColor(
                (int) ((d.x * 0.5F + 0.5F) * 255), (int) ((d.y * 0.5F + 0.5F) * 255),
                (int) ((d.z * 0.5F + 0.5F) * 255), alpha);
    }
}
