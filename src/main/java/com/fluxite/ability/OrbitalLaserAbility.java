package com.fluxite.ability;

import com.fluxite.data.UpgradeTiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Optional;

/** Dyson Laser Control Module: sockets into a Fluxite Core ability slot. The power upgrades
 *  stacked in that slot's expansion row (they are {@link com.fluxite.item.DamageUpgradeItem}
 *  instances, same as power_upgrade_t1..t3) set the finished beam's maximum width -
 *  {@link #BASE_WIDTH} plus {@link #WIDTH_PER_UPGRADE} each, up to {@link #MAX_POWER_UPGRADES},
 *  which is exactly the one-stack cap the expansion row allows.
 *
 *  <p>The shot is deliberately a client-only visual right now: it damages nothing. Targeting
 *  lives in {@link ClientOrbitalLaserInput} / {@link OrbitalLaserClientState} and the drawing in
 *  {@link OrbitalLaserRenderHandler}; the server only validates and broadcasts. */
public class OrbitalLaserAbility implements Ability {

    /** Width in blocks of the finished beam with no upgrades slotted. */
    public static final float BASE_WIDTH = 1.0F;
    /** Extra blocks of width per power upgrade slotted in the module's expansion row. */
    public static final float WIDTH_PER_UPGRADE = 0.5F;
    /** One stack - the most an expansion slot can hold, and the most the width ever reads. */
    public static final int MAX_POWER_UPGRADES = 64;

    /** Seconds the finished beam holds at full width with no upgrades slotted. */
    private static final float BASE_HOLD_SECONDS = 2.0F;
    /** Extra seconds of full-width hold per power upgrade. */
    private static final float HOLD_SECONDS_PER_UPGRADE = 0.5F;

    /** FE charged per shot, before the slot's power-cost and efficiency multipliers. */
    public static final long BASE_COST = 50_000L;

    /**
     * The laser is a solar weapon, so it only fires while the sun is high enough. The bounds are
     * in {@code level.getDayTime()}, but they are chosen to match the clock the player actually
     * reads: vanilla's HUD shows {@code (dayTime / 1000 + 6) mod 24}, so dayTime 0 displays as
     * 06:00. Displayed 08:00 is therefore dayTime 2000 and displayed 18:00 is dayTime 12000.
     *
     * <p>An earlier version used 8000/18000 while labelling them "08:00"/"18:00", which the HUD
     * reads as 14:00/00:00 - a 2pm-to-midnight window that looked broken. Keep these in step with
     * the six-hour display offset.
     */
    public static final long DAY_START = 3000L;   // displayed 09:00
    public static final long DAY_END = 11000L;   // displayed 17:00

    /** Whether the sun is high enough to fire.
     *
     *  <p>The input is wrapped to a single day first, and that is the whole point:
     *  {@code Level.getDayTime()} returns the CUMULATIVE world time, not the time of day, and
     *  only {@code getTimeOfDay()} applies {@code % 24000}. Comparing raw getDayTime() against
     *  these bounds therefore only ever passed during the world's first day - by day two
     *  dayTime is already past 12000 and the window never opens again. */
    public static boolean isFiringWindow(long dayTime) {
        long timeOfDay = Math.floorMod(dayTime, 24000L);
        return timeOfDay >= DAY_START && timeOfDay < DAY_END;
    }

    /** Final beam width in blocks for the given number of slotted power upgrades. */
    public static float maxWidth(int powerItemCount) {
        return BASE_WIDTH + WIDTH_PER_UPGRADE * cappedUpgrades(powerItemCount);
    }

    /** Ticks the beam sits at full width before it shrinks away. Scales with the same upgrades
     *  as the width, so a heavily upgraded module both hits wider and burns longer. */
    public static int holdTicks(int powerItemCount) {
        float seconds = BASE_HOLD_SECONDS + HOLD_SECONDS_PER_UPGRADE * cappedUpgrades(powerItemCount);
        return (int) (seconds * 20.0F);
    }

    private static int cappedUpgrades(int powerItemCount) {
        return Math.min(MAX_POWER_UPGRADES, Math.max(0, powerItemCount));
    }

    /** The first ability slot holding a control module, with its expansion stats baked in. Both
     *  sides need this: the client to decide whether the pressed slot key should arm the laser,
     *  and the server to read the firer's real power-upgrade count when it broadcasts a shot. */
    public static Optional<AbilitySlotResolver.Resolved> resolveSlotted(Player player) {
        for (int slot = 0; slot < UpgradeTiers.ABILITY_SLOT_COUNT; slot++) {
            Optional<AbilitySlotResolver.Resolved> resolved = AbilitySlotResolver.resolve(player, slot);
            if (resolved.isPresent() && resolved.get().ability() instanceof OrbitalLaserAbility) {
                return resolved;
            }
        }
        return Optional.empty();
    }

    /** This slot's FE cost for one shot after its power-cost and efficiency multipliers. */
    public static long shotCost(AbilityContext context) {
        return UpgradeTiers.computeFinalCost(BASE_COST, context.powerCostMultiplier(),
                context.efficiencyPercent());
    }

    @Override
    public void tick(Player player, AbilityContext context) {}

    @Override
    public long baseActivationCost() {
        return BASE_COST;
    }

    @Override
    public int baseDamage() {
        return 0;
    }

    @Override
    public List<Component> extraTooltipLines(AbilitySlotResolver.ExpansionStats stats) {
        return List.of(
                Component.translatable("fluxite.tooltip.orbital_laser_width",
                        String.format("%.1f", maxWidth(stats.powerItemCount()))),
                Component.translatable("fluxite.tooltip.orbital_laser_hold",
                        String.format("%.1f", holdTicks(stats.powerItemCount()) / 20.0F))
        );
    }
}