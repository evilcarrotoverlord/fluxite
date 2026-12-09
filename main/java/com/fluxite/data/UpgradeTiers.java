package com.fluxite.data;

/**
 * All tunable numbers for the upgrade system live here. Nothing else in the
 * mod should hardcode a tier value - change balance by editing this file only.
 */
public final class UpgradeTiers {

    private UpgradeTiers() {}

    // ---------------------------------------------------------------
    // FE Storage upgrades (storage slot, stack size 8, 3 tiers)
    // Single item of tier T stores STORAGE_BASE[T].
    // Each additional item in the stack multiplies the running total by
    // STORAGE_MULT[T]: total(n) = base * mult^(n-1)
    // ---------------------------------------------------------------
    public static final int STORAGE_MAX_STACK = 8;

    public static final long[] STORAGE_BASE = {
            1_000L,    // Tier 1: single item = 1,000 FE
            10_000L,   // Tier 2: single item = 10,000 FE
            100_000L   // Tier 3: single item = 100,000 FE
    };

    public static final long[] STORAGE_MULT = {
            2L, // Tier 1: x2 per additional item
            4L, // Tier 2: x4 per additional item
            8L  // Tier 3: x8 per additional item
    };

    /** Total FE capacity contributed by a stack of {@code count} tier-{@code tier} storage cells. */
    public static long storageForStack(int tier, int count) {
        if (count <= 0) return 0L;
        long base = STORAGE_BASE[tier];
        long mult = STORAGE_MULT[tier];
        long total = base;
        for (int i = 1; i < count; i++) {
            total *= mult;
        }
        return total;
    }

    /** Battery capacity with a storage-cell upgrade installed: base solar battery storage
     *  MULTIPLIED by the tier (T1 x2, T2 x4, T3 x8), compounding per extra item in the stack
     *  (N cells working together scale base x mult^N, same stacking convention as the Ability
     *  Core's storage slot). The upgrade never replaces the base - an empty battery stays at
     *  plain BASE_CAPACITY. Each battery in a neutral-linked group still contributes its own. */
    public static long batteryCapacityFor(long baseCapacity, int tier, int count) {
        int clamped = Math.max(1, Math.min(count, STORAGE_MAX_STACK));
        long capacity = baseCapacity;
        for (int i = 0; i < clamped; i++) {
            capacity *= STORAGE_MULT[tier];
        }
        return capacity;
    }

    // ---------------------------------------------------------------
    // Expansion slot upgrades - universal slots, hold a power module,
    // efficiency chip, or speed chip. Each ability slot has 3 expansion
    // slots under it. EXPANSION_MAX_STACK (64) is a generic ceiling for
    // slot-handling code; each item type further caps its own stack size
    // below that via its own Properties.stacksTo(...) - power modules cap
    // at POWER_MAX_STACK (64, same as the generic ceiling - no extra cap),
    // efficiency/speed cap per-tier below.
    // ---------------------------------------------------------------
    public static final int EXPANSION_SLOTS_PER_ABILITY = 3;
    public static final int EXPANSION_MAX_STACK = 64;

    // --- Power modules (formerly "Damage modules"): the damage they grant to
    // Fluxite Drone SCALES WITH STACK COUNT, same convention as
    // everything else in the pool: contribution = count * per-tier value.
    // e.g. a full 64-item Power I stack = 64 * 2 = x128 damage. Multiple
    // populated power slots then multiply their contributions together (see
    // AbilitySlotResolver) into the same single pool the FE-cost multiplier
    // uses. DAMAGE_POWER_MULT_PER_ITEM (FE cost) uses the identical
    // count-scaling approach and was never changed.
    public static final int POWER_MAX_STACK = 64;

    public static final double[] DAMAGE_MULTIPLIER_PER_ITEM = {
            2.0,  // Tier 1: x2 damage per item
            5.0,  // Tier 2: x5 damage per item
            10.0  // Tier 3: x10 damage per item
    };

    public static final long[] DAMAGE_POWER_MULT_PER_ITEM = {
            2L,   // Tier 1: x2 power cost per item
            10L,  // Tier 2: x10 power cost per item
            100L  // Tier 3: x100 power cost per item
    };

    /** Stack's contribution to the damage multiplier: count * per-item tier value
     *  (e.g. 64x Power I = 64 * 2 = 128 -> a full stack of Power I is a flat x128). */
    public static double damageMultiplierForStack(int tier, int count) {
        int clamped = Math.min(count, POWER_MAX_STACK);
        return DAMAGE_MULTIPLIER_PER_ITEM[tier] * clamped;
    }

    /** Sum of per-item power multipliers contributed by a stack (additive, not compounding). */
    public static long damagePowerMultForStack(int tier, int count) {
        int clamped = Math.min(count, POWER_MAX_STACK);
        return DAMAGE_POWER_MULT_PER_ITEM[tier] * (long) clamped;
    }

    // --- Efficiency chips: reduce BASE power usage by a flat % per item,
    // additive across the stack, each tier capped at its own max stack size.
    public static final int[] EFFICIENCY_PERCENT_PER_ITEM = {
            1, // Tier 1: -1% per item
            2, // Tier 2: -2% per item
            3  // Tier 3: -3% per item
    };

