package com.fluxite.ability;

import com.fluxite.item.ResistorNodeItem;
import com.fluxite.network.BlinkLinePayload;
import com.fluxite.network.MarkedEntityPayload;
import com.fluxite.registry.ModAttachments;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Fluxite Blink Strike (DBZ flash-step): 1st press locks onto the entity in the crosshair
 *  (32 blocks), 2nd press teleports you 1 block from it and orbit-locks you facing it for
 *  1s - turning the mouse orbits you around the target so you keep facing it. Attacking
 *  during the lock punches the target away (knockback 2 + power tier) AND disconnects the
 *  player from the lock - the orbital follow stops (you stay put) but the mark and the
 *  remaining teleports survive, so you can teleport->hit->teleport->hit through the whole
 *  chain (none=1, I=2, II=3, III=4). After the last teleport the combo ends. A Resistor
 *  Node on the target fully refuses the lock. A 60s cooldown gates
 *  starting a new lock-on chain (chain teleports stay usable while one is open). */
public class FluxiteBlinkStrikeAbility implements Ability {

    public static final double BASE_MARK_RANGE = 32.0; // lock-on AND keep-lock range
    public static final double ORBIT_DISTANCE = 1.0;   // stand 1 block off the target
    public static final int ORBIT_TICKS = 20;          // 1s lock
    public static final long COOLDOWN_TICKS = 1200;    // 1 minute
    private static final long BASE_COST = 6000L;
    private static final double PUNCH_BASE = 2.0;      // knockback 2, +1 per power tier

    public static int teleportsFor(int powerTier) {
        return 2 + Math.max(-1, powerTier); // none=1, I=2, II=3, III=4
    }

    public static double punchKnockbackFor(int powerTier) {
        return PUNCH_BASE + Math.max(0, powerTier);
    }

    @Override
    public long baseActivationCost() {
        return BASE_COST;
    }

    @Override
    public void tick(Player player, AbilityContext context) {
        BlinkStrikePlayerState state = player.getData(ModAttachments.BLINK_STRIKE_STATE.get());
        if (state.markedEntity == null) return;

        Entity marked = findByUuid(player.level(), state.markedEntity);
        if (marked == null || !marked.isAlive() || marked.distanceTo(player) > BASE_MARK_RANGE) {
            clearLock(player, state); // left 32-block range / target gone - drop the lock
            return;
        }

        if (state.lockedTicks > 0) {
            state.lockedTicks--;
            teleportBeside(player, marked); // mouse turn orbits us so we always face it
        } else if (state.teleportsRemaining <= 0) {
            clearLock(player, state); // chain spent and lock expired - don't leave a stuck cone
        }
    }

    @Override
    public void onActivate(Player player, AbilityContext context, boolean shiftHeld) {
        if (player.level().isClientSide) return;
        BlinkStrikePlayerState state = player.getData(ModAttachments.BLINK_STRIKE_STATE.get());

        // Shift+press breaks any lock early; marking stays free and this never starts the cooldown.
        if (shiftHeld) {
            clearLock(player, state);
            return;
        }
        if (state.lockedTicks > 0) return; // busy orbiting - ignore further presses

        long now = player.level().getGameTime();
        boolean inCombo = state.markedEntity != null && state.teleportsRemaining > 0;
        if (!inCombo && now < state.readyTick) {
            long leftSec = (state.readyTick - now + 19) / 20;
            player.displayClientMessage(Component.translatable("fluxite.tooltip.blink_cooldown", leftSec), true);
            return; // 60s cooldown between lock-on chains
        }

        Entity marked = state.markedEntity == null ? null : findByUuid(player.level(), state.markedEntity);
        if (marked == null || !marked.isAlive() || marked.distanceTo(player) > BASE_MARK_RANGE) {
            clearLock(player, state);
            marked = null;
        }

        if (marked == null) {
            // 1st press: lock onto whatever is in the crosshair.
            Entity target = raycastEntity(player, BASE_MARK_RANGE);
            if (target == null) return;
            if (resistedByResistor(target, context.powerTier())) return; // a Resistor Node defends it
            state.markedEntity = target.getUUID();
            state.teleportsRemaining = teleportsFor(context.powerTier());
            sendLockUpdate(player, target.getId());
            return;
        }

        // 2nd press: teleport + orbit-lock 1 block off the target, rotation untouched.
        if (resistedByResistor(marked, context.powerTier())) { // victim may have equipped one since
            clearLock(player, state);
            return;
        }
        if (!context.tryActivate(this)) return; // not enough FE - the lock stays until charged

        Vec3 from = player.position();
        teleportBeside(player, marked);
        if (player instanceof ServerPlayer sp) {
            BlinkLinePayload.play(sp.serverLevel(), from, sp, false);
            BlinkLinePayload.play(sp.serverLevel(), sp.position(), sp, true);
        }
        state.lockedTicks = ORBIT_TICKS;
        state.teleportsRemaining--;
        state.punchKnockback = punchKnockbackFor(context.powerTier());
        state.readyTick = now + COOLDOWN_TICKS;
    }

