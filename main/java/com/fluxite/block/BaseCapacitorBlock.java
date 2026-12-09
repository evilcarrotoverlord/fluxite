package com.fluxite.block;

import com.fluxite.item.StorageUpgradeItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class BaseCapacitorBlock extends Block implements EntityBlock {
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 4, 4, 16, 12, 12),
            Block.box(4, 0, 4, 12, 16, 12),
            Block.box(4, 4, 0, 12, 12, 16));

    public BaseCapacitorBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (this instanceof SynapticCapacitorBlock) {
            return ((SynapticCapacitorBlock) this).getGlassShape();
        }
        if (this instanceof InfusedCapacitorBlock) {
            return ((InfusedCapacitorBlock) this).getMainShape();
        }
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BaseCapacitorBlockEntity(pos, state);
    }

    /** Renders via CapacitorModel (geo/capacitor.geo.json); the cube_all block model is only
     *  kept for the inventory/hand icon. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    /** Right-clicking with a Storage Upgrade swaps it into the single upgrade slot, handing
     *  back whatever was there before. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.getItem() instanceof StorageUpgradeItem && level.getBlockEntity(pos) instanceof BaseCapacitorBlockEntity capacitor) {
            if (!level.isClientSide()) {
                ItemStack existing = capacitor.upgradeHandler.getStackInSlot(0);
                capacitor.upgradeHandler.setStackInSlot(0, stack.copy());
                player.setItemInHand(hand, existing);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Right-clicking with an empty hand takes the installed upgrade back out. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof BaseCapacitorBlockEntity capacitor) {
            ItemStack existing = capacitor.upgradeHandler.getStackInSlot(0);
            if (!existing.isEmpty()) {
                capacitor.upgradeHandler.setStackInSlot(0, ItemStack.EMPTY);
                if (!player.getInventory().add(existing)) {
                    player.drop(existing, false);
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }
}