    public static final int[] EFFICIENCY_MAX_STACK = {
            20, // Tier 1 cap
            20, // Tier 2 cap
            25  // Tier 3 cap
    };

    /** Total percentage reduction (e.g. 15 = 15%) from a stack, clamped to that tier's max stack. */
    public static int efficiencyPercentForStack(int tier, int count) {
        int clamped = Math.min(count, EFFICIENCY_MAX_STACK[tier]);
        return EFFICIENCY_PERCENT_PER_ITEM[tier] * clamped;
    }

    // --- Speed chips: increase ability speed (e.g. drone fire rate) by a
    // flat % per item, additive, capped per tier at SPEED_MAX_STACK. Power
    // cost from speed is now a per-item PERCENTAGE BOOST (5%/10%/15%) that
    // scales with stack count, same convention as everything else in the
    // pool: a full stack's contribution = 1 + (count * per-item percent) -
    // e.g. a full 25-item Speed Chip I stack = 1 + 25*0.05 = a x2.25
    // contribution to the pool, not a flat x1.5 regardless of count.
    public static final int[] SPEED_PERCENT_PER_ITEM = {
            5,  // Tier 1: +5% per item
            15, // Tier 2: +15% per item
            25  // Tier 3: +25% per item
    };

    public static final int[] SPEED_MAX_STACK = {
            56, // Tier 1 cap
            56, // Tier 2 cap
            56  // Tier 3 cap
    };

    public static final double[] SPEED_POWER_BOOST_PERCENT_PER_ITEM = {
            5.0,  // Tier 1: +5% power cost per item
            10.0, // Tier 2: +10% power cost per item
            15.0  // Tier 3: +15% power cost per item
    };

    public static int speedPercentForStack(int tier, int count) {
        int clamped = Math.min(count, SPEED_MAX_STACK[tier]);
        return SPEED_PERCENT_PER_ITEM[tier] * clamped;
    }

    /** Stack's contribution to the pool: 1 + (count * per-item percent boost). */
    public static double speedPowerMultForStack(int tier, int count) {
        int clamped = Math.min(count, SPEED_MAX_STACK[tier]);
        return 1.0 + (SPEED_POWER_BOOST_PERCENT_PER_ITEM[tier] * clamped / 100.0);
    }

    // A safety floor so efficiency stacking can never make an ability free.
    public static final double MIN_POWER_COST_FRACTION = 0.05; // cost can never drop below 5% of base

    /**
     * The single shared formula for turning an ability's base FE cost into its
     * final cost given a slot's computed power multiplier and efficiency %.
     * Used by both actual activation (Ability.AbilityContext#tryActivate) and
     * the GUI's stat-preview tooltip, so the preview never drifts from reality.
     */
    public static long computeFinalCost(long baseCost, double powerCostMultiplier, int efficiencyPercent) {
        double afterEfficiency = baseCost * (1.0 - (efficiencyPercent / 100.0));
        double floor = baseCost * MIN_POWER_COST_FRACTION;
        afterEfficiency = Math.max(afterEfficiency, floor);
        return Math.round(afterEfficiency * Math.max(powerCostMultiplier, 1.0));
    }

    // ---------------------------------------------------------------
    // Energy transfer: always 0.5% of max capacity per tick, meaning a
    // full recharge from empty always takes exactly 10 seconds (200 ticks)
    // regardless of how big max capacity is.
    // ---------------------------------------------------------------
    public static final double TRANSFER_RATE_FRACTION = 0.005; // 0.5% of max per tick

    public static long transferRatePerTick(long maxEnergy) {
        long rate = (long) Math.ceil(maxEnergy * TRANSFER_RATE_FRACTION);
        return Math.max(rate, 1L);
    }

    // ---------------------------------------------------------------
    // Slot layout
    // ---------------------------------------------------------------
    public static final int STORAGE_SLOT_COUNT = 1;
    public static final int DEFENSE_SLOT_COUNT = 1; // Resistor Node, directly under the battery slot
    public static final int ABILITY_SLOT_COUNT = 4;
    public static final int EXPANSION_SLOT_COUNT = ABILITY_SLOT_COUNT * EXPANSION_SLOTS_PER_ABILITY; // 12
    public static final int TOTAL_SLOT_COUNT =
            STORAGE_SLOT_COUNT + DEFENSE_SLOT_COUNT + ABILITY_SLOT_COUNT + EXPANSION_SLOT_COUNT; // 18

    /** Stack cap for wearable ability modules: Warp and Drones stack high enough that a full
     *  stack (16) unlocks cross-dimension warping; Blink Strike deliberately stays unique (1). */
    public static final int ABILITY_MODULE_MAX_STACK = 16;

    public static final int STORAGE_SLOT_INDEX = 0;
    public static final int DEFENSE_SLOT_INDEX = 1;
    public static final int ABILITY_SLOT_START = STORAGE_SLOT_COUNT + DEFENSE_SLOT_COUNT; // 2..5
    public static final int EXPANSION_SLOT_START = ABILITY_SLOT_START + ABILITY_SLOT_COUNT; // 6..17

    /** First expansion slot index belonging to the given ability slot (0..3). */
    public static int expansionStartFor(int abilityIndex) {
        return EXPANSION_SLOT_START + abilityIndex * EXPANSION_SLOTS_PER_ABILITY;
    }
}
