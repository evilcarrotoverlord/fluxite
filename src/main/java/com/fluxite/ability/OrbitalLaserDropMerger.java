package com.fluxite.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Tidy-up for the orbital laser's block destruction, which is unusual in how much it drops.
 *
 *  <p>A crater large enough to reach bedrock can remove a quarter of a million blocks, and vanilla
 *  spawns one {@link ItemEntity} per drop from each. A few thousand loose item entities in one place
 *  is its own kind of lag: every one of them ticks, and every one is a candidate for the player to
 *  pick up or for the hoppers nearby to suck in.
 *
 *  <p>Vanilla does have its own merging, but it only pairs entities that are nearly touching and
 *  have finished their pickup delay, so a wide crater leaves most of its drops as singletons.
 *
 *  <p>Deliberately merges the entities vanilla already spawned rather than re-deriving the drops:
 *  silk touch, fortune and every other loot modifier keep working exactly as they did, because
 *  nothing about how the drops were produced changes. Only how many entities represent them does.
 *
 *  <p>Bounded per call, so a big crater is tidied over several ticks instead of in one spike. */
final class OrbitalLaserDropMerger {

    /** How many drop entities to look at in one call. */
    private static final int MAX_EXAMINED_PER_TICK = 512;
    /** Only consider drops within this many blocks of the impact. */
    private static final double MERGE_RADIUS = 6.0;

    private OrbitalLaserDropMerger() {}

    /** Folds nearby same-item drop stacks together. Safe to call every tick; it is a no-op when
     *  there is nothing to merge. */
    static void mergeNear(ServerLevel level, BlockPos target) {
        Vec3 centre = Vec3.atCenterOf(target);
        AABB box = new AABB(centre, centre).inflate(MERGE_RADIUS);

        List<ItemEntity> drops = new ArrayList<>(level.getEntitiesOfClass(ItemEntity.class, box,
                e -> !e.isRemoved() && !e.hasPickUpDelay()));
        if (drops.size() < 2) return;
        if (drops.size() > MAX_EXAMINED_PER_TICK) {
            // Too many to sort through this tick; the caller will come back next tick.
            return;
        }

        // Stacks with room left that later drops can be folded into. Deliberately not every entity:
        // a full stack can never accept anything, and at a few thousand drops including them would
        // make this quadratic in the wrong direction.
        List<ItemEntity> partials = new ArrayList<>();

        for (ItemEntity drop : drops) {
            ItemStack stack = drop.getItem();
            if (stack.isEmpty()) {
                drop.discard();
                continue;
            }

            int remaining = stack.getCount();
            for (ItemEntity partial : partials) {
                if (remaining <= 0) break;
                ItemStack target2 = partial.getItem();
                int room = target2.getMaxStackSize() - target2.getCount();
                if (room <= 0) continue;
                if (!ItemStack.isSameItemSameComponents(target2, stack)) continue;

                int moved = Math.min(room, remaining);
                target2.grow(moved);
                remaining -= moved;
                stack.shrink(moved);

                if (remaining <= 0) drop.discard();
            }

            stack.setCount(remaining);
            if (remaining > 0 && stack.getCount() < stack.getMaxStackSize()) {
                partials.add(drop);
            }
        }
    }
}