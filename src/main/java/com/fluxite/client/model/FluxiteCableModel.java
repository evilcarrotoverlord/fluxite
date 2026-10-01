package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.CableFaceMode;
import com.fluxite.block.FluxiteCableBlock;
import com.fluxite.block.FluxiteCableBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/** Cable model (geo/cable.geo.json). Each strut is a pair of bones: the physical arm ("bottom",
 *  "top", "north", "south", "east", "west") and its bright indicator collar ("main5", "main4",
 *  "main2", "main", "main6", "main3"). The bone names map straight onto Minecraft directions:
 *  geckolib renders the block entity's X axis mirrored, so the geo's "east" bone (authored at
 *  x=-8..-2) shows up on the +X/east side. An arm (and its collar, a child bone) hides when
 *  nothing can exchange energy in that direction. The centre bones ("middle", "main7") stay
 *  visible always. The "hitboxes" bone (a Blockbench-generated group of transparent proxy
 *  cubes added around the block) is a collision-model artifact and is always hidden. */
public class FluxiteCableModel extends DefaultedBlockGeoModel<FluxiteCableBlockEntity> {

    /** Direction -> arm bone name (direct mapping, see class javadoc). */
    private static final String[] ARM_BONES = {
            "top", "bottom", "north", "south", "east", "west"
    };
    /** Direction -> collar bone name, matching ARM_BONES ordering. */
    private static final String[] COLLAR_BONES = {
            "main4", "main5", "main2", "main", "main6", "main3"
    };
    private static final Direction[] DIRECTIONS = {
            Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    // Hoisted: the texture never changes, so the RenderType is rebuilt once instead of once per
    // frame per cable. Translucent instead of geckolib's default entityCutoutNoCull so the
    // glass/middle texels of fluxiteblock.png render see-through like the generator/battery models.
    private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    public FluxiteCableModel() {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "fluxite_cable"));
    }

    @Override
    public ResourceLocation getModelResource(FluxiteCableBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/cable.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(FluxiteCableBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(FluxiteCableBlockEntity animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }

    @Override
    public void setCustomAnimations(FluxiteCableBlockEntity animatable, long instanceId, AnimationState<FluxiteCableBlockEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);

        // Blockbench collision proxies - hide the whole group so the cable keeps its look.
        getBone("hitboxes").ifPresent(bone -> bone.setHidden(true));

        var level = animatable.getLevel();
        var blockPos = animatable.getBlockPos();
        for (int i = 0; i < DIRECTIONS.length; i++) {
            Direction direction = DIRECTIONS[i];
            boolean connected = FluxiteCableBlock.canConnect(level, blockPos, direction);
            // A NONE face is a hard cut: hide the WHOLE segment (arm bone + collar) even if
            // something connectable sits next to it, so it can never connect or be seen.
            boolean cut = animatable.getFace(direction) == CableFaceMode.NONE;

            // Arm shows whenever another cable or an energy-capable machine is adjacent (and the
            // face isn't cut), so the cable auto-connects visually to anything that can exchange power.
            boolean showArm = connected && !cut;
            getBone(ARM_BONES[i]).ifPresent(bone -> bone.setHidden(!showArm));
            // Collar hides when the face has nothing to connect to (or is cut); a configured port is
            // dyed blue (OUTPUT/PUSH) or red (INPUT/PULL) by the renderer, which reads the face mode.
            getBone(COLLAR_BONES[i]).ifPresent(bone -> bone.setHidden(!showArm));
        }
    }
}