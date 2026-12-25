package com.fluxite.client;

import com.fluxite.entity.DroneEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Renders a drone as two square pyramids joined base-to-base with a small gap (the laser
 *  fires from that gap), spinning together about the vertical axis. Every face is submitted
 *  in both windings, since RenderType.lightning() is unlit and not reliably single-sided. */
public class DroneRenderer extends EntityRenderer<DroneEntity> {

    private static final ResourceLocation UNUSED_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");

    private static final float PYRAMID_RADIUS = 0.22f;  // half-width of each pyramid's square base
    private static final float PYRAMID_HEIGHT = 0.22f;  // apex-to-base height of each pyramid
    private static final float GAP_HALF = 0.05f;        // half the gap between the two bases
    private static final float ROTATION_DEG_PER_TICK = 4.0f;

    private static final float CUBE_R = 0.15f, CUBE_G = 0.4f, CUBE_B = 0.95f, CUBE_A = 1.0f; // blue

    public DroneRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(DroneEntity entity) {
        return UNUSED_TEXTURE; // required override, unused since render() doesn't draw a textured model
    }

    @Override
    public void render(DroneEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                        MultiBufferSource buffer, int packedLight) {
        float ageInTicks = entity.tickCount + partialTick;

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(ageInTicks * ROTATION_DEG_PER_TICK));
        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();
        // Top pyramid: flat base just above the gap, apex points further up/outward.
        renderPyramid(vc, mat, GAP_HALF, GAP_HALF + PYRAMID_HEIGHT, PYRAMID_RADIUS);
        // Bottom pyramid: flat base just below the gap, apex points further down/outward.
        renderPyramid(vc, mat, -GAP_HALF, -GAP_HALF - PYRAMID_HEIGHT, PYRAMID_RADIUS);
        poseStack.popPose();

        renderBeams(entity, partialTick, poseStack, buffer);

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public boolean shouldRender(DroneEntity entity, net.minecraft.client.renderer.culling.Frustum frustum,
                                double x, double y, double z) {
        return entity.getBeamState() != DroneEntity.BEAM_IDLE || super.shouldRender(entity, frustum, x, y, z);
    }

    /** The Fluxite Construct's hand-laser animation, or its heavy beam for a heavy drone. */
    private void renderBeams(DroneEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource buffer) {
        int state = entity.getBeamState();
        if (state == DroneEntity.BEAM_IDLE) {
            entity.lastBeamEnd = null;
            return;
        }
        entity.lastBeamEnd = endOf(entity, entity.getTargetEntity(), entity.lastBeamEnd, partialTick);
        if (entity.lastBeamEnd == null) return;

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();
        float time = entity.getBeamTime(partialTick);
        float age = entity.tickCount + partialTick;
        float charge = Math.min(1.0F, time / entity.getBeamLength());
        Vec3 self = entity.getPosition(partialTick);

        Vec3 end = entity.lastBeamEnd.subtract(self);
        if (state == DroneEntity.BEAM_CHARGE) {
            if (entity.isHeavy()) {
                Vec3 right = end.cross(new Vec3(0, 1, 0)).normalize();
                LaserBeamFx.bigCharge(vc, mat, Vec3.ZERO, end, right, charge, age);
            } else {
                LaserBeamFx.smallCharge(vc, mat, Vec3.ZERO, charge);
            }
        } else if (entity.isHeavy()) {
            LaserBeamFx.bigFire(vc, mat, Vec3.ZERO, end, time, entity.getBeamLength(), age);
        } else {
            LaserBeamFx.smallFire(vc, mat, Vec3.ZERO, end, time, entity.getBeamLength());
        }
    }

    private static Vec3 endOf(DroneEntity entity, @org.jetbrains.annotations.Nullable Entity target,
                              Vec3 previous, float partialTick) {
        return target == null ? previous
                : target.getPosition(partialTick).add(0, target.getBbHeight() * 0.5, 0);
    }

    /** Square pyramid: base at baseY, apex at apexY (either direction). */
    private void renderPyramid(VertexConsumer vc, Matrix4f mat, float baseY, float apexY, float radius) {
        Vec3 apex = new Vec3(0, apexY, 0);
        Vec3[] base = {
                new Vec3(-radius, baseY, -radius),
                new Vec3(radius, baseY, -radius),
                new Vec3(radius, baseY, radius),
                new Vec3(-radius, baseY, radius)
        };

        // RenderType.lightning() only takes quads, so triangles are submitted as degenerate
        // quads (last vertex repeated); each face goes out in both windings.
        for (int i = 0; i < 4; i++) {
            Vec3 a = base[i];
            Vec3 b = base[(i + 1) % 4];
            addTriBothSides(vc, mat, apex, a, b);
        }

        // Base face (square).
        addQuadBothSides(vc, mat, base[0], base[1], base[2], base[3], CUBE_R, CUBE_G, CUBE_B, CUBE_A);
    }

    /** Submits a triangle as a degenerate quad (last vertex repeated), in BOTH winding
     *  orders, so it's visible from either side regardless of culling. */
    private void addTriBothSides(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, Vec3 c) {
        addVertex(vc, mat, a, CUBE_R, CUBE_G, CUBE_B, CUBE_A);
        addVertex(vc, mat, b, CUBE_R, CUBE_G, CUBE_B, CUBE_A);
        addVertex(vc, mat, c, CUBE_R, CUBE_G, CUBE_B, CUBE_A);
        addVertex(vc, mat, c, CUBE_R, CUBE_G, CUBE_B, CUBE_A);

        addVertex(vc, mat, c, CUBE_R, CUBE_G, CUBE_B, CUBE_A);
        addVertex(vc, mat, b, CUBE_R, CUBE_G, CUBE_B, CUBE_A);
        addVertex(vc, mat, a, CUBE_R, CUBE_G, CUBE_B, CUBE_A);
        addVertex(vc, mat, a, CUBE_R, CUBE_G, CUBE_B, CUBE_A);
    }

    /** Submits a quad in BOTH winding orders, so it's visible from either side
     *  regardless of culling - used for the pyramid bases. */
    private void addQuadBothSides(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                   float r, float g, float bCol, float aCol) {
        addVertex(vc, mat, a, r, g, bCol, aCol);
        addVertex(vc, mat, b, r, g, bCol, aCol);
        addVertex(vc, mat, c, r, g, bCol, aCol);
        addVertex(vc, mat, d, r, g, bCol, aCol);

        addVertex(vc, mat, d, r, g, bCol, aCol);
        addVertex(vc, mat, c, r, g, bCol, aCol);
        addVertex(vc, mat, b, r, g, bCol, aCol);
        addVertex(vc, mat, a, r, g, bCol, aCol);
    }

    private void addVertex(VertexConsumer vc, Matrix4f mat, Vec3 pos, float r, float g, float b, float a) {
        vc.addVertex(mat, (float) pos.x, (float) pos.y, (float) pos.z).setColor(r, g, b, a);
    }
}
