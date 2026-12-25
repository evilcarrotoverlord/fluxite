package com.fluxite.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Camera kick for the construct's meteor landing. */
public final class ConstructImpactShake {

    private ConstructImpactShake() {}

    public static void shake(Entity source) {
        var player = Minecraft.getInstance().player;
        if (player != null) OrbitalLaserShake.impact(player.distanceToSqr(source));
    }
}
