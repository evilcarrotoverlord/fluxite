package com.fluxite.block;

import com.fluxite.data.BatteryData;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The Fluxite Battery: a 10M FE storage cell with six configurable energy faces. Storage-cell
 *  upgrades extend its capacity. Adjacent batteries share one modular frame: interior edge and
 *  corner bones hide, so a run of blocks reads as a single cuboid cage. Breaking the block pops
 *  a single battery item carrying its contents and energy, but the per-face side config is NOT
 *  carried (faces reset to NEUTRAL so a moved battery never drags its old wiring with it); the
 *  item itself is usable as a chargeable item. Faces are configured in the GUI opened by
 *  right-clicking. */
public class FluxiteBatteryBlock extends BaseEntityBlock {

	/** The modular model overhangs a full block by up to 2px, so collision stays a clean full cube. */
	public static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 16, 16);

    public static final com.mojang.serialization.MapCodec<FluxiteBatteryBlock> CODEC = simpleCodec(FluxiteBatteryBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends FluxiteBatteryBlock> codec() {
        return CODEC;
    }

    public FluxiteBatteryBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluxiteBatteryBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.FLUXITE_BATTERY.get(),
                FluxiteBatteryBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof MenuProvider provider
                    && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                // Flavor byte 0 = block-backed menu; the player could also be holding a battery item
                // (flavor 1 = hand). BatteryMenu.fromNetwork reads this first byte.
                serverPlayer.openMenu(provider, buf -> {
                    buf.writeByte(0);
                    buf.writeBlockPos(pos);
                });
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** No loot table: breaking the battery pops a SINGLE battery item carrying its contents and
     *  energy (energy, the storage-cell upgrade and charge-slot contents) as a BatteryData
     *  component; the per-face side config is deliberately left out so it resets to NEUTRAL. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof FluxiteBatteryBlockEntity be) {
                ItemStack drop = new ItemStack(ModItems.FLUXITE_BATTERY.get());
                drop.set(ModDataComponents.BATTERY_DATA.get(), be.toData());
                Block.popResource(level, pos, drop);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
		BatteryFrameResolver.refreshSelfAndNeighbors(level, pos);
    }

    /** Placing a battery item restores its carried contents (energy, slots, faces). */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FluxiteBatteryBlockEntity be) {
            BatteryData data = stack.get(ModDataComponents.BATTERY_DATA.get());
            if (data != null) {
                be.loadFromData(data);
                be.setChanged();
            }
			BatteryFrameResolver.refreshSelfAndNeighbors(level, pos);
        }
    }

    /** Creative pick keeps the carried contents on the stack. */
    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        ItemStack stack = super.getCloneItemStack(state, target, level, pos, player);
        if (level.getBlockEntity(pos) instanceof FluxiteBatteryBlockEntity be) {
            stack.set(ModDataComponents.BATTERY_DATA.get(), be.toData());
        }
        return stack;
    }

    /** When a neighbour changes, refresh this battery and the six around it so shared frame seams
     *  appear or disappear without changing any block state. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
		BatteryFrameResolver.refreshSelfAndNeighbors(level, pos);
    }
}