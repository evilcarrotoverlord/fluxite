package com.fluxite.ability;

import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Ability item -> behaviour. Populated in FluxiteMod's common setup. */
public final class AbilityRegistry {

    private static final Map<Item, Ability> REGISTRY = new HashMap<>();

    private AbilityRegistry() {}

    public static void register(Item abilityItem, Ability ability) {
        REGISTRY.put(abilityItem, ability);
    }

    public static Optional<Ability> get(Item abilityItem) {
        return Optional.ofNullable(REGISTRY.get(abilityItem));
    }

    public static boolean isAbilityItem(Item item) {
        return REGISTRY.containsKey(item);
    }
}
