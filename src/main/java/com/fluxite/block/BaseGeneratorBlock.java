package com.fluxite.block;

import com.fluxite.registry.ModDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

public abstract class BaseGeneratorBlock extends BaseEntityBlock {

    protected abstract BooleanProperty getActiveProperty();
    protected abstract BlockEntityType<? extends BaseGeneratorBlockEntity> getBlockEntityType();

    /** True when breaking this generator should pop a single item carrying its slots and FE
     *  instead of spilling the contents on the ground. */
    protected boolean carriesContentsInItem() {
        return false;
    }

    protected BaseGeneratorBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(getActiveProperty(), false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(getActiveProperty());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, getBlockEntityType(), BaseGeneratorBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof MenuProvider provider && player instanceof ServerPlayer serverPlayer) {
                serverPlayer.openMenu(provider, pos);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof BaseGeneratorBlockEntity be && !be.isDropSuppressed()) {
                if (carriesContentsInItem()) {
                    ItemStack drop = new ItemStack(this);
                    drop.set(ModDataComponents.MACHINE_CONTENTS.get(), be.toContents());
                    Block.popResource(level, pos, drop);
                } else {
                    be.dropContents(level, pos);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Creative breaks drop nothing, matching vanilla; the creative pick path supplies the item. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative()
                && level.getBlockEntity(pos) instanceof BaseGeneratorBlockEntity be) {
            be.suppressDrop();
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** Placing a carried generator restores its stored slots and energy. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && carriesContentsInItem()
                && level.getBlockEntity(pos) instanceof BaseGeneratorBlockEntity be) {
            var data = stack.get(ModDataComponents.MACHINE_CONTENTS.get());
            if (data != null) {
                be.loadContents(data);
                be.setChanged();
            }
        }
    }

    /** Creative pick keeps the carried slots and energy on the stack. */
    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        ItemStack stack = super.getCloneItemStack(state, target, level, pos, player);
        if (carriesContentsInItem() && level.getBlockEntity(pos) instanceof BaseGeneratorBlockEntity be) {
            stack.set(ModDataComponents.MACHINE_CONTENTS.get(), be.toContents());
        }
        return stack;
    }
}
