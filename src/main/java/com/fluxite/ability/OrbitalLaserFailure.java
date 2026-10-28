package com.fluxite.ability;

import net.minecraft.network.chat.Component;

/** Why the server refused an orbital-laser shot. Sent back to the firing player only, so a
 *  rejected keypress explains itself instead of silently doing nothing - which is otherwise
 *  indistinguishable from aiming at nothing or having no module slotted. */
public enum OrbitalLaserFailure {

    /** The firing player has no Dyson Laser Control Module in any core ability slot. */
    NOT_SLOTTED("fluxite.orbital_laser.fail.not_slotted"),
    /** Outside the daylight window - the sun is too low to fire. */
    SUN_TOO_LOW("fluxite.orbital_laser.fail.sun_too_low"),
    /** The owner has no laser pixel at all, so the module has nothing to draw power from. */
    NO_LASER_PIXEL("fluxite.orbital_laser.fail.no_laser_pixel"),
    /** The owner has laser pixels, but their combined max laser energy pool cannot cover the
     *  cost the slotted upgrades have scaled this shot up to. */
    LASER_POOL_TOO_SMALL("fluxite.orbital_laser.fail.pool_too_small"),
    /** The module fired within the last 30 seconds and has not finished recharging. Reports the
     *  time actually remaining, not the fixed cooldown, which is a very different thing to read
     *  when you are standing there waiting on it. */
    RECHARGING("fluxite.orbital_laser.fail.recharging"),
    /** The owner's laser focuses are not banked with enough charge to pay for this shot yet. The
     *  beam draws on the focuses only, never straight off the network. */
    FOCUS_EMPTY("fluxite.orbital_laser.fail.focus_empty"),
    /** The core could not pay this slot's shot cost. */
    NOT_ENOUGH_ENERGY("fluxite.orbital_laser.fail.not_enough_energy"),
    /** Target block out of range, or in a chunk the server does not have loaded. */
    OUT_OF_RANGE("fluxite.orbital_laser.fail.out_of_range");

    private final String translationKey;

    OrbitalLaserFailure(String translationKey) {
        this.translationKey = translationKey;
    }

    public Component message() {
        return Component.translatable(translationKey);
    }

    /** For the failures whose text carries a number - the key's %s is filled in. Extra arguments
     *  on a key without a placeholder are simply ignored, so this is safe to call for any reason. */
    public Component message(int value) {
        return Component.translatable(translationKey, value);
    }
}