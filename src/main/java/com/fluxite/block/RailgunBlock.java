package com.fluxite.block;

import com.fluxite.menu.RailgunMenu;
import com.fluxite.network.ServerPayloadHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class RailgunBlock extends Block implements EntityBlock {
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 0, 0, 16, 5, 16),
            Block.box(0, 5, 4, 16, 12, 12),
            Block.box(4, 5, 0, 12, 12, 16),
            Block.box(0.5, 6, 0.5, 15.5, 7, 15.5),
            Block.box(1, 8, 1, 15, 9, 15),
            Block.box(1.5, 10, 1.5, 14.5, 11, 14.5),
            Block.box(7.3, 11, 7.3, 8.7, 16, 8.7));

    public RailgunBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RailgunBlockEntity(pos, state);
    }

    /** Binds the railgun to whoever placed it (see RailgunBlockEntity#owner). Left unclaimed -
     *  the first player to open it claims it, see useWithoutItem - when not placed
     *  by a player. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && placer instanceof Player player
                && level.getBlockEntity(pos) instanceof RailgunBlockEntity railgun) {
            railgun.owner = player.getUUID();
            railgun.setChanged();
        }
    }

    /** The GeckoLib renderer draws the whole visible model; the block itself must render
     *  nothing, or it would show as a solid box around the rotating railgun. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    /** Invalidate LOS cache when neighbor blocks change. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof RailgunBlockEntity railgun) {
            railgun.invalidateLosCache();
        }
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (level1, pos, state1, blockEntity) -> {
            if (blockEntity instanceof RailgunBlockEntity railgun) {
                RailgunBlockEntity.tick(level1, pos, state1, railgun);
            }
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof RailgunBlockEntity railgunBe) {
                // Unclaimed railguns (not placed by a player, or from an old save) bind to the
                // first player to open them - see RailgunBlockEntity#owner.
                if (railgunBe.owner == null) {
                    railgunBe.owner = serverPlayer.getUUID();
                    railgunBe.setChanged();
                    railgunBe.syncToClients();
                }
                serverPlayer.openMenu(new net.minecraft.world.MenuProvider() {
                    @Override
                    public Component getDisplayName() {
                        return Component.translatable("container.fluxite.railgun");
                    }
                    @Override
                    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int id, net.minecraft.world.entity.player.Inventory inv, Player p) {
                        return new RailgunMenu(id, inv, railgunBe);
                    }
                }, pos);
                // Sync immediately so the cube widget isn't blank until the next debounced broadcast.
                ServerPayloadHandler.sendInitialSync(serverPlayer, (ServerLevel) level);
                ServerPayloadHandler.sendPlayerEnergySync(serverPlayer, (ServerLevel) level);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
