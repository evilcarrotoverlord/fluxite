package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/** FE-powered auto-crafter: 8 input slots around a centre output, plus a battery slot and
 *  upgrade slots. FACING/RUNNING behave like a furnace's FACING/LIT; crafting logic is in
 *  {@link FluxiteAssemblerBlockEntity}. Textures live in assets/fluxite/textures/block/
 *  as fluxite_assembler_front.png / _front_off.png / _side.png / _top.png. */
public class FluxiteAssemblerBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty RUNNING = BooleanProperty.create("running");

    public static final com.mojang.serialization.MapCodec<FluxiteAssemblerBlock> CODEC = simpleCodec(FluxiteAssemblerBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends FluxiteAssemblerBlock> codec() {
        return CODEC;
    }

    public FluxiteAssemblerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, RUNNING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(RUNNING, false);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluxiteAssemblerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.FLUXITE_ASSEMBLER.get(),
                FluxiteAssemblerBlockEntity::serverTick);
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

    /** No loot table: breaking the assembler pops a SINGLE item carrying its stored slots and FE. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof FluxiteAssemblerBlockEntity be && !be.isDropSuppressed()) {
                ItemStack drop = new ItemStack(ModItems.FLUXITE_ASSEMBLER.get());
                drop.set(ModDataComponents.MACHINE_CONTENTS.get(), be.toContents());
                Block.popResource(level, pos, drop);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Creative breaks drop nothing, matching vanilla; the creative pick path supplies the item. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative()
                && level.getBlockEntity(pos) instanceof FluxiteAssemblerBlockEntity be) {
            be.suppressDrop();
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** Placing a carried assembler restores its stored slots and energy. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FluxiteAssemblerBlockEntity be) {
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
        if (level.getBlockEntity(pos) instanceof FluxiteAssemblerBlockEntity be) {
            stack.set(ModDataComponents.MACHINE_CONTENTS.get(), be.toContents());
        }
        return stack;
    }
}
