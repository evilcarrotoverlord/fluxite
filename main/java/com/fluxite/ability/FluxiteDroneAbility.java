package com.fluxite.ability;

import com.fluxite.entity.DroneEntity;
import com.fluxite.registry.ModEntityTypes;
import net.minecraft.world.entity.player.Player;

/** Fluxite Drone: spawns two drones flanking the player for 5s, each independently
 *  zapping the nearest other living entity. Timing/targeting/damage live in DroneEntity.
 *  No per-player state, so activating again while drones are out just adds more. */
public class FluxiteDroneAbility implements Ability {

    private static final long BASE_COST = 5000L;

    @Override
    public long baseActivationCost() {
        return BASE_COST;
    }

    @Override
    public int baseDamage() {
        return (int) DroneEntity.BASE_DAMAGE;
    }



    @Override
    public void tick(Player player, AbilityContext context) {}

    @Override
    public void onActivate(Player player, AbilityContext context, boolean shiftHeld) {
        if (player.level().isClientSide) return;
        if (!context.tryActivate(this)) return; // not enough FE

        for (int side : new int[]{-1, 1}) {
            DroneEntity drone = new DroneEntity(ModEntityTypes.DRONE.get(), player.level());
            drone.setOwnerEntity(player);
            drone.setSide(side);
            drone.setDamageMultiplier(context.damageMultiplier());
            drone.setSpeedPercent(context.speedPercent());
            drone.repositionOnOwner(player); // avoid a frame at the world origin before its first tick()
            player.level().addFreshEntity(drone);
        }
    }
}
