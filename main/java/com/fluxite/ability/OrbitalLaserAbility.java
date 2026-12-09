package com.fluxite.ability;

import com.fluxite.config.DysonConfig;

import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.FeFormat;
import com.fluxite.inventory.AbilityItemStackHandler;
import com.fluxite.item.DamageUpgradeItem;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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

    /** FE charged per shot with no upgrades slotted, drawn from the orbital network rather than
     *  the core. 8 MFE - low enough that an unupgraded module is actually usable, with the cost
     *  curve below doing the real gating. */
    public static final long BASE_COST = 8_000_000L;

/** Damage the beam deals per pulse to each entity inside it: each slotted power module
     *  contributes {@code its tier * DAMAGE_PER_TIER}, where the tier is the module's own 1-3
     *  (power_upgrade_t1 counts as 1, not 0). With a uniform stack this is exactly
     *  "power modules x module tier x 0.5"; with a mixed stack it degrades gracefully instead of
     *  needing a single tier.
     *
     *  <p>Applied every {@link #DAMAGE_INTERVAL_TICKS} while the beam is up. */
    public static final float DAMAGE_PER_TIER = 0.5F;
    public static final int DAMAGE_INTERVAL_TICKS = 10; // 0.5s

    /** Floor on damage per pulse, applied even with no upgrades slotted.
     *
     *  <p>This exists because the tier term alone was a multiply: an unupgraded module has a tier
     *  total of 0, so the pulse dealt exactly 0.0 and the beam hurt nothing at all - it read as
     *  "invulnerable", which is a very misleading way for a weapon to behave. Upgrades are a bonus
     *  on top of a beam that always bites. */
    public static final float BASE_DAMAGE_PER_PULSE = 2.0F;

    /** Damage per pulse for a given power-module tier total. See {@link #DAMAGE_PER_TIER}. */
    public static float damagePerPulse(int tierTotal) {
        return BASE_DAMAGE_PER_PULSE + Math.max(0.0F, tierTotal) * DAMAGE_PER_TIER;
    }

    /** The summed 1-3 tier of every power upgrade slotted in this module's expansion row.
     *
     *  <p>power_upgrade_t1/t2/t3 are {@link com.fluxite.item.DamageUpgradeItem} with internal
     *  tiers 0/1/2, so they are read back as 1/2/3 here - otherwise a full stack of t1 chips
     *  would contribute no damage at all. Read from the core's handler rather than the resolved
     *  context, because the context only carries the module COUNT, not their tiers. */
    public static int powerTierTotal(Player player, int abilitySlotIndex) {
        ItemStack core = AbilitySlotResolver.findAbilityCore(player);
        if (core.isEmpty()) return 0;
        if (!core.has(ModDataComponents.ABILITY_CORE_DATA.get())) return 0;

        AbilityItemStackHandler handler = new AbilityItemStackHandler(core);
        int expansionStart = UpgradeTiers.expansionStartFor(
                abilitySlotIndex - UpgradeTiers.ABILITY_SLOT_START);
        int total = 0;
        for (int e = 0; e < UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY; e++) {
            ItemStack stack = handler.getStackInSlot(expansionStart + e);
            if (!stack.isEmpty() && stack.getItem() instanceof DamageUpgradeItem dmg) {
                total += (dmg.getTier() + 1) * stack.getCount();
            }
        }
        return total;
    }

    /** Ticks the three spin-in beams spend converging, before the thick beam exists. */
    public static final float SPIN_TICKS = 45.0F;
    /** Ticks the thick beam takes to swell out to its full width. */
    public static final float GROW_TICKS = 30.0F;
    /** Ticks it then spends shrinking back down to nothing. */
    public static final float SHRINK_TICKS = 30.0F;
    /** Half-width of each spin-in beam, in blocks - also the width the thick beam starts from. */
    public static final float SPIN_BEAM_HALF_WIDTH = 0.1F;

    /** When the thick beam takes over; also when the shot starts dealing damage. */
    public static final float THICK_BEAM_START_TICK = SPIN_TICKS;
    /** Total visual life of a shot, and how long it stays registered server-side. The hold is
     *  per-shot ({@link #holdTicks}) so this is the minimum. */
    public static final int LIFETIME_TICKS =
            (int) (SPIN_TICKS + GROW_TICKS + SHRINK_TICKS);

    /** How far the drawn beam's near end is pushed back down the beam's line, past the target block,
     *  so an angled view doesn't read as cut off at the block face. Shared with the server-side
     *  damage volume so what is hit matches what is drawn. */
    public static final float BASE_EXTENSION = 10.0F;
    /** How much wider the beam's translucent glow is than its bright core. The glow is what a player
     *  actually sees as the edge of the beam, so anything that has to match the beam's visible
     *  footprint - notably the orbital laser's block destruction - must scale by this, not by the
     *  core radius. Lives here rather than in the renderer so the two cannot drift apart. */
    public static final float BEAM_GLOW_RATIO = 1.25F;
    /** How far above the world's build ceiling the sky portal floats, in blocks.
     *
     *  <p>Shared by everything that has to agree on where the portal is: the client-side ring
     *  geometry, the beam's origin, and the server-side light column. One constant because the three
     *  had already drifted apart once.
     *
     *  <p>This was briefly dropped to sit a handful of blocks above the target instead, as a
     *  diagnostic - it makes the ring easy to spot but is not what the portal is meant to do. */
    public static final int PORTAL_SKY_OFFSET = 10;

    /** Ticks after the spin-in when the initial impact blast fires.
     *
     *  <p>Set to the moment the thick beam begins, and the boring is gated on the blast having gone
     *  off. It used to land ~0.45s <em>after</em> mining started, because the destroyer began as
     *  soon as the thick beam appeared while the blast waited out the beam's widening - so the
     *  crater visibly started eating itself before anything detonated. The blast now opens the hole
     *  and the beam digs into it. */
    public static final float IMPACT_TICK = THICK_BEAM_START_TICK;

    /** Radius and strength of the impact blast for a beam of the given width.
     *
     *  <p>Slightly wider than the beam itself so the crater always outruns the light, scaled by the
     *  square of the width so a heavily upgraded beam is not just a bigger pop but a different
     *  order of blast. Capped because a beam wide enough to make this unbounded would take the
     *  server with it on the first frame. */
    public static float impactPower(float maxWidth) {
        return Math.min(MAX_IMPACT_POWER,
                2.0F + maxWidth * 1.2F + maxWidth * maxWidth * 0.05F);
    }

    /** Ceiling on {@link #impactPower}: roughly a 24-block-radius crater. */
    public static final float MAX_IMPACT_POWER = 24.0F;

    /** How deep this shot will cut, in blocks below the target along the beam's line.
     *
     *  <p>Shared between the server's excavation and the client's drawing on purpose. The drawn
     *  beam extends its lower half by this much so the column carries on down through the shaft it
     *  is boring, rather than stopping flush at the target and leaving the dig hanging below it
     *  with nothing visibly reaching into it. Computing it in both places independently is how the
     *  two would drift apart the first time either side's idea of the budget changed.
     *
     *  <p>A depth of 0 is not a valid answer here: the beam always cuts something, so the floor is
     *  clamped to one block. */
    public static int cutDepth(int targetY, int minY, float beamRadius, int holdTicks) {
        double radius = beamRadius + DysonConfig.laserBreakRadiusBonus();
        int worldDepth = Math.max(1, targetY - minY + 4);
        int availableTicks = (int) (SPIN_TICKS + GROW_TICKS + holdTicks + SHRINK_TICKS)
                - (int) THICK_BEAM_START_TICK;
        // What the shot can actually chew in the time its beam is up, spread over the
        // cross-section's area.
        int affordable = (int) ((double) availableTicks * DysonConfig.laserBreakBlocksPerTick()
                / (Math.PI * radius * radius));
        int configured = DysonConfig.laserBreakMaxDepth();
        return configured <= 0
                ? Math.min(worldDepth, Math.max(1, affordable))
                : Math.min(configured, worldDepth);
    }

    /** The FE the CONTROL MODULE spends from the FLUXITE CORE per shot. Flat, always.
     *
     *  <p>The power upgrades slotted in the core do NOT raise this. They raise the network cost
     *  ({@link #laserCost(int)}) and the beam's width and hold - nothing else. The core's own
     *  power draw is a fixed overhead for pulling the trigger.
     *
     *  <p>This is drawn from the core's own energy storage; the scaled cost comes out of the
     *  orbital network instead. A shot needs both to be affordable. */
    public static final long CORE_COST = 2_000_000L;

    /** Every power upgrade in the module's row multiplies the NETWORK cost by 1.23: 8, 9.84,
     *  14.886936 ... MFE, and on up through the module's full 64-stack.
     *
     *  <p>The earlier versions were wrong in two separate ways that only showed up once a real
     *  module was slotted in: the multiplier was 1.5 instead of 1.23, and the result was rounded
     *  up to a whole 100,000 FE, which quantised the curve so badly that late upgrades jumped by
     *  ~800 MFE at a time. Only a whole-FE ceiling now.
     *
     *  <p>64 upgrades lands at about 4.5 PFE, comfortably inside a long, so the whole stack
     *  range is reachable without saturating. */
    private static final double COST_PER_UPGRADE = 1.23D;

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

    /** Whether this shot can be fired from the real sun where {@code level} is.
     *
     *  <p>Two conditions, and they are the two that make a shot impossible to source from the sun:
     *  it must be daytime (see {@link #isFiringWindow}) and it must actually be the overworld, since
     *  there is no sun overhead anywhere else. Matches {@code ReceiverBlockEntity#isValidLocation}
     *  and {@code RailgunBlockEntity#isValidLocation}, which gate the same way.
     *
     *  <p>The basic module simply refuses when this is false ({@code OrbitalFailure.SUN_TOO_LOW}).
     *  {@link com.fluxite.item.AdvancedDysonModuleItem} does not: it pays
     *  {@link com.fluxite.item.AdvancedDysonModuleItem#PORTAL_EXTRA_CORE_COST} to open a sky
     *  portal instead, which is why this is asked as a question rather than being folded into
     *  {@link #isFiringWindow}. */
    public static boolean sunAvailable(net.minecraft.world.level.Level level) {
        return level != null
                && level.dimension() == net.minecraft.world.level.Level.OVERWORLD
                && isFiringWindow(level.getDayTime());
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

    /** NETWORK FE for one shot given the number of power upgrades slotted in the module: 8 MFE at
     *  zero upgrades, then x1.23 each, across the module's whole 64 stack. Rounded up to a whole
     *  FE so a fractional result can never read as a shot the network cannot quite afford.
     *
     *  <p>This is also what the RAILGUN pays to install a laser module into a pixel. */
    public static long laserCost(int powerItemCount) {
        int level = Math.max(0, powerItemCount);
        double raw = BASE_COST * Math.pow(COST_PER_UPGRADE, level);
        if (raw >= Long.MAX_VALUE) return Long.MAX_VALUE;
        return Math.max(BASE_COST, (long) Math.ceil(raw));
    }

    @Override
    public void tick(Player player, AbilityContext context) {}

    /** The core's own draw. Flat - deliberately not routed through the slot's power-cost
     *  multiplier, which would make the core's cost climb with every power upgrade slotted. */
    @Override
    public long baseActivationCost() {
        return CORE_COST;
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
                        String.format("%.1f", holdTicks(stats.powerItemCount()) / 20.0F)),
                Component.translatable("fluxite.tooltip.orbital_laser_cost",
                        FeFormat.format(laserCost(stats.powerItemCount())))
        );
    }
}