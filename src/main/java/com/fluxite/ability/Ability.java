package com.fluxite.ability;

import com.fluxite.energy.AbilityCoreEnergyStorage;
import net.minecraft.world.entity.player.Player;

/** One behaviour per ability item, registered in {@link AbilityRegistry}. FE is spent
 *  via {@link AbilityContext}, which carries the slot's expansion multipliers. */
public interface Ability {

    /** Runs each tick while the item is slotted and the core is carried. */
    void tick(Player player, AbilityContext context);

    /** Server-side keybind press. {@code shiftHeld} lets one key do two things. */
    default void onActivate(Player player, AbilityContext context, boolean shiftHeld) {}

    /** Base FE per activation, before expansion multipliers/efficiency. 0 = passive. */
    long baseActivationCost();

    /** Damage before the slot's damage multiplier. 0 = deals no damage. */
    default int baseDamage() { return 0; }

    /** Abilities whose damage also scales with the speed bonus override this.
     *  Used by the real hit and the GUI tooltip alike. */
    default int applySpeedDamageBonus(int totalDamage, int speedPercent) {
        return totalDamage;
    }

    /** Extra GUI tooltip lines beyond the generic damage/power/speed/efficiency ones,
     *  e.g. Fluxite Warp's cost-per-block and max range. */
    default java.util.List<net.minecraft.network.chat.Component> extraTooltipLines(AbilitySlotResolver.ExpansionStats stats) {
        return java.util.List.of();
    }

    record AbilityContext(AbilityCoreEnergyStorage energy, int abilitySlotIndex,
                           double damageMultiplier, int powerTier, double powerCostMultiplier,
                           int efficiencyPercent, int speedPercent, int powerItemCount) {

        /** Spends this slot's final cost. False if it wasn't affordable. */
        public boolean tryActivate(Ability ability) {
            long finalCost = com.fluxite.data.UpgradeTiers.computeFinalCost(
                    ability.baseActivationCost(), powerCostMultiplier, efficiencyPercent);
            return energy.consumeEnergy(finalCost);
        }
    }
}
