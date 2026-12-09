package com.fluxite.ability;

import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.AbilityCoreEnergyStorage;
import com.fluxite.inventory.AbilityItemStackHandler;
import com.fluxite.item.DamageUpgradeItem;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/** Finds a player's Ability Core and resolves one ability slot with that slot's
 *  expansion stats baked in. Shared by the tick loop, the keybind packet handler
 *  and the GUI tooltip so all three agree. */
public final class AbilitySlotResolver {

    private AbilitySlotResolver() {}

    public record Resolved(Ability ability, Ability.AbilityContext context) {}

    /** Combined effect of one ability slot's 3 expansion slots.
     *  @param powerItemCount plain sum of power-module items (range scaling keys off this). */
    public record ExpansionStats(double damageMultiplier, int powerTier, double powerCostMultiplier,
                                  int efficiencyPercent, int speedPercent, int powerItemCount) {
        public static final ExpansionStats NEUTRAL = new ExpansionStats(1.0, -1, 1.0, 0, 0, 0);

        /** Final FE cost for a given base cost, applying this slot's multiplier + efficiency. */
        public long computeCost(long baseCost) {
            return UpgradeTiers.computeFinalCost(baseCost, powerCostMultiplier, efficiencyPercent);
        }
    }

    public static ItemStack findAbilityCore(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() == ModItems.ABILITY_CORE.get()) return stack;
        }
        ItemStack offhand = player.getOffhandItem();
        if (offhand.getItem() == ModItems.ABILITY_CORE.get()) return offhand;
        // Only touches Curios API classes when Curios is actually loaded.
        if (net.neoforged.fml.ModList.get().isLoaded("curios")) {
            ItemStack curio = com.fluxite.compat.curios.FluxiteCuriosCompat.findCore(player);
            if (!curio.isEmpty()) return curio;
        }
        return ItemStack.EMPTY;
    }

    /** @param abilityIndex 0..3, matching the 4 ability slots (not the raw handler slot index). */
    public static ExpansionStats computeExpansionStats(AbilityItemStackHandler handler, int abilityIndex) {
        int expansionStart = UpgradeTiers.expansionStartFor(abilityIndex);
        // Separate power-affecting stacks compound (multiply together), they don't add;
        // all of them funnel into the same two pools (damage multiplier, FE cost).
        double powerMult = 1.0;
        double damageMultiplier = 1.0;
        int powerTier = -1; // highest tier of any power module present, -1 if none
        int efficiencyPercent = 0;
        int speedPercent = 0;
        int powerItemCount = 0; // plain sum of power-module item counts, across all power stacks in this slot

        for (int e = 0; e < UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY; e++) {
            ItemStack exp = handler.getStackInSlot(expansionStart + e);
            if (exp.isEmpty()) continue;
            if (exp.getItem() instanceof DamageUpgradeItem dmg) {
                damageMultiplier *= UpgradeTiers.damageMultiplierForStack(dmg.getTier(), exp.getCount());
                powerTier = Math.max(powerTier, dmg.getTier());
                powerMult *= UpgradeTiers.damagePowerMultForStack(dmg.getTier(), exp.getCount());
                powerItemCount += exp.getCount();
            } else if (exp.getItem() instanceof EfficiencyUpgradeItem eff) {
                efficiencyPercent += UpgradeTiers.efficiencyPercentForStack(eff.getTier(), exp.getCount());
            } else if (exp.getItem() instanceof SpeedUpgradeItem spd) {
                speedPercent += UpgradeTiers.speedPercentForStack(spd.getTier(), exp.getCount());
                powerMult *= UpgradeTiers.speedPowerMultForStack(spd.getTier(), exp.getCount());
            }
        }
        efficiencyPercent = Math.min(efficiencyPercent, 100);

        return new ExpansionStats(damageMultiplier, powerTier, powerMult, efficiencyPercent, speedPercent, powerItemCount);
    }

    public static Optional<Resolved> resolve(Player player, int abilityIndex) {
        if (abilityIndex < 0 || abilityIndex >= UpgradeTiers.ABILITY_SLOT_COUNT) return Optional.empty();

        ItemStack core = findAbilityCore(player);
        if (core.isEmpty()) return Optional.empty();
        return resolve(core, abilityIndex);
    }

    /** Core-hoisted variant: the per-tick loop finds the core once and resolves all 4 slots
     *  against it instead of rescanning the whole inventory per slot. */
    public static Optional<Resolved> resolve(ItemStack core, int abilityIndex) {
        if (abilityIndex < 0 || abilityIndex >= UpgradeTiers.ABILITY_SLOT_COUNT) return Optional.empty();
        if (core.isEmpty()) return Optional.empty();

        if (!core.has(ModDataComponents.ABILITY_CORE_DATA.get())) {
            core.set(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
        }

        AbilityItemStackHandler handler = new AbilityItemStackHandler(core);
        AbilityCoreEnergyStorage energy = new AbilityCoreEnergyStorage(core);

        int abilitySlotIndex = UpgradeTiers.ABILITY_SLOT_START + abilityIndex;
        ItemStack abilityStack = handler.getStackInSlot(abilitySlotIndex);
        if (abilityStack.isEmpty()) return Optional.empty();

        Ability ability = AbilityRegistry.get(abilityStack.getItem()).orElse(null);
        if (ability == null) return Optional.empty();

        ExpansionStats stats = computeExpansionStats(handler, abilityIndex);

        Ability.AbilityContext context = new Ability.AbilityContext(
                energy, abilitySlotIndex, stats.damageMultiplier(), stats.powerTier(), stats.powerCostMultiplier(),
                stats.efficiencyPercent(), stats.speedPercent(), stats.powerItemCount());
        return Optional.of(new Resolved(ability, context));
    }

    /** The module item slotted at {@code abilityIndex}, for callers that need the stack itself
     *  rather than the ability - reading a module's own data component, for instance.
     *
     *  <p>Returns the live stack from a throwaway handler over the core, exactly as
     *  {@link #resolve} does, so a write through it lands on the core item the player carries. */
    public static Optional<ItemStack> moduleStack(Player player, int abilityIndex) {
        if (abilityIndex < 0 || abilityIndex >= UpgradeTiers.ABILITY_SLOT_COUNT) return Optional.empty();
        ItemStack core = findAbilityCore(player);
        if (core.isEmpty()) return Optional.empty();
        if (!core.has(ModDataComponents.ABILITY_CORE_DATA.get())) {
            core.set(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
        }
        AbilityItemStackHandler handler = new AbilityItemStackHandler(core);
        ItemStack module = handler.getStackInSlot(UpgradeTiers.ABILITY_SLOT_START + abilityIndex);
        return module.isEmpty() ? Optional.empty() : Optional.of(module);
    }
}
