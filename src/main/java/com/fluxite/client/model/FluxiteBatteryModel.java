package com.fluxite.client.model;

import com.fluxite.block.BatteryFrameResolver;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import software.bernie.geckolib.animation.AnimationState;

/**
 * Static battery model. The base and charge bar stay visible; the 12 edge bones and 8 corner bones
 * follow the cached frame mask so a run of batteries keeps only the outer cage.
 */
public class FluxiteBatteryModel extends FluxiteBlockGeoModel<FluxiteBatteryBlockEntity> {

	public FluxiteBatteryModel() {
		super("fluxite_battery", "geo/battery.geo.json", CUTOUT);
	}

	@Override
	public void setCustomAnimations(FluxiteBatteryBlockEntity animatable, long instanceId,
									AnimationState<FluxiteBatteryBlockEntity> animationState) {
		super.setCustomAnimations(animatable, instanceId, animationState);

		int edges = animatable.getFrameEdges();
		int corners = animatable.getFrameCorners();
		for (int i = 0; i < BatteryFrameResolver.EDGE_BONES.length; i++) {
			int bit = 1 << i;
			getBone(BatteryFrameResolver.EDGE_BONES[i])
					.ifPresent(bone -> bone.setHidden((edges & bit) == 0));
		}
		for (int i = 0; i < BatteryFrameResolver.CORNER_BONES.length; i++) {
			int bit = 1 << i;
			boolean hide = (corners & bit) == 0;
			String name = BatteryFrameResolver.CORNER_BONES[i];
			getBone(name).ifPresent(bone -> bone.setHidden(hide));
			// Older exports named the bottom south-east corner "corner_south_east"; hide that too
			// so a misnamed bone can never stay visible on every block.
			if (name.equals("corner_bottom_south_east")) {
				getBone("corner_south_east").ifPresent(bone -> bone.setHidden(hide));
			}
		}
		getBone("base").ifPresent(bone -> bone.setHidden(false));
		getBone("charge bar").ifPresent(bone -> bone.setHidden(false));
	}
}
