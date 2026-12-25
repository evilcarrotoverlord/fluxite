package com.fluxite.registry;

import com.fluxite.FluxiteMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/** The mod's damage types.
 *
 *  <p>Defined as data files under {@code data/fluxite/damage_type/} rather than in code, since
 *  1.19.4 they are data-driven: the JSON carries the death message id, the exhaustion and -
 *  importantly - the damage scaling, which is what decides whether armour applies at all. */
public final class ModDamageTypes {

    /** The orbital laser. Scaling mirrors vanilla lightning exactly ("whenCausedByLava"), so the
     *  beam cuts through armour and resistances rather than being reduced by them. A dedicated
     *  type rather than a generic one mainly so the death is named and attributed properly. */
    public static final ResourceKey<DamageType> ORBITAL_LASER =
            ResourceKey.create(Registries.DAMAGE_TYPE,
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser"));

    /** The Fluxite Construct's lasers. */
    public static final ResourceKey<DamageType> CONSTRUCT_LASER =
            ResourceKey.create(Registries.DAMAGE_TYPE,
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "construct_laser"));

    private ModDamageTypes() {}

    public static DamageSource constructLaser(ServerLevel level, Entity attacker) {
        return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(CONSTRUCT_LASER), attacker);
    }

    /** A fresh source for the orbital laser. Resolved through the level's registry so the data
     *  file is actually read rather than hard-coded here.
     *
     *  <p>{@code attacker} matters and must not be dropped. {@code EnderDragon#hurt} gates its
     *  whole "this really hurts you" path on
     *  {@code DamageTypeTags.ALWAYS_HURTS_ENDER_DRAGONS AND source.getEntity() != null} - a source
     *  with no entity attached fails that null check and is refused even when the damage type is
     *  tagged. Passing the firer is what actually lets the beam hurt the dragon; the tag alone does
     *  nothing. */
    public static DamageSource orbitalLaser(ServerLevel level, @Nullable Entity attacker) {
        // lookupOrThrow hands back a RegistryLookup, and its getOrThrow already yields the
        // Holder<DamageType> the DamageSource constructor wants.
        HolderLookup.RegistryLookup<DamageType> types =
                level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
        return new DamageSource(types.getOrThrow(ORBITAL_LASER), attacker);
    }
}