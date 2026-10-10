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
 *  <p>The shot is deliberately a client-only visual right now: it damages nothing and never
 *  reaches the server. Targeting (highlight + lock) lives in {@link ClientOrbitalLaserInput} /
 *  {@link OrbitalLaserClientState} and the drawing in {@link OrbitalLaserRenderHandler}, so this
 *  is the socketable marker plus the width formula the tooltip and the renderer both read.
 *  When the damage phase lands, {@link #baseActivationCost()} is where FE gets charged. */
public class OrbitalLaserAbility implements Ability {

    /** Width in blocks of the finished beam with no upgrades slotted. */
    public static final float BASE_WIDTH = 1.0F;
    /** Extra blocks of width per power upgrade slotted in the module's expansion row. */
    public static final float WIDTH_PER_UPGRADE = 0.5F;
    /** One stack - the most an expansion slot can hold, and the most the width ever reads. */
    public static final int MAX_POWER_UPGRADES = 64;

    /** In-game time the firing window opens, in day ticks (24 h = 24000, so 1 h = 1000). */
    public static final long DAY_START = 8000L;   // 08:00
    /** In-game time the firing window closes. Exclusive. */
    public static final long DAY_END = 18000L;    // 18:00

    /** The laser is a solar weapon: the beams are aimed along the sun, so it only fires while
     *  the sun is up, between 08:00 and 18:00. Takes {@code level.getDayTime()}, not game time,
     *  so /time set and the day/night cycle both move the window. */
    public static boolean isFiringWindow(long dayTime) {
        return dayTime >= DAY_START && dayTime < DAY_END;
    }

    /** Final beam width in blocks for the given number of slotted power upgrades. */
    public static float maxWidth(int powerItemCount) {
        int count = Math.min(MAX_POWER_UPGRADES, Math.max(0, powerItemCount));
        return BASE_WIDTH + WIDTH_PER_UPGRADE * count;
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

    @Override
    public void tick(Player player, AbilityContext context) {}

    @Override
    public long baseActivationCost() {
        return 0L; // visuals only for now - the damage phase is what will charge FE
    }

    @Override
    public int baseDamage() {
        return 0;
    }

    @Override
    public List<Component> extraTooltipLines(AbilitySlotResolver.ExpansionStats stats) {
        return List.of(Component.translatable("fluxite.tooltip.orbital_laser_width",
                String.format("%.1f", maxWidth(stats.powerItemCount()))));
    }
}