package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.ability.AbilitySlotResolver;
import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.data.UpgradeTiers;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Optional;

/** Drives the orbital laser's two-stage key: one press highlights whatever the crosshair is on
 *  and arms a 5s window, a second press locks that block in and fires the shot. The key only
 *  responds while a Dyson Laser Control Module is slotted in a carried Fluxite Core, resolved
 *  the same way the server's per-tick loop resolves it (AbilitySlotResolver), so the client
 *  agrees with the server about whether the module is even present.
 *
 *  <p>The highlighted block is re-read from the vanilla hit result every tick while armed, which
 *  is what makes the outline follow the crosshair as the player walks. Firing takes the block
 *  under the crosshair at the moment of the second press, not the one that was first highlighted. */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class ClientOrbitalLaserInput {

    private ClientOrbitalLaserInput() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null) return;

        if (minecraft.screen != null) {
            // A GUI steals input, so don't leave an outline ticking behind a menu.
            OrbitalLaserClientState.disarm();
            return;
        }

        long gameTime = minecraft.level.getGameTime();
        OrbitalLaserClientState.pruneShots(gameTime);
        OrbitalLaserClientState.expireIfStale(gameTime);

        boolean pressed = false;
        while (ModKeyMappings.ORBITAL_LASER.consumeClick()) {
            pressed = true;
        }
        if (!pressed) return;

        Optional<AbilitySlotResolver.Resolved> module = findSlottedModule(player);
        if (module.isEmpty()) return;

        if (OrbitalLaserClientState.phase() == OrbitalLaserClientState.Phase.IDLE) {
            BlockPos looked = lookedAtBlock(minecraft);
            if (looked == null) return; // nothing under the crosshair - stay idle
            OrbitalLaserClientState.arm(looked, gameTime);
            player.displayClientMessage(Component.translatable("fluxite.orbital_laser.targeting"), true);
            return;
        }

        // Second press: fire at whatever is under the crosshair right now.
        BlockPos locked = lookedAtBlock(minecraft);
        OrbitalLaserClientState.disarm();
        if (locked == null) return;

        int powerUpgrades = module.get().context().powerItemCount();
        OrbitalLaserClientState.addShot(locked, gameTime,
                OrbitalLaserAbility.maxWidth(powerUpgrades),
                DysonSphereClientCache.colorOf(player.getUUID()),
                (gameTime % 360) / 60.0F);
    }

    /** The first ability slot holding a Dyson Laser Control Module, if the player has one. */
    private static Optional<AbilitySlotResolver.Resolved> findSlottedModule(Player player) {
        for (int slot = 0; slot < UpgradeTiers.ABILITY_SLOT_COUNT; slot++) {
            Optional<AbilitySlotResolver.Resolved> resolved = AbilitySlotResolver.resolve(player, slot);
            if (resolved.isPresent() && resolved.get().ability() instanceof OrbitalLaserAbility) {
                return resolved;
            }
        }
        return Optional.empty();
    }

    private static BlockPos lookedAtBlock(Minecraft minecraft) {
        if (minecraft.hitResult instanceof BlockHitResult blockHit
                && blockHit.getType() == HitResult.Type.BLOCK) {
            return blockHit.getBlockPos();
        }
        return null;
    }
}