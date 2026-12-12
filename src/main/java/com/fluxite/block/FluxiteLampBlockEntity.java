package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Lamp render entity. Holds an optional client-synced colour override used by the CC peripheral;
 *  the block itself (and therefore its drops) always stays the colour it was placed as. */
public class FluxiteLampBlockEntity extends BlockEntity implements GeoBlockEntity {
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	@Nullable private DyeColor colorOverride;

	public FluxiteLampBlockEntity(BlockPos pos, BlockState blockState) {
		super(com.fluxite.registry.ModBlockEntities.FLUXITE_LAMP_BE.get(), pos, blockState);
	}

	public DyeColor getBlockColor() {
		return getBlockState().getBlock() instanceof FluxiteLampBlock lamp ? lamp.getDyeColor() : DyeColor.WHITE;
	}

	public DyeColor getDisplayColor() {
		return colorOverride != null ? colorOverride : getBlockColor();
	}

	@Nullable
	public DyeColor getColorOverride() {
		return colorOverride;
	}

	public void setColorOverride(@Nullable DyeColor color) {
		if (colorOverride == color) return;
		colorOverride = color;
		setChanged();
		BlockEntitySync.syncToClients(this);
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (colorOverride != null) {
			tag.putString("Color", colorOverride.getName());
		}
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		colorOverride = tag.contains("Color") ? DyeColor.byName(tag.getString("Color"), null) : null;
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

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}
}
