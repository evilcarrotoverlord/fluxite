package com.fluxite.ability;

import com.fluxite.FluxiteMod;
import com.fluxite.data.ResiduePayload;
import com.fluxite.item.CrystallizedResidueItem;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Folds an orbital strike's drops into Crystallized Residue instead of spawning item entities.
 *
 *  <p>A crater is on the order of 100,000 items. As entities that is thousands of simultaneously
 *  merging {@code ItemEntity}s on the server and a pile the client must render and cull. Here every
 *  broken block's drops go into a {@link Collector} - one running count per distinct item - and
 *  when the shot ends the whole lot is placed as a single block at the bottom of the crater.
 *
 *  <p>Two sources feed it, because a strike breaks blocks two ways: the beam's own boring pass
 *  ({@link OrbitalLaserBlockDestroyer}) and the opening impact blast, which is a real
 *  {@code level.explode}. The blast is captured through {@link ExplosionEvent.Detonate}: for the
 *  blast's duration {@link #beginBlast} marks a collector as active, the handler takes over every
 *  block the explosion was about to destroy (collecting the drops and clearing the block itself),
 *  and removes them from the explosion's list so vanilla does not drop them a second time.
 *
 *  <p>Drops that cannot or should not be folded in are spawned normally: a residue crystal (no
 *  nesting), and any item whose components make it its own entry once the number of such variants
 *  reaches {@link #MAX_COMPONENT_VARIANTS} - the cap that keeps a crater of enchanted or
 *  shulker-filled drops from bloating the save and the packets. */
public final class OrbitalLaserResidue {

    /** Distinct component-carrying items one crystal will hold; further variants drop as entities. */
    public static final int MAX_COMPONENT_VARIANTS = 512;
    /** How far above the target the placement search will look for open space if the target itself
     *  is still solid (an unbreakable block, say). */
    private static final int SEARCH_UP = 64;
    private static final int OVERFLOW_RING = 3;

    private OrbitalLaserResidue() {}

    // ── The accumulator ──────────────────────────────────────────────────────

    /** One running count per distinct item-and-components. Counts are {@code long} while collecting
     *  and only split into int-sized payloads when the crystal is made. */
    public static final class Collector {

        private record Key(ItemStack proto) {
            @Override
            public boolean equals(Object other) {
                return other instanceof Key key && ItemStack.isSameItemSameComponents(key.proto, this.proto);
            }

            @Override
            public int hashCode() {
                return ItemStack.hashItemAndComponents(this.proto);
            }
        }

        private final Map<Key, long[]> counts = new LinkedHashMap<>();
        private int componentVariants;
        private long total;

        /** @return false if this stack was not taken and the caller should spawn it as usual. */
        public boolean add(ItemStack stack) {
            if (stack.isEmpty() || stack.getItem() instanceof CrystallizedResidueItem) return false;
            Key key = new Key(stack.copyWithCount(1));
            long[] slot = this.counts.get(key);
            if (slot == null) {
                boolean plain = stack.getComponentsPatch().isEmpty();
                if (!plain && this.componentVariants >= MAX_COMPONENT_VARIANTS) return false;
                if (!plain) this.componentVariants++;
                slot = new long[1];
                this.counts.put(key, slot);
            }
            slot[0] += stack.getCount();
            this.total += stack.getCount();
            return true;
        }

        public boolean isEmpty() {
            return this.total <= 0L;
        }

        /** Splits into payloads whose entries each fit an int. One payload in practice. */
        List<ResiduePayload> toPayloads() {
            List<List<ResiduePayload.Entry>> buckets = new ArrayList<>();
            for (Map.Entry<Key, long[]> entry : this.counts.entrySet()) {
                long remaining = entry.getValue()[0];
                int bucket = 0;
                while (remaining > 0L) {
                    int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
                    while (buckets.size() <= bucket) buckets.add(new ArrayList<>());
                    buckets.get(bucket++).add(new ResiduePayload.Entry(entry.getKey().proto, chunk));
                    remaining -= chunk;
                }
            }
            List<ResiduePayload> payloads = new ArrayList<>(buckets.size());
            for (List<ResiduePayload.Entry> bucket : buckets) payloads.add(ResiduePayload.of(bucket));
            return payloads;
        }
    }

    // ── Breaking blocks into the collector ───────────────────────────────────

    /** Removes the block, folding its drops into {@code collector}. Replaces
     *  {@code level.destroyBlock(pos, drops, entity)} when residue mode is on.
     *
     *  @param drops false for blocks that are meant not to drop (liquids, filler that rolled no drop) */
    static void breakInto(ServerLevel level, BlockPos pos, BlockState state, boolean drops,
                          @Nullable Entity firer, Collector collector) {
        if (drops && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            for (ItemStack drop : Block.getDrops(state, level, pos, blockEntity, firer, ItemStack.EMPTY)) {
                if (!collector.add(drop)) Block.popResource(level, pos, drop);
            }
            // Experience orbs and the like, which are not items and not worth folding.
            state.spawnAfterBreak(level, pos, ItemStack.EMPTY, true);
        }
        // The same replacement destroyBlock makes (fluid-aware), without its per-block break
        // particle/sound packet: thousands of those per strike were pure overhead.
        level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
    }

    // ── Capturing the impact blast ───────────────────────────────────────────

    private static Collector activeBlast;
    private static Entity activeFirer;

    /** Marks {@code collector} as the one receiving the blast about to be detonated. Always paired
     *  with {@link #endBlast} - the explosion is synchronous, so nothing else can interleave. */
    static void beginBlast(Collector collector, @Nullable Entity firer) {
        activeBlast = collector;
        activeFirer = firer;
    }

    static void endBlast() {
        activeBlast = null;
        activeFirer = null;
    }

    /** Runs last, so any protection mod has already pruned the list: whatever is still in it is
     *  genuinely about to be destroyed, and is destroyed here instead - into the collector. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDetonate(ExplosionEvent.Detonate event) {
        Collector collector = activeBlast;
        if (collector == null || !(event.getLevel() instanceof ServerLevel level)) return;
        Iterator<BlockPos> it = event.getAffectedBlocks().iterator();
        while (it.hasNext()) {
            BlockPos pos = it.next();
            BlockState state = level.getBlockState(pos);
            it.remove();
            if (state.isAir()) continue;
            breakInto(level, pos.immutable(), state, !(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock),
                    activeFirer, collector);
        }
    }

    public static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(OrbitalLaserResidue.class);
    }

    // ── Placing the crystal ──────────────────────────────────────────────────

    /** Turns the collected drops into Crystallized Residue at {@code spot}, the open block where
     *  the beam's centre line ends (see {@link OrbitalLaserBlockDestroyer#beamEnd}). */
    public static void flush(ServerLevel level, BlockPos spot, Collector collector) {
        if (collector == null || collector.isEmpty()) return;
        List<ResiduePayload> payloads = collector.toPayloads();
        for (int i = 0; i < payloads.size(); i++) {
            BlockPos at = i == 0 ? spot : findNearbyFloor(level, spot.getX(), spot.getY(), spot.getZ());
            if (at == null || !place(level, at, payloads.get(i))) {
                // No room anywhere: hand the crystal over as an item rather than lose the drops.
                ItemStack crystal = new ItemStack(ModItems.CRYSTALLIZED_RESIDUE.get());
                crystal.set(ModDataComponents.RESIDUE_PAYLOAD.get(), payloads.get(i));
                Block.popResource(level, spot, crystal);
            }
        }
    }

    private static boolean place(ServerLevel level, BlockPos pos, ResiduePayload payload) {
        BlockState state = ModBlocks.CRYSTALLIZED_RESIDUE.get().defaultBlockState();
        if (!level.setBlock(pos, state, Block.UPDATE_ALL)) return false;
        if (level.getBlockEntity(pos) instanceof com.fluxite.block.CrystallizedResidueBlockEntity be) {
            be.setPayload(payload);
            return true;
        }
        return false;
    }

    static boolean isOpen(BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    /** The lowest open position in this column, reached by falling from {@code startY}.
     *  If the start itself is still solid, the nearest open space above it is used. */
    @Nullable
    static BlockPos findFloor(ServerLevel level, int x, int startY, int z) {
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight() - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, Math.max(minY, Math.min(maxY, startY)), z);
        // The column may be in a chunk nobody has loaded by the time the shot ends; load it rather
        // than lose a crater's drops.
        level.getChunk(pos);

        int y = pos.getY();
        if (!isOpen(level.getBlockState(pos))) {
            int limit = Math.min(maxY, y + SEARCH_UP);
            do {
                y++;
                pos.setY(y);
            } while (y < limit && !isOpen(level.getBlockState(pos)));
            if (!isOpen(level.getBlockState(pos))) return null;
        }
        // Fall to the lowest open block that rests on something.
        while (y > minY) {
            pos.setY(y - 1);
            if (!isOpen(level.getBlockState(pos))) break;
            y--;
        }
        return new BlockPos(x, y, z);
    }

    /** For a second crystal (a count past what an int holds, which a real crater never reaches):
     *  the nearest column around the centre that has a floor. */
    @Nullable
    private static BlockPos findNearbyFloor(ServerLevel level, int centerX, int startY, int centerZ) {
        for (int ring = 1; ring <= OVERFLOW_RING; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    BlockPos spot = findFloor(level, centerX + dx, startY, centerZ + dz);
                    if (spot != null && isOpen(level.getBlockState(spot))) return spot;
                }
            }
        }
        return null;
    }
}
