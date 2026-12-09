package com.fluxite.ability;

import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.data.WarpTargetData;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import com.fluxite.registry.ModAttachments;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Fluxite Warp: shift+press bookmarks the current spot (free), plain press warps back.
 *  Cost is distance-based (100 FE/block) with range = BASE_RANGE x the slot's damage
 *  multiplier; 16 power modules in the slot's expansion slots unlock cross-dimension warping
 *  for a flat 1,000,000 FE. The bookmark is never cleared by warping - only another shift+press
 *  replaces it. Speed chips do nothing here. */
public class FluxiteWarpAbility implements Ability {

    private static final long COST_PER_BLOCK = 100L;
    private static final int BASE_RANGE = 100;
    /** Cross-dimension warping unlocks when the slot's expansion slots hold this many power modules. */
    public static final int CROSS_DIM_POWER_MODULES = 16;
    private static final long CROSS_DIM_FIXED_COST = 1_000_000L;

    @Override
    public long baseActivationCost() {
        return 0L;
    }

    @Override
    public void tick(Player player, AbilityContext context) {}

    @Override
    public void onActivate(Player player, AbilityContext context, boolean shiftHeld) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;

        WarpPlayerState state = player.getData(ModAttachments.WARP_STATE.get());

        if (shiftHeld) {
            state.savedPos = player.blockPosition();
            state.savedDimension = player.level().dimension();
            // The bookmark lives on the warp module item itself (survives leaving the core).
            // The core data's stack copy is the single source of truth while the menu is closed.
            ItemStack coreStack = context.energy().getCoreStack();
            AbilityCoreData data = coreStack.getOrDefault(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
            java.util.List<ItemStack> items = data.items();
            if (context.abilitySlotIndex() >= 0 && context.abilitySlotIndex() < items.size()) {
                ItemStack warpItem = items.get(context.abilitySlotIndex());
                warpItem.set(ModDataComponents.WARP_TARGET_DATA.get(),
                        new WarpTargetData(state.savedPos, state.savedDimension));
            }
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 1.0F, 1.0F);
            return;
        }

        // The bookmark's durable home is the warp module's own data component. WarpPlayerState is a
        // transient attachment that is explicitly not serialized, so on a multiplayer server every
        // relog handed the player a blank one and the activation path returned early forever after -
        // the warp simply stopped existing for that session, with no message. That component is
        // already written on shift+press and already synced for the tooltip, so it is read here as
        // the source of truth and the attachment is only a cache for the current session.
        BlockPos savedPos = state.savedPos;
        ResourceKey<Level> savedDimension = state.savedDimension;
        if (savedPos == null || savedDimension == null) {
            ItemStack coreStack = context.energy().getCoreStack();
            AbilityCoreData coreData = coreStack.getOrDefault(
                    ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
            java.util.List<ItemStack> slotItems = coreData.items();
            if (context.abilitySlotIndex() < 0 || context.abilitySlotIndex() >= slotItems.size()) return;
            WarpTargetData stored = slotItems.get(context.abilitySlotIndex())
                    .get(ModDataComponents.WARP_TARGET_DATA.get());
            if (stored == null || stored.pos() == null || stored.dimension() == null) return;
            savedPos = stored.pos();
            savedDimension = stored.dimension();
            // Repopulate the session cache so the rest of this call and any later one is consistent.
            state.savedPos = savedPos;
            state.savedDimension = savedDimension;
        }

        boolean sameDimension = savedDimension == player.level().dimension();
        boolean crossDimUnlocked = context.powerItemCount() >= CROSS_DIM_POWER_MODULES;

        long cost;
        if (sameDimension) {
            double distance = Math.sqrt(player.blockPosition().distSqr(savedPos));
            double effectiveRange = BASE_RANGE * Math.max(1.0, context.damageMultiplier());
            if (distance > effectiveRange) {
                return; // out of range; keep the bookmark
            }
            cost = UpgradeTiers.computeFinalCost(Math.round(distance * COST_PER_BLOCK), 1.0, context.efficiencyPercent());
        } else {
            if (!crossDimUnlocked) {
                return; // cross-dimension warp not unlocked; keep the bookmark
            }
            cost = UpgradeTiers.computeFinalCost(CROSS_DIM_FIXED_COST, 1.0, context.efficiencyPercent());
        }

        if (!context.energy().consumeEnergy(cost)) {
            return; // not enough FE; keep the bookmark
        }

        ServerLevel targetLevel = player.getServer() == null ? null : player.getServer().getLevel(savedDimension);
        if (targetLevel == null) {
            return; // target dimension no longer exists
        }

        serverPlayer.teleportTo(targetLevel, savedPos.getX() + 0.5, savedPos.getY(), savedPos.getZ() + 0.5,
                java.util.Set.of(), player.getYRot(), player.getXRot());
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        spawnWarpParticles(player);

        // Bookmark deliberately kept: warping is reusable, only a fresh shift+press replaces it.
    }

