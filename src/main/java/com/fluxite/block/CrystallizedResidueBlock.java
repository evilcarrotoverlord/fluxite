package com.fluxite.block;

import com.fluxite.data.ResiduePayload;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The compact remains of an orbital strike: a crater's worth of drops in a single block, instead
 *  of tens of thousands of item entities. See {@link CrystallizedResidueBlockEntity}. */
public class CrystallizedResidueBlock extends BaseEntityBlock {

    public static final MapCodec<CrystallizedResidueBlock> CODEC = simpleCodec(CrystallizedResidueBlock::new);
    /** The base plate, and the cluster above it (its tilted shards reach the edges of the cell). */
    private static final VoxelShape SHAPE = net.minecraft.world.phys.shapes.Shapes.or(
            Block.box(1, 0, 1, 15, 2, 15), Block.box(0, 2, 0, 16, 16, 16));

    public CrystallizedResidueBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrystallizedResidueBlockEntity(pos, state);
    }

    /** Client-side sparkle drifting off the crystal. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) != 0) return;
        level.addParticle(ParticleTypes.END_ROD,
                pos.getX() + 0.1 + random.nextDouble() * 0.8,
                pos.getY() + 0.3 + random.nextDouble() * 0.8,
                pos.getZ() + 0.1 + random.nextDouble() * 0.8,
                (random.nextDouble() - 0.5) * 0.02, 0.01 + random.nextDouble() * 0.02,
                (random.nextDouble() - 0.5) * 0.02);
    }

    /** Right click: a compact summary (total, distinct items and the largest few) on the action bar.
     *  Built on the server, so nothing about the contents is ever streamed to a client. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CrystallizedResidueBlockEntity be) {
            player.displayClientMessage(summary(be.toPayload()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** "98,412 items - 37 kinds: 61,000 Cobblestone, 12,300 Dirt, ..." */
    public static Component summary(ResiduePayload payload) {
        if (payload.isEmpty()) return Component.translatable("fluxite.residue.empty");
        Component head = Component.translatable("fluxite.residue.summary",
                String.format("%,d", payload.totalCount()), payload.distinctTypes());
        var line = Component.empty().append(head);
        boolean first = true;
        for (ResiduePayload.Entry entry : payload.largest(4)) {
            line.append(Component.literal(first ? ": " : ", "));
            line.append(Component.literal(String.format("%,d ", entry.count())).append(entry.stack().getHoverName()));
            first = false;
        }
        return line;
    }
}
