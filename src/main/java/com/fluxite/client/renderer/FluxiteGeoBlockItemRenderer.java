package com.fluxite.client.renderer;

import com.fluxite.item.FluxiteGeoBlockItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.cache.object.GeoBone;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.util.RenderUtil;

/** Applies the exact vanilla "block/block" display transforms (isometric GUI angle, hand and
 *  ground scales) to geo block items, so they sit in inventory, item frames and hands exactly
 *  like normal blocks. The model's true AABB is computed from the baked geometry (bone + cube
 *  pivot transforms, same math GeckoLib uses to draw it) and mapped into the block cell, so the
 *  item is always centered on its slot and scaled proportionally regardless of where the model
 *  I authored its origin.
 *
 *  This ONE class handles every {@code FluxiteGeoBlockItem} in the mod - no per-item code here.
 *  Per-item finetuning (if any) is declared on the item itself (see
 *  {@link FluxiteGeoBlockItem#getDisplayBounds()} / {@link FluxiteGeoBlockItem#getDisplayScaleBoost()}):
 *  pass null + 1.0f (the default constructor) and the renderer behaves exactly like the fluxite
 *  lamp - pure auto-fit. */
public class FluxiteGeoBlockItemRenderer extends GeoItemRenderer<FluxiteGeoBlockItem> {

    // Translations are authored in the vanilla block/block item-JSON convention (units of
    // 1/16 block). They are fed into a block-unit poseStack here, so divide by 16; otherwise
    // the item floats ~3 blocks above the ground / far in front of the player.
    private static final ItemTransform GUI = new ItemTransform(
            new Vector3f(30f, 225f, 0f), new Vector3f(), new Vector3f(0.625f, 0.625f, 0.625f));
    private static final ItemTransform GROUND = new ItemTransform(
            new Vector3f(), new Vector3f(0f, 3f / 16f, 0f), new Vector3f(0.25f, 0.25f, 0.25f));
    private static final ItemTransform FIXED = new ItemTransform(
            new Vector3f(), new Vector3f(), new Vector3f(0.5f, 0.5f, 0.5f));
    private static final ItemTransform THIRD_PERSON = new ItemTransform(
            new Vector3f(75f, 45f, 0f), new Vector3f(0f, 2.5f / 16f, 0f), new Vector3f(0.375f, 0.375f, 0.375f));
    private static final ItemTransform FIRST_PERSON = new ItemTransform(
            new Vector3f(0f, 45f, 0f), new Vector3f(), new Vector3f(0.4f, 0.4f, 0.4f));

    private static final float[] DEFAULT_BOUNDS = {0f, 0f, 0f, 1f, 1f, 1f};

    private final FluxiteGeoBlockItem item;
    /** Static bone pose for this item (see HeldItemPose) - the single source of truth for what it shows. */
    private final HeldItemPose pose;
    private float[] bounds;
    private static boolean BOUNDS_REPORTED;

    public FluxiteGeoBlockItemRenderer(FluxiteGeoBlockItem item) {
        super(new com.fluxite.client.model.FluxiteItemGeoModel<>(
                item.getModelResource(), item.getTextureResource(), item.getAnimationResource()));
        this.item = item;
        this.pose = HeldItemPose.forItem(item);
    }