    private void spawnWarpParticles(Player player) {
        if (player.level() instanceof ServerLevel arrivalLevel) {
            arrivalLevel.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1.0, player.getZ(),
                    40, 0.4, 0.7, 0.4, 0.05);
        }
    }

    /** Generic upgrades-only numbers (no bookmark knowledge); the Ability Core GUI calls
     *  {@link #liveTooltipLines} instead, so "Range" reads as "-/<max>" here. */
    @Override
    public java.util.List<net.minecraft.network.chat.Component> extraTooltipLines(AbilitySlotResolver.ExpansionStats stats) {
        double effectiveRange = BASE_RANGE * Math.max(1.0, stats.damageMultiplier());
        long maxCost = UpgradeTiers.computeFinalCost(Math.round(effectiveRange * COST_PER_BLOCK), 1.0, stats.efficiencyPercent());
        long perBlockCost = UpgradeTiers.computeFinalCost(COST_PER_BLOCK, 1.0, stats.efficiencyPercent());

        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        lines.add(net.minecraft.network.chat.Component.literal(
                "§7Power use: §f" + perBlockCost + " FE/block §7(up to §f" + maxCost + " FE §7at max range)"));
        lines.add(net.minecraft.network.chat.Component.literal(
                "§7Range: §f-/" + Math.round(effectiveRange) + " blocks"));

        long crossDimCost = UpgradeTiers.computeFinalCost(CROSS_DIM_FIXED_COST, 1.0, stats.efficiencyPercent());
        lines.add(net.minecraft.network.chat.Component.literal(
                "§7Cross-dimension (" + CROSS_DIM_POWER_MODULES + " power modules): §f" + crossDimCost + " FE flat"));
        return lines;
    }

    /** Bookmark-aware counterpart of {@link #extraTooltipLines}: reads the warp module item's
     *  synced {@link WarpTargetData} and shows the live cost/distance. AbilityCoreScreen skips its
     *  generic "Power use" line for Warp so this is the only one shown. */
    public java.util.List<net.minecraft.network.chat.Component> liveTooltipLines(
            AbilitySlotResolver.ExpansionStats stats, ItemStack warpItem, Player viewer) {
        double effectiveRange = BASE_RANGE * Math.max(1.0, stats.damageMultiplier());
        boolean crossDimUnlocked = stats.powerItemCount() >= CROSS_DIM_POWER_MODULES;

        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();

        WarpTargetData target = warpItem.get(ModDataComponents.WARP_TARGET_DATA.get());
        if (target == null) {
            long perBlockCost = UpgradeTiers.computeFinalCost(COST_PER_BLOCK, 1.0, stats.efficiencyPercent());
            long maxCost = UpgradeTiers.computeFinalCost(Math.round(effectiveRange * COST_PER_BLOCK), 1.0, stats.efficiencyPercent());
            lines.add(net.minecraft.network.chat.Component.literal(
                    "§7Power use: §f" + perBlockCost + " FE/block §7(up to §f" + maxCost + " FE §7at max range)"));
            lines.add(net.minecraft.network.chat.Component.literal(
                    "§7Range: §f-/" + Math.round(effectiveRange) + " blocks"));
            if (crossDimUnlocked) {
                long crossDimCost = UpgradeTiers.computeFinalCost(CROSS_DIM_FIXED_COST, 1.0, stats.efficiencyPercent());
                lines.add(net.minecraft.network.chat.Component.literal(
                        "§7Cross-dimension: §f" + crossDimCost + " FE flat"));
            }
            lines.add(net.minecraft.network.chat.Component.literal("§7No location bookmarked (shift+click to set one)"));
            return lines;
        }

        boolean sameDimension = target.dimension() == viewer.level().dimension();
        if (sameDimension) {
            double distance = Math.sqrt(viewer.blockPosition().distSqr(target.pos()));
            if (distance > effectiveRange) {
                lines.add(net.minecraft.network.chat.Component.literal("§7Power use: §c(out of range)"));
                lines.add(net.minecraft.network.chat.Component.literal(
                        "§7Range: §c" + Math.round(distance) + "§7/§f" + Math.round(effectiveRange) + " blocks"));
            } else {
                long cost = UpgradeTiers.computeFinalCost(Math.round(distance * COST_PER_BLOCK), 1.0, stats.efficiencyPercent());
                lines.add(net.minecraft.network.chat.Component.literal(
                        "§7Power use: §f" + cost + " FE §7(to bookmarked location)"));
                lines.add(net.minecraft.network.chat.Component.literal(
                        "§7Range: §f" + Math.round(distance) + "§7/§f" + Math.round(effectiveRange) + " blocks"));
            }
        } else if (crossDimUnlocked) {
            long cost = UpgradeTiers.computeFinalCost(CROSS_DIM_FIXED_COST, 1.0, stats.efficiencyPercent());
            lines.add(net.minecraft.network.chat.Component.literal(
                    "§7Power use: §f" + cost + " FE §7(different dimension)"));
            lines.add(net.minecraft.network.chat.Component.literal("§7Range: §7- §7(different dimension)"));
        } else {
            lines.add(net.minecraft.network.chat.Component.literal(
                    "§7Power use: §cdifferent dimension, cross-dim not unlocked"));
            lines.add(net.minecraft.network.chat.Component.literal("§7Range: §7- §7(different dimension)"));
        }
        return lines;
    }
}