    /** Places the player 1 block from the target "behind" its own look direction, so the
     *  player faces the target. Re-affirms the current yRot/xRot (the mouse owns rotation);
     *  connection.teleport is the authoritative server->client player move. */
    private static void teleportBeside(Player player, Entity target) {
        Vec3 targetPos = target.position();
        double rad = Math.toRadians(player.getYRot());
        Vec3 forward = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.teleport(
                    targetPos.x - forward.x * ORBIT_DISTANCE, targetPos.y, targetPos.z - forward.z * ORBIT_DISTANCE,
                    player.getYRot(), player.getXRot());
        }
    }

    /** Breaks the lock but never the cooldown - the clock keeps running so the next chain
     *  can't start instantly after a punish. */
    public static void clearLock(Player player, BlinkStrikePlayerState state) {
        state.markedEntity = null;
        state.lockedTicks = 0;
        state.teleportsRemaining = 0;
        sendLockUpdate(player, -1);
    }

    /** A punch just landed: drop the orbital follow immediately (the player is free where
     *  they stand) but KEEP the mark and the remaining teleports so the chain continues on
     *  the next press. When the chain was already spent, the next tick's clearLock finishes
     *  the combo. */
    public static void disengageOrbit(BlinkStrikePlayerState state) {
        state.lockedTicks = 0;
    }

    /** A player wearing a Resistor Node of tier >= our power tier fully refuses the lock.
     *  Mobs have no defense slot. */
    private static boolean resistedByResistor(Entity target, int powerTier) {
        if (target instanceof ServerPlayer targetPlayer) {
            int resistorTier = ResistorNodeItem.findTier(targetPlayer);
            return resistorTier != -1 && powerTier <= resistorTier;
        }
        return false;
    }

    public static void sendLockUpdate(Player player, int entityId) {
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, new MarkedEntityPayload(entityId));
        }
    }

    private static Entity findByUuid(Level level, UUID id) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getEntity(id);
        }
        return null;
    }

    private static Entity raycastEntity(Player player, double maxDistance) {
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(maxDistance));
        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(maxDistance)).inflate(1.0, 1.0, 1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, searchBox,
                e -> e instanceof LivingEntity && e.isAlive() && e != player && !e.isSpectator(),
                maxDistance * maxDistance);
        return hit != null ? hit.getEntity() : null;
    }

    @Override
    public List<Component> extraTooltipLines(AbilitySlotResolver.ExpansionStats stats) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("fluxite.tooltip.blink_slot_1", teleportsFor(stats.powerTier())));
        lines.add(Component.translatable("fluxite.tooltip.blink_slot_2", String.format("%.1f", punchKnockbackFor(stats.powerTier()))));
        lines.add(Component.translatable("fluxite.tooltip.blink_slot_3"));
        return lines;
    }
}