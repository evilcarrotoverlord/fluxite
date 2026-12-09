package com.fluxite.block;

import com.fluxite.data.BatteryData;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

/** The Fluxite Battery: a big GE storage cell with six configurable faces. Base capacity is 10M FE,
 *  extendable with storage-cell upgrades in its GUI. Each face is a port set to DISABLED, NEUTRAL,
 *  PUSH or PULL (the BatteryFaceMode states), and every face is shown as a coloured plate on the
 *  geo model - plates hide when disabled or when nothing energy-related is next to them. Breaking
 *  the block pops a single battery item carrying its contents and energy, but the per-face side
 *  config is NOT carried (faces reset to NEUTRAL so a moved battery never drags its old wiring
 *  with it); the item itself is usable as a chargeable item. Faces are configured in the GUI
 *  opened by right-clicking. */
public class FluxiteBatteryBlock extends BaseEntityBlock {

    /** Body footprint of the geo model: the 12x12x12 main body is inset 2px per side, but the
     *  frame strips + 1.6-size corner cubes reach X/Z -7.6..7.6 and Y 0..16 (block coords
     *  0.4..15.6 X/Z, full height), so the collision box tracks the full rendered extents. */
    public static final VoxelShape SHAPE = Block.box(0.4, 0, 0.4, 15.6, 16, 15.6);

    public static final com.mojang.serialization.MapCodec<FluxiteBatteryBlock> CODEC = simpleCodec(FluxiteBatteryBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends FluxiteBatteryBlock> codec() {
        return CODEC;
    }

    public FluxiteBatteryBlock(Properties properties) {
        super(properties);
    }

    /** True when the neighbour in the given direction can exchange energy with the battery:
     *  another Fluxite cable/energy block, or any block exposing a block-side energy capability
     *  on the facing side. Drives the side-plate visibility. */
    public static boolean canConnect(Level level, BlockPos pos, Direction direction) {
        if (level == null) return false;
        BlockPos neighborPos = pos.relative(direction);
        var neighbor = level.getBlockEntity(neighborPos);
        if (neighbor instanceof FluxiteBatteryBlockEntity) return true;
        if (neighbor instanceof FluxiteCableBlockEntity) return true;
        return level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, direction.getOpposite()) != null;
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
        if (!level.isClientSide && state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof FluxiteBatteryBlockEntity be) {
                ItemStack drop = new ItemStack(ModItems.FLUXITE_BATTERY.get());
                drop.set(ModDataComponents.BATTERY_DATA.get(), be.toData());
                Block.popResource(level, pos, drop);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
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

    /** When a neighbour changes, refresh the side plates (they appear/vanish with connectivity). */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof FluxiteBatteryBlockEntity battery) {
            battery.syncToClients();
        }
    }
}