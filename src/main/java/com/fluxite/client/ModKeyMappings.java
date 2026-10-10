package com.fluxite.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The 4 rebindable ability-slot keybinds (defaults H/J/K/L, "Fluxite" category). */
public final class ModKeyMappings {

    private static final String CATEGORY = "key.categories.fluxite";

    public static final KeyMapping ABILITY_SLOT_1 = new KeyMapping(
            "key.fluxite.ability_slot_1", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    public static final KeyMapping ABILITY_SLOT_2 = new KeyMapping(
            "key.fluxite.ability_slot_2", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY);

    public static final KeyMapping ABILITY_SLOT_3 = new KeyMapping(
            "key.fluxite.ability_slot_3", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);

    public static final KeyMapping ABILITY_SLOT_4 = new KeyMapping(
            "key.fluxite.ability_slot_4", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, CATEGORY);

    public static final KeyMapping[] ABILITY_SLOTS = {
            ABILITY_SLOT_1, ABILITY_SLOT_2, ABILITY_SLOT_3, ABILITY_SLOT_4
    };

    /** Two-stage orbital laser: press once to highlight the block under the crosshair, press
     *  again to lock it in and fire. Only does anything while a Dyson Laser Control Module is
     *  slotted in a Fluxite Core. */
    public static final KeyMapping ORBITAL_LASER = new KeyMapping(
            "key.fluxite.orbital_laser", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);

    private ModKeyMappings() {}

    public static void register(RegisterKeyMappingsEvent event) {
        for (KeyMapping mapping : ABILITY_SLOTS) {
            event.register(mapping);
        }
        event.register(ORBITAL_LASER);
    }
}
