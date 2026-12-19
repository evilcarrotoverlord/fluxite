package com.fluxite.block;

import com.fluxite.menu.ReceiverMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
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
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class ReceiverBlock extends Block implements EntityBlock {
    /** The model (collector.geo.json) is a flat machine 14/16 of a block tall and roughly fills
     *  its cell, so the hitbox mirrors that instead of a full cube. A full-cube shape would make
     *  the occlusion shape full too, culling neighbouring blocks' faces against it and breaking
     *  the geo model's textures. The block still blocks light like a solid block (only directly
     *  under/around its footprint); the geo renderer samples the light above its own cell so the
     *  model never renders black. */
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);

    public ReceiverBlock(Properties properties) {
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

    /** Blocks light like a solid block (light level drops to 0 at the block and below it), so
     *  sunlight does not pass through. The geo renderer compensates by lighting itself from the
     *  cell above, like a regular block's faces do. The occlusion shape stays the 14/16 hitbox,
     *  so neighbours only get ambient-occlusion shading under the actual footprint. */
    @Override
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return level.getMaxLightLevel();
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ReceiverBlockEntity(pos, state);
    }

    /** A receiver placed after its extenders has to pull them into line itself; waiting for
     *  neighbour cascades only works while the pieces still change state. */
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!isMoving) CollectorExtenderBlock.refreshAround(level, pos);
    }

    /** Binds the collector to whoever placed it - only that player's network can ever charge it. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && placer instanceof Player player
                && level.getBlockEntity(pos) instanceof ReceiverBlockEntity receiver) {
            receiver.owner = player.getUUID();
            receiver.setChanged();
        }
    }

    /** Renders via CollectorModel (geo/collector.geo.json); the cube_all model is only kept for
     *  the inventory/hand icon. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (level1, pos, state1, blockEntity) -> {
            if (blockEntity instanceof ReceiverBlockEntity receiver) {
                ReceiverBlockEntity.tick(level1, pos, state1, receiver);
            }
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ReceiverBlockEntity receiverBe) {
                // Unclaimed receivers (not placed by a player, or from an old save) bind to the
                // first player to open them, so they can only ever draw from that player's network.
                if (receiverBe.owner == null) {
                    receiverBe.owner = serverPlayer.getUUID();
                    receiverBe.setChanged();
                    receiverBe.syncToClients();
                }
                serverPlayer.openMenu(new MenuProvider() {
                    @Override
                    public Component getDisplayName() {
                        return Component.translatable("container.fluxite.receiver");
                    }
                    @Override
                    public AbstractContainerMenu createMenu(int id, Inventory inv, Player p) {
                        return new ReceiverMenu(id, inv, receiverBe);
                    }
                }, pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
