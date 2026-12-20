package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerLevel;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

public class DysonTerminalBlockEntity extends BlockEntity implements GeoBlockEntity {
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	/** Owner bound at placement / first open. */
	public UUID owner = null;
	/** When false, only the owner can open the menu. */
	public boolean publicAccess = false;
	/** Off by default; when on, the sun hologram is drawn above the block. */
	public boolean hologram = false;

	// Selected targets (owner-scoped), one per kind.
	public int sailTargetFace = -1;
	public int sailTargetPixel = -1;
	public int frameTargetFace = -1;
	public int frameTargetPixel = -1;
	public int laserTargetFace = -1;
	public int laserTargetPixel = -1;

	public DysonTerminalBlockEntity(BlockPos pos, BlockState blockState) {
		super(ModBlockEntities.DYSON_TERMINAL_BE.get(), pos, blockState);
	}

	public boolean hasSailTarget() { return sailTargetFace >= 0 && sailTargetPixel >= 0; }
	public boolean hasFrameTarget() { return frameTargetFace >= 0 && frameTargetPixel >= 0; }
	public boolean hasLaserTarget() { return laserTargetFace >= 0 && laserTargetPixel >= 0; }

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (owner != null) tag.putUUID("Owner", owner);
		tag.putBoolean("PublicAccess", publicAccess);
		tag.putBoolean("Hologram", hologram);
		tag.putInt("SailTargetFace", sailTargetFace);
		tag.putInt("SailTargetPixel", sailTargetPixel);
		tag.putInt("FrameTargetFace", frameTargetFace);
		tag.putInt("FrameTargetPixel", frameTargetPixel);
		tag.putInt("LaserTargetFace", laserTargetFace);
		tag.putInt("LaserTargetPixel", laserTargetPixel);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
		publicAccess = tag.getBoolean("PublicAccess");
		hologram = tag.getBoolean("Hologram");
		sailTargetFace = tag.contains("SailTargetFace") ? tag.getInt("SailTargetFace") : -1;
		sailTargetPixel = tag.contains("SailTargetPixel") ? tag.getInt("SailTargetPixel") : -1;
		frameTargetFace = tag.contains("FrameTargetFace") ? tag.getInt("FrameTargetFace") : -1;
		frameTargetPixel = tag.contains("FrameTargetPixel") ? tag.getInt("FrameTargetPixel") : -1;
		laserTargetFace = tag.contains("LaserTargetFace") ? tag.getInt("LaserTargetFace") : -1;
		laserTargetPixel = tag.contains("LaserTargetPixel") ? tag.getInt("LaserTargetPixel") : -1;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		saveAdditional(tag, registries);
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
		loadAdditional(tag, registries);
	}

	public void syncToClients() {
		if (level instanceof ServerLevel serverLevel) {
			serverLevel.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
		}
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}
}
