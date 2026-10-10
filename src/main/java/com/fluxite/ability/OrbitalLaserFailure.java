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
}