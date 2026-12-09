package com.fluxite.event;

import com.fluxite.ability.AbilitySlotResolver;
import com.fluxite.ability.BlinkStrikePlayerState;
import com.fluxite.ability.FluxiteBlinkStrikeAbility;
import com.fluxite.ability.TotemPlayerState;
import com.fluxite.ability.OrbitalLaserServerShots;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.AbilityCoreEnergyStorage;
import com.fluxite.item.ResistorNodeItem;
import com.fluxite.network.TotemTriggerPacket;
import com.fluxite.registry.ModAttachments;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Per player tick: ticks each of the 4 ability slots that has both an ability item and a
 *  carried Ability Core. No core means nothing gets ticked, so there's nothing to disable. */
public final class ModEvents {

    private ModEvents() {}

    /** Fluxite-totem tuning: base values when no resistor is installed, scaled per level after. */
    private static final long TOTEM_BASE_COOLDOWN_TICKS = 2400; // 2 min
    private static final long TOTEM_COOLDOWN_PER_LEVEL_TICKS = 400; // -20s per resistor level
    private static final long TOTEM_BASE_COST = 1000; // RF
    private static final long TOTEM_COST_PER_LEVEL = 1000; // +1000 RF per resistor level

    /** Advances every orbital laser in flight so the beam damages what stands in it. Server-side
     *  because the damage has to be authoritative; the visuals are entirely client-side. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        OrbitalLaserServerShots.tick();
    }
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;

        ItemStack core = AbilitySlotResolver.findAbilityCore(player);
        if (core.isEmpty()) return;

        for (int a = 0; a < UpgradeTiers.ABILITY_SLOT_COUNT; a++) {
            AbilitySlotResolver.Resolved resolved = AbilitySlotResolver.resolve(core, a).orElse(null);
            if (resolved != null) {
                resolved.ability().tick(player, resolved.context());
            }
        }
    }

    /** Fluxite Core as an unconsumed Totem of Undying: lethal damage is cancelled when the
     *  victim carries a core anywhere (inventory or Curios) AND its stored FE covers the
     *  resistor-scaled cost. Resistor tier comes from the core's defense slot (-1 = none);
     *  level = tier + 1, so 0..3. Cooldown is tracked in a transient attachment. */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        long now = player.level().getGameTime();
        TotemPlayerState state = player.getData(ModAttachments.TOTEM_STATE);
        if (now < state.readyTick) return;

        ItemStack core = AbilitySlotResolver.findAbilityCore(player);
        if (core.isEmpty()) return;

        int level = ResistorNodeItem.findTier(player) + 1; // 0 with no node, else 1..3
        long cost = TOTEM_BASE_COST + TOTEM_COST_PER_LEVEL * level;
        if (!new AbilityCoreEnergyStorage(core).consumeEnergy(cost)) return;

        state.readyTick = now + TOTEM_BASE_COOLDOWN_TICKS - TOTEM_COOLDOWN_PER_LEVEL_TICKS * level;
        event.setCanceled(true);
        player.setHealth(1.0F);
        // The save hands out a brief grace window while the victim recovers: absorption,
        // regeneration and resistance, all level V, for 5 seconds (100 ticks).
        int graceTicks = 100;
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, graceTicks, 4));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, graceTicks, 4));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, graceTicks, 4));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new TotemTriggerPacket(player.getId(), player.getUUID()));
    }

    /** Blink Strike: an attack during the orbit-lock punches the marked target away with the
     *  stored knockback (2 + power tier) and disconnects the player from the lock - the
     *  orbital follow stops so the player is free where they stand, while the mark and the
     *  remaining teleports survive (disengageOrbit), keeping the teleport->hit->teleport->hit
     *  chain alive until it is spent. The vanilla attack damage of the swing is unaffected.
     *  Only hitting the marked target gets the bonus knockback. */
    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;

        BlinkStrikePlayerState state = player.getData(ModAttachments.BLINK_STRIKE_STATE.get());
        if (state.lockedTicks <= 0) return;

        Entity target = event.getTarget();
        if (target instanceof LivingEntity living && state.markedEntity != null
                && target.getUUID().equals(state.markedEntity) && target.isAlive()) {
            living.knockback(state.punchKnockback,
                    player.getX() - target.getX(), player.getZ() - target.getZ());
            FluxiteBlinkStrikeAbility.disengageOrbit(state);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        // Price every ore once at startup. The table is built from the loaded datapack's
        // worldgen registries, so this is the earliest point where the numbers are final, and
        // nothing downstream has to recalculate when a player inserts an ore.
        com.fluxite.data.OreYield.precomputeAll(event.getServer().registryAccess());

        // Stamp the sticky "finished frame" flag on every pixel that already qualifies. Without
        // this, a sphere built under a different frames-per-pixel requirement silently drops back
        // to drawing as sails the next time the config changes - the live test passes today, but
        // nothing in the save remembers that it ever was complete.
        var overworld = event.getServer().overworld();
        if (overworld != null) {
            int repaired = com.fluxite.data.DysonSphereSavedData.get(overworld)
                    .backfillCompletionFlags();
            if (repaired > 0) {
                com.mojang.logging.LogUtils.getLogger().info(
                        "[Fluxite] repaired completion flags on {} pixel(s)", repaired);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        // Client side, for the JEI page. The server never sees LevelEvent.Load.
        //
        // This fires from inside ClientLevel's constructor, BEFORE the worldgen registries have
        // arrived from the server, so the scan legitimately can't run yet - it returns false and
        // the table is retried the first time something actually prices an ore. Nothing here may
        // throw into the event bus, or it aborts ClientLevel construction.
        var level = event.getLevel();
        if (!level.isClientSide()) return;
        try {
            com.fluxite.data.OreYield.precomputeAll(level.registryAccess());
        } catch (RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger()
                    .debug("Fluxite: ore table deferred until worldgen registries load", e);
        }
    }

    /** A shot holds a reference to the level it was fired in, and the live-shot map is
     *  static - so anything still in flight at shutdown would carry a dead level into the next
     *  world loaded this session. Drop it all on the way out.
     *
     *  <p>ServerStoppingEvent, not ServerStoppedEvent: this removes light blocks from the world,
     *  so it has to run while the level is still valid and before it is written to disk. Handing
     *  the same calls to ServerStoppedEvent edits a level that is already being torn down, which
     *  hung the client on quit - the window went black and never closed.
     */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        com.fluxite.ability.OrbitalLaserServerShots.clearAll();
        com.fluxite.data.OreYield.invalidate();
    }
}