    @Override
    public void renderByItem(ItemStack itemStack, ItemDisplayContext displayContext, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        // GeckoLib shares one baked model between this renderer and the block entity renderers.
        // Force the static item pose for the duration of this draw, then hand the bones back.
        BakedGeoModel model = null;
        try {
            model = getGeoModel().getBakedModel(getGeoModel().getModelResource(this.item, this));
        } catch (Exception ignored) {
            // model not loaded yet: draw as-is, super will cope
        }
        if (model != null) {
            this.pose.apply(model);
        }
        try {
            this.renderPosed(itemStack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
        } finally {
            this.pose.restore();
        }
    }

    private void renderPosed(ItemStack itemStack, ItemDisplayContext displayContext, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float[] b = this.bounds();
        float extent = Math.max(b[3] - b[0], Math.max(b[4] - b[1], b[5] - b[2]));
        float scale = extent > 1e-6f ? 1f / extent : 1f;
        float boost = this.item.getDisplayScaleBoost();

        poseStack.pushPose();
        // The game already moved the cell by -0.5,-0.5,-0.5 before calling us; undo that first so
        // the composition below can restore the vanilla block order (ItemTransform, then recenter).
        poseStack.translate(0.5f, 0.5f, 0.5f);
        // Per-item model-space offset, applied BEFORE the display transform so it moves on the
        // model's own axes. Empirically, in a FIXED view (item frame) +Z is AWAY from the viewer
        // (into the frame) - so a negative Z nudges the item toward the viewer/"front". The same
        // -Z also shifts the item along the FIRST_PERSON right-hand axis; check in-game whether
        // that lands it toward your right. Units are cell blocks; ~0.1 is a ~1px nudge.
        float[] offset = this.item.getDisplayOffset();
        if (offset != null) {
            poseStack.translate(offset[0], offset[1], offset[2]);
        }
        switch (displayContext) {
            case GUI -> GUI.apply(false, poseStack);
            case GROUND -> GROUND.apply(false, poseStack);
            case FIXED -> FIXED.apply(false, poseStack);
            case THIRD_PERSON_RIGHT_HAND -> THIRD_PERSON.apply(false, poseStack);
            case THIRD_PERSON_LEFT_HAND -> THIRD_PERSON.apply(true, poseStack);
            case FIRST_PERSON_RIGHT_HAND -> FIRST_PERSON.apply(false, poseStack);
            case FIRST_PERSON_LEFT_HAND -> FIRST_PERSON.apply(true, poseStack);
            default -> {}
        }
        poseStack.translate(-0.5f, -0.5f, -0.5f);
        // Map the model's AABB into the block cell (uniform scale). fitScale keeps the box's
        // centre on the cell centre so a per-item boost enlarges without shifting it off-center.
        float fitScale = scale * boost;
        poseStack.scale(fitScale, fitScale, fitScale);
        poseStack.translate(
                0.5f / fitScale - (b[0] + b[3]) * 0.5f,
                0.5f / fitScale - (b[1] + b[4]) * 0.5f,
                0.5f / fitScale - (b[2] + b[5]) * 0.5f);
        // GeckoLib injects translate(0.5, 0.51, 0.5) in its own preRender; cancel it so the model
        // does not get pushed out of the cell.
        poseStack.translate(-0.5f, -0.51f, -0.5f);
        super.renderByItem(itemStack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
    }

    @Override
    public void renderRecursively(PoseStack poseStack, FluxiteGeoBlockItem animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource,
                                  com.mojang.blaze3d.vertex.VertexConsumer buffer, boolean isReRender,
                                  float partialTick, int packedLight, int packedOverlay, int renderColor) {
        if (this.pose.isHidden(bone.getName())) {
            return;
        }
        float dy = this.pose.offsetY(bone.getName());
        if (dy != 0f) {
            poseStack.pushPose();
            poseStack.translate(0f, dy, 0f);
            this.drawBone(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender,
                    partialTick, packedLight, packedOverlay, renderColor);
            poseStack.popPose();
            return;
        }
        this.drawBone(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, renderColor);
    }

    private void drawBone(PoseStack poseStack, FluxiteGeoBlockItem animatable, GeoBone bone,
                          RenderType renderType, MultiBufferSource bufferSource,
                          com.mojang.blaze3d.vertex.VertexConsumer buffer, boolean isReRender,
                          float partialTick, int packedLight, int packedOverlay, int renderColor) {
        if (this.item.getBlock() instanceof com.fluxite.block.FluxiteOreBlock) {
            switch (bone.getName()) {
                case "stone" -> {
                    RenderType shell = OreRenderTypes.shell(this.item.getBlock());
                    super.renderRecursively(poseStack, animatable, bone, shell, bufferSource,
                            bufferSource.getBuffer(shell), isReRender, partialTick, packedLight, packedOverlay, renderColor);
                    return;
                }
                case "ore" -> {
                    super.renderRecursively(poseStack, animatable, bone, OreRenderTypes.ORE, bufferSource,
                            bufferSource.getBuffer(OreRenderTypes.ORE), isReRender, partialTick, RenderSupport.FULL_BRIGHT,
                            packedOverlay, renderColor);
                    return;
                }
            }
        }
        // Blocks with glass bones: solid insides and see-through glass, as in the world. One translucent batch for
        // both would sort the glass in among the inner faces and hide some of them.
        var block = this.item.getBlock();
        if (block instanceof com.fluxite.block.FluxiteFurnaceBlock
                || block instanceof com.fluxite.block.TransformerBlock
                || block instanceof com.fluxite.block.RailgunBlock
                || block instanceof com.fluxite.block.SynapticCapacitorBlock) {
            renderType = bone.getName().toLowerCase(java.util.Locale.ROOT).startsWith("glass")
                    ? GlassRenderType.ATLAS_GLASS
                    : RenderType.entityCutoutNoCull(this.item.getTextureResource());
            buffer = bufferSource.getBuffer(renderType);
        }
        renderColor = this.pose.colorFor(bone.getName(), renderColor);
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);
    }

    /** min/max of the model's rendered geometry in model space (block units), computed once from the
     *  baked model using the same bone/cube transforms GeckoLib applies when drawing it - unless the
     *  item declares a manual display AABB (see FluxiteGeoBlockItem.getDisplayBounds()). */
    private float[] bounds() {
        if (this.bounds == null) {
            float[] override = this.item.getDisplayBounds();
            this.bounds = override != null ? override : computeBounds();
            if (!BOUNDS_REPORTED && this.item.getModelResource().getPath().equals("geo/railgun.geo.json")) {
                BOUNDS_REPORTED = true;
                float extent = Math.max(bounds[3] - bounds[0], Math.max(bounds[4] - bounds[1], bounds[5] - bounds[2]));
                System.out.println("[Fluxite:BOUNDS] railgun fit bounds={"
                        + bounds[0] + "," + bounds[1] + "," + bounds[2] + "," + bounds[3] + "," + bounds[4] + "," + bounds[5]
                        + "} extent=" + extent);
            }
        }
        return this.bounds;
    }

    private float[] computeBounds() {
        final BakedGeoModel model;
        try {
            model = getGeoModel().getBakedModel(getGeoModel().getModelResource(this.item, this));
        } catch (Exception e) {
            return DEFAULT_BOUNDS;
        }
        double[] acc = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        PoseStack scratch = new PoseStack();
        for (GeoBone bone : model.topLevelBones()) {
            this.walkBone(scratch, bone, acc);
        }
        if (acc[0] == Double.POSITIVE_INFINITY) {
            return DEFAULT_BOUNDS;
        }
        return new float[]{(float) acc[0], (float) acc[1], (float) acc[2], (float) acc[3], (float) acc[4], (float) acc[5]};
    }

    private void walkBone(PoseStack poseStack, GeoBone bone, double[] acc) {
        if (bone.isHidden()) { // hidden by the item pose (bounds are computed with it applied)
            return;
        }
        poseStack.pushPose();
        RenderUtil.prepMatrixForBone(poseStack, bone);
        for (GeoCube cube : bone.getCubes()) {
            poseStack.pushPose();
            RenderUtil.translateToPivotPoint(poseStack, cube);
            RenderUtil.rotateMatrixAroundCube(poseStack, cube);
            RenderUtil.translateAwayFromPivotPoint(poseStack, cube);
            Matrix4f matrix = new Matrix4f(poseStack.last().pose());
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) {
                    continue;
                }
                for (GeoVertex vertex : quad.vertices()) {
                    Vector4f p = new Vector4f(vertex.position().x(), vertex.position().y(), vertex.position().z(), 1f);
                    matrix.transform(p);
                    acc[0] = Math.min(acc[0], p.x());
                    acc[1] = Math.min(acc[1], p.y());
                    acc[2] = Math.min(acc[2], p.z());
                    acc[3] = Math.max(acc[3], p.x());
                    acc[4] = Math.max(acc[4], p.y());
                    acc[5] = Math.max(acc[5], p.z());
                }
            }
            poseStack.popPose();
        }
        for (GeoBone child : bone.getChildBones()) {
            this.walkBone(poseStack, child, acc);
        }
        poseStack.popPose();
    }
}