package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.AssemblerFaceMode;
import com.fluxite.block.FluxiteAssemblerBlock;
import com.fluxite.block.FluxiteAssemblerBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/** The assembler's blockbench model. The geo paints its side config by hiding plate bones:
 *  top/west/east/bottom/south vanish while their matching face is OFF (and their world facing is
 *  rotated by the block's FACING, unlike the old fixed mapping). The vent fan lives in a single
 *  "slots" bone (a ring of grill cubes around its pivot); its rotation is CRAFT-DRIVEN - it
 *  sweeps 0..2pi while a run progresses and winds back via {@link #UNWIND_STEP_PER_FRAME} on
 *  interrupt, exactly mirroring the item ring, so grill and items move as one unit. */
public class AssemblerModel extends DefaultedBlockGeoModel<FluxiteAssemblerBlockEntity> {

    /** Geo plate bones and the MODEL-space face each one sits on (outside normal, expressed in
     *  world-at-rest terms, i.e. as the world face under FACING=NORTH). GeckoLib mirrors X, so the
     *  authoring +X "west" bone renders at world WEST, the authoring -X "east" bone at world EAST.
     *  No "north" plate exists in the current export - the display/window side carries no plate. */
    private static final String[] PLATE_BONES = {"top", "west", "east", "bottom", "south"};
    private static final Direction[] PLATE_MODEL_FACES = {
            Direction.UP, Direction.WEST, Direction.EAST, Direction.DOWN, Direction.SOUTH
    };
    private static final String FAN_BONE = "slots";
    private static final float TWO_PI_F = (float) (Math.PI * 2.0);

    // Hoisted: the texture never changes, so the RenderType is rebuilt once, not per frame.
    private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    public AssemblerModel() {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "assembler"));
    }

    @Override
    public void setCustomAnimations(FluxiteAssemblerBlockEntity animatable, long instanceId,
                                    AnimationState<FluxiteAssemblerBlockEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);

        Direction facing = animatable.getBlockState().hasProperty(FluxiteAssemblerBlock.FACING)
                ? animatable.getBlockState().getValue(FluxiteAssemblerBlock.FACING)
                : Direction.NORTH;
        for (int i = 0; i < PLATE_BONES.length; i++) {
            final int index = i;
            Direction world = modelToWorld(facing, PLATE_MODEL_FACES[index]);
            getBone(PLATE_BONES[i]).ifPresent(bone -> bone.setHidden(
                    animatable.getSideMode(world) == AssemblerFaceMode.OFF));
        }

        // The item ring's eased sweep is updated by FluxiteAssemblerBlockEntityRenderer BEFORE this
        // runs each frame (renderer compute -> super.render -> this reads). Reading the identical
        // value puts the grill cubes on the exact same phase as the orbiting icons: one ring.
        getBone(FAN_BONE).ifPresent(bone -> bone.setRotZ(animatable.clientSweepFrac * TWO_PI_F));
    }

    /** Rotates a model-space horizontal face into its world face for the given FACING, mirroring
     *  {@code FluxiteAssemblerBlockEntityRenderer#rotateBlock}'s yaw (NORTH=0, SOUTH=180, EAST=270,
     *  WEST=90). This is what keeps a plate toggled for a world side actually appearing on that
     *  side of the rotated block. */
    private static Direction modelToWorld(Direction facing, Direction modelFace) {
        if (modelFace.getAxis() == Direction.Axis.Y) return modelFace;
        float deg = switch (facing) {
            case SOUTH -> 180f;
            case EAST -> 270f;
            case WEST -> 90f;
            default -> 0f;
        };
        double rad = Math.toRadians(deg);
        int rx = (int) Math.round(modelFace.getStepX() * Math.cos(rad) + modelFace.getStepZ() * Math.sin(rad));
        int rz = (int) Math.round(-modelFace.getStepX() * Math.sin(rad) + modelFace.getStepZ() * Math.cos(rad));
        return rx == 1 ? Direction.EAST : rx == -1 ? Direction.WEST
                : rz == 1 ? Direction.SOUTH : Direction.NORTH;
    }

    @Override
    public ResourceLocation getModelResource(FluxiteAssemblerBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/assembler.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(FluxiteAssemblerBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(FluxiteAssemblerBlockEntity animatable, ResourceLocation texture) {
        // Translucent keeps the 10x7x1 window pane (bb_main) and the shared fluxiteblock.png glass
        // see-through. Round #25 tried entityCutout to dodge shaderpack z-fighting on the interior,
        // but that turned the window opaque - the user wants it transparent again.
        return RENDER_TYPE;
    }
}