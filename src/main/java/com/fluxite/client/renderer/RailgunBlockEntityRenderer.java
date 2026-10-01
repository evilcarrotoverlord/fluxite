package com.fluxite.client.renderer;

import com.fluxite.FluxiteMod;
import com.fluxite.client.renderer.UVShiftVertexConsumer;
import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.client.util.GlowRamp;
import com.fluxite.client.model.RailgunModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** GeoBlockRenderer plus the pre-shot charge effect and a widened render bounding box so the
 *  charge arcs aren't culled while the block itself is off-screen. The fired sun-beam no longer
 *  lives here - SunBeamRenderHandler draws it from the AFTER_SKY pass so it keeps rendering even
 *  when this block-entity renderer is frustum-culled (e.g. the railgun behind the player).
 *
 *  The radiator fins (the "fins" bone in railgun.geo.json, parented to the head) redraw as a
 *  translucent full-bright glow pass whose alpha tracks finHeat: +5% per shot, decaying 2% per
 *  second. Both passes are driven off the BE's client-only fields so they follow the beam
 *  packet, not server sync / NBT. */
public class RailgunBlockEntityRenderer extends GeoBlockRenderer<RailgunBlockEntity> {

    private static final float RENDER_BOUNDING_BOX_RADIUS = 64.0F;

    private static final int FULL_BRIGHT = 15728880;
    // The radiator/fin glow artwork now sits 16px below the base art on fluxiteblock.png (64x64 -
    // the old separate railgun_glow.png is gone, so the emissive pass samples the SAME atlas at
    // V + 16/64 = V + 0.25 (geckolib writes normalized 0..1 UVs to the buffer).
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    private static final float GLOW_V_SHIFT = 0.296875f; // 19/64 = glow art sits 16+3 px below on fluxiteblock.png

    private static final String FINS_BONE = "fins";
    private static final String RADIATOR_BONE = "radiator";
    private static final String RADIATOR2_BONE = "radiator2";

    // Hoisted: the glow pass' RenderType is rebuilt once, not per frame per bone.
    private static final RenderType EMISSIVE = RenderType.entityTranslucentEmissive(TEXTURE);

    public RailgunBlockEntityRenderer() {
        super(new RailgunModel());
    }

    @Override
    public AABB getRenderBoundingBox(RailgunBlockEntity blockEntity) {
        return new AABB(blockEntity.getBlockPos()).inflate(RENDER_BOUNDING_BOX_RADIUS);
    }

    @Override
    public void render(RailgunBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        decayHeat(animatable);
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);

        // Charge arcs only; the fired sun-beam is drawn by SunBeamRenderHandler's AFTER_SKY pass
        // so it stays visible when the railgun itself falls outside the camera frustum.
        RailgunFireBeamRenderer.render(animatable, partialTick, poseStack, bufferSource);
    }

    /** Time-based decay of the client-only radiator heat, independent of frame rate
     *  (shared GlowRamp path: never bumped upward here, that happens in the fire packet). */
    private static void decayHeat(RailgunBlockEntity be) {
        Level level = be.getLevel();
        if (level == null) return;
        float now = (float) level.getGameTime();
        be.finHeat = GlowRamp.update(now, false, RailgunBlockEntity.FIN_HEAT_DECAY_PER_SECOND,
                be.finHeat, be.lastHeatDecayTick);
        be.lastHeatDecayTick = now;
    }

    @Override
    public void renderRecursively(PoseStack poseStack, RailgunBlockEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                                  int renderColor) {
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);

        // Glow pass: redraw the fins/radiators full-bright with alpha = finHeat. The normal pass
        // above still draws them, so positive heat reads as a glow layered over the base texture.
        String name = bone.getName();
        if (name.equals(FINS_BONE) || name.equals(RADIATOR_BONE) || name.equals(RADIATOR2_BONE)) {
            float heat = animatable.finHeat;
            if (heat > 0.005F) {
                int heatColor = ((int) (heat * 255.0F) << 24) | 0xFFFFFF;
                VertexConsumer shifted = new UVShiftVertexConsumer(bufferSource.getBuffer(EMISSIVE), 0f, GLOW_V_SHIFT);
                super.renderRecursively(poseStack, animatable, bone, EMISSIVE, bufferSource,
                        shifted, isReRender, partialTick, FULL_BRIGHT, packedOverlay, heatColor);
            }
        }
    }
}
