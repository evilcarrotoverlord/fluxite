package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

public class CollectorExtenderBlockEntity extends BlockEntity implements GeoBlockEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private BlockPos linkedReceiver = null;

    public CollectorExtenderBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.EXTENDER_BE.get(), pos, blockState);
    }

    public BlockPos getLinkedReceiver() {
        return linkedReceiver;
    }

    public void setLinkedReceiver(BlockPos pos) {
        this.linkedReceiver = pos;
        setChanged();
    }

    public boolean isLinked() {
        return linkedReceiver != null;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (linkedReceiver != null) {
            tag.putLong("LinkedReceiver", linkedReceiver.asLong());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("LinkedReceiver")) {
            linkedReceiver = BlockPos.of(tag.getLong("LinkedReceiver"));
        }
    }
}
