package com.fluxite.ability;

import com.fluxite.entity.DroneEntity;
import com.fluxite.registry.ModEntityTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Fluxite Drone: spawns two drones flanking the player for 5s, each independently
 *  zapping the nearest other living entity. Timing/targeting/damage live in DroneEntity.
 *  No per-player state, so activating again while drones are out just adds more. */
public class FluxiteDroneAbility implements Ability {

    private static final long BASE_COST = 5000L;
    private static final long COOLDOWN_TICKS = 200;        // 10 s
    private static final long HEAVY_COOLDOWN_TICKS = 1200; // 1 min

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
        boolean heavy = shiftHeld; // the client sends "key held" here for this module
        String key = heavy ? "fluxiteDroneHeavyReadyAt" : "fluxiteDroneReadyAt";
        long cooldown = heavy ? HEAVY_COOLDOWN_TICKS : COOLDOWN_TICKS;
        // PlayerPersisted survives death, so dying does not reset the cooldown.
        CompoundTag saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        long now = player.level().getGameTime();
        long left = saved.getLong(key) - now;
        if (left > 0 && left <= cooldown) {
            player.displayClientMessage(Component.translatable(
                    heavy ? "fluxite.drone.heavy_cooldown" : "fluxite.drone.cooldown", (left + 19) / 20), true);
            return;
        }
        if (!context.tryActivate(this)) return; // not enough FE
        saved.putLong(key, now + cooldown);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, saved);

        for (int side : new int[]{-1, 1}) {
            DroneEntity drone = new DroneEntity(ModEntityTypes.DRONE.get(), player.level());
            drone.setOwnerEntity(player);
            drone.setSide(side);
            drone.setHeavy(heavy);
            drone.setDamageMultiplier(context.damageMultiplier());
            drone.setSpeedPercent(context.speedPercent());
            drone.repositionOnOwner(player); // avoid a frame at the world origin before its first tick()
            player.level().addFreshEntity(drone);
        }
    }
}
