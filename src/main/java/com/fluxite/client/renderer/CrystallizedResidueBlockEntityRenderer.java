package com.fluxite.client.renderer;

import com.fluxite.block.CrystallizedResidueBlockEntity;
import com.fluxite.client.model.CrystallizedResidueModel;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** The residue crystal, drawn full-bright, with a pulsing additive halo and slow light rays. */
public class CrystallizedResidueBlockEntityRenderer extends GeoBlockRenderer<CrystallizedResidueBlockEntity> {
    /** Writes the cluster's depth and no colour. The colour pass that follows then shades only the
     *  nearest surface of each pixel, so the overlapping cubes can't paint over one another. */
    private static final RenderType DEPTH_ONLY = RenderType.create("fluxite_residue_depth",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_SOLID_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(CrystallizedResidueModel.TEXTURE, false, false))
                    .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .createCompositeState(false));

    private boolean depthPass;

    public CrystallizedResidueBlockEntityRenderer() {
        super(new CrystallizedResidueModel());
    }

    @Override
    public RenderType getRenderType(CrystallizedResidueBlockEntity be, ResourceLocation texture,
                                    MultiBufferSource bufferSource, float partialTick) {
        return depthPass ? DEPTH_ONLY : super.getRenderType(be, texture, bufferSource, partialTick);
    }

    @Override
    public AABB getRenderBoundingBox(CrystallizedResidueBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(2.0);
    }

    @Override
    public void render(CrystallizedResidueBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        depthPass = true;
        super.render(be, partialTick, poseStack, bufferSource, RenderSupport.FULL_BRIGHT, packedOverlay);
        depthPass = false;
        super.render(be, partialTick, poseStack, bufferSource, RenderSupport.FULL_BRIGHT, packedOverlay);
        if (be.getLevel() == null) return;

        BlockPos pos = be.getBlockPos();
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition().subtract(pos.getX(), pos.getY(), pos.getZ());
        Vec3 left = new Vec3(camera.getLeftVector());
        Vec3 up = new Vec3(camera.getUpVector());

        // Offset by position so a field of crystals doesn't pulse in lockstep.
        float time = be.getLevel().getGameTime() + partialTick + Math.floorMod(pos.hashCode(), 100);
        float pulse = 0.85F + 0.15F * (float) Math.sin(time * 0.09F);

        Vec3 center = new Vec3(0.5, 0.5, 0.5);
        // The halo sits clear in front of the cluster, so its flat disc never slices through a cube.
        Vec3 toEye = eye.subtract(center);
        Vec3 halo = center.add(toEye.normalize().scale(Math.min(1.1, toEye.length() * 0.6)));

        Matrix4f m = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(GlowDraw.ADDITIVE);
        GlowDraw.disc(vc, m, halo, left, up, 1.5 * pulse, 0.10F, 0.65F, 1.0F, 0.28F * pulse);
        GlowDraw.disc(vc, m, halo, left, up, 0.75 * pulse, 0.45F, 0.95F, 1.0F, 0.14F * pulse);

        for (int i = 0; i < 6; i++) {
            double yaw = time * 0.012 + i * Math.PI / 3;
            double lift = Math.sin(time * 0.02 + i * 1.7) * 0.7 + 0.2;
            Vec3 dir = new Vec3(Math.cos(yaw), lift, Math.sin(yaw)).normalize();
            GlowDraw.streak(vc, m, eye, center, center.add(dir.scale(1.5 * pulse)), 0.09,
                    0.35F, 0.85F, 1.0F, 0.4F, 0.0F);
        }
    }
}
