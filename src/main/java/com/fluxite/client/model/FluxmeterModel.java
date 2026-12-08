package com.fluxite.client.model;

import com.fluxite.block.FluxmeterBlockEntity;
import com.fluxite.block.FluxmeterFaceMode;
import net.minecraft.core.Direction;
import software.bernie.geckolib.animation.AnimationState;

/** The meter faces the block's FACING direction. Each port exists twice in the geo: the base bone
 *  paints INPUT and "&lt;name&gt;_out" paints OUTPUT. Only the bone matching the configured mode for the
 *  corresponding WORLD face is visible, so the model rotates with the block state. */
public class FluxmeterModel extends FluxiteBlockGeoModel<FluxmeterBlockEntity> {

	private static final String[] SIDE_BONES = {"top", "west", "east", "bottom", "south"};
	private static final String[] SIDE_OUT_BONES = {"top_out", "west_out", "east_out", "bottom_out", "south_out"};
	private static final Direction[] SIDE_FACES = {
			Direction.UP, Direction.WEST, Direction.EAST, Direction.DOWN, Direction.SOUTH
	};

	public FluxmeterModel() {
		// The shell/core pixels have partial alpha, so cutout would render them opaque.
		super("fluxmeter", "geo/fluxmeter.geo.json", TRANSLUCENT);
	}

	@Override
	public void setCustomAnimations(FluxmeterBlockEntity animatable, long instanceId,
	                                AnimationState<FluxmeterBlockEntity> animationState) {
		super.setCustomAnimations(animatable, instanceId, animationState);
		Direction facing = animatable.getFront();
		for (int i = 0; i < SIDE_BONES.length; i++) {
			Direction world = modelToWorld(facing, SIDE_FACES[i]);
			FluxmeterFaceMode mode = animatable.getFaceMode(world);
			boolean input = mode == FluxmeterFaceMode.INPUT;
			boolean output = mode == FluxmeterFaceMode.OUTPUT;
			getBone(SIDE_BONES[i]).ifPresent(bone -> bone.setHidden(!input));
			getBone(SIDE_OUT_BONES[i]).ifPresent(bone -> bone.setHidden(!output));
		}
	}

	/** Mirrors AssemblerModel/renderer yaw: maps a model-space horizontal face to the world face
	 *  when the block is placed with the given FACING. */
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
}
