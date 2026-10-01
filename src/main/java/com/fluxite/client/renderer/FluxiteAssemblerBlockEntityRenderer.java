package com.fluxite.client.renderer;

import com.fluxite.block.FluxiteAssemblerBlock;
import com.fluxite.block.FluxiteAssemblerBlockEntity;
import com.fluxite.client.model.AssemblerModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public class FluxiteAssemblerBlockEntityRenderer extends GeoBlockRenderer<FluxiteAssemblerBlockEntity> {

    private static final int FULL_BRIGHT = 15728880;

    // Baked model-space positions for each slot's front face center.
    // Derived from assembler.geo.json: baked_x = -(authoring_cx)/16, baked_y = authoring_cy/16.
    private static final float[][] SLOT_POSITIONS = {
            { 0.0f,     0.75f   },  // slot 0: authoring center (0, 12)
            {-0.125f,   0.6875f},  // slot 1: authoring center (2, 11)
            {-0.1875f,  0.5625f},  // slot 2: authoring center (3, 9)
            {-0.125f,   0.4375f},  // slot 3: authoring center (2, 7)
            { 0.0f,     0.375f },  // slot 4: authoring center (0, 6)
            { 0.125f,   0.4375f},  // slot 5: authoring center (-2, 7)
            { 0.1875f,  0.5625f},  // slot 6: authoring center (-3, 9)
            { 0.125f,   0.6875f},  // slot 7: authoring center (-2, 11)
            { 0.0f,     0.5625f},  // result: authoring center (0, 9)
    };

    private static final float ITEM_Z_OFFSET = -0.035f;
    // 45% of the previous 0.28 - icons ride the fan much smaller, so they don't dwarf the cubes.
    private static final float ICON_SCALE = 0.126f;
    private static final float TWO_PI = (float) (Math.PI * 2.0);
    // Max sweep fraction the ring can unwind per frame when a craft is interrupted.
    private static final float UNWIND_STEP_PER_FRAME = 0.05f;

    // Baked model-space position of the slots bone pivot (authoring [0, 9, 0.5] / 16).
    // The input cubes orbit this point; icons must follow the same orbit.
    private static final float SPIN_PIVOT_X = 0.0f;
    private static final float SPIN_PIVOT_Y = 9.0f / 16.0f;

    private static final String FAN_BONE = "slots";

    public FluxiteAssemblerBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new AssemblerModel());
    }

    // Furnace-style: model -Z (display face) should point along FACING.
    // GeckoLib default: NORTH=180, SOUTH=90, EAST=0, WEST=270.
    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case NORTH -> 0f;
            case SOUTH -> 180f;
            case EAST  -> 270f;
            case WEST  -> 90f;
            default    -> 0f;
        }));
    }

    /** Advances the ring's eased sweep toward the craft-progress curve: 0 (rest) at idle, one full
     *  2-pi orbit over a run that is slow at both ends and fastest mid-craft (the sin(p) velocity
     *  of 1-cos(pi*p)), landing exactly back at the initial position on completion. An interrupted
     *  run winds back by {@link #UNWIND_STEP_PER_FRAME} instead of snapping. The same fraction is
     *  what the model reads for the grill's rotZ this frame, keeping icons and cubes in lockstep. */
    private static void updateSweep(FluxiteAssemblerBlockEntity animatable) {
        float progress = animatable.getRequiredTicks() > 0
                ? (float) animatable.getProgress() / animatable.getRequiredTicks() : 0f;
        float targetSweep = progress > 0f ? (float) ((1.0 - Math.cos(Math.PI * progress)) / 2.0) : 0f;
        float swept = animatable.clientSweepFrac;
        swept = targetSweep >= swept
                ? targetSweep
                : Math.max(targetSweep, swept - UNWIND_STEP_PER_FRAME);
        animatable.clientSweepFrac = swept;
    }

    @Override
    public void render(FluxiteAssemblerBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (animatable.getLevel() != null) {
            updateSweep(animatable);
        }
        // super.render -> AssemblerModel.setCustomAnimations reads clientSweepFrac (set above) so
        // the grill cubes share the exact phase the icons orbit below.
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);

        if (animatable.getLevel() == null) return;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        rotateBlock(animatable.getBlockState().getValue(FluxiteAssemblerBlock.FACING), poseStack);

        var itemHandler = animatable.getItemHandler();
        float spinRad = animatable.clientSweepFrac * TWO_PI;

        for (int i = 0; i < SLOT_POSITIONS.length; i++) {
            var stack = itemHandler.getStackInSlot(i);
            if (stack.isEmpty()) continue;

            float bx = SLOT_POSITIONS[i][0];
            float by = SLOT_POSITIONS[i][1];

            // Orbit the base position around the slots pivot by the sweep angle; the icon quad
            // itself is drawn with no spin of its own, which counter-rotates the sweep so the
            // item sprite always stays upright while its slot circles the window.
            float cos = (float) Math.cos(spinRad);
            float sin = (float) Math.sin(spinRad);
            float dx = bx - SPIN_PIVOT_X;
            float dy = by - SPIN_PIVOT_Y;
            float ox = SPIN_PIVOT_X + dx * cos - dy * sin;
            float oy = SPIN_PIVOT_Y + dx * sin + dy * cos;

            poseStack.pushPose();
            poseStack.translate(ox, oy, ITEM_Z_OFFSET);
            poseStack.mulPose(Axis.YP.rotationDegrees(180f));
            poseStack.scale(ICON_SCALE, ICON_SCALE, ICON_SCALE);

            Minecraft.getInstance().getItemRenderer().renderStatic(
                    stack, ItemDisplayContext.FIXED, FULL_BRIGHT, packedOverlay,
                    poseStack, bufferSource, animatable.getLevel(), 0);

            poseStack.popPose();
        }

        poseStack.popPose();
    }

    /** Keeps every grill cube of the "slots" bone upright while the bone's rotZ spins the fan
     *  (same phase the item icons orbit, both driven by clientSweepFrac). The pose stack is already
     *  past the bone's pivot translate + rotation here, so translating each cube onto its own baked
     *  bbox centre, applying -rotZ, and translating back exactly cancels the bone's spin for that
     *  cube while its centre still rides the ring - the cube orbits the window without tumbling.
     *  All other bones pass through to the normal renderer. */
    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                  int packedLight, int packedOverlay, int renderColor) {
        if (!bone.getName().equals(FAN_BONE)) {
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, renderColor);
            return;
        }
        float counterRot = -bone.getRotZ();
        for (GeoCube cube : bone.getCubes()) {
            poseStack.pushPose();
            Vec3 centre = cubeCentre(cube);
            poseStack.translate(centre.x(), centre.y(), centre.z());
            poseStack.mulPose(Axis.ZP.rotation(counterRot));
            poseStack.translate(-centre.x(), -centre.y(), -centre.z());
            renderCube(poseStack, cube, buffer, packedLight, packedOverlay, renderColor);
            poseStack.popPose();
        }
    }

    /** Bakes the cube's bbox centre from its 6 quads' vertex positions - the same unit space (block
     *  units, X already mirrored) the pose stack is in at renderCubesOfBone time. Pixels in the geo
     *  are already divided by 16 and x-negated when GeoVertex is built, so no further scaling. */
    private static Vec3 cubeCentre(GeoCube cube) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (GeoQuad quad : cube.quads()) {
            if (quad == null) continue;
            for (GeoVertex vertex : quad.vertices()) {
                double x = vertex.position().x();
                double y = vertex.position().y();
                double z = vertex.position().z();
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
            }
        }
        return new Vec3((minX + maxX) / 2.0, (minY + maxY) / 2.0, (minZ + maxZ) / 2.0);
    }
}
