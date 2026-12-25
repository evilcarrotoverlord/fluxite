package com.fluxite.registry;

import com.fluxite.entity.DroneEntity;
import com.fluxite.entity.FluxiteConstructEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, "fluxite");

    public static final DeferredHolder<EntityType<?>, EntityType<DroneEntity>> DRONE =
            ENTITY_TYPES.register("drone", () -> EntityType.Builder.<DroneEntity>of(DroneEntity::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f)
                    .noSave()
                    .noSummon()
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build("drone"));

    public static final DeferredHolder<EntityType<?>, EntityType<FluxiteConstructEntity>> FLUXITE_CONSTRUCT =
            ENTITY_TYPES.register("fluxite_construct", () -> EntityType.Builder
                    .<FluxiteConstructEntity>of(FluxiteConstructEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 2.0f)
                    .eyeHeight(1.75f)
                    .clientTrackingRange(8)
                    .build("fluxite_construct"));

    public static void register(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
    }

    private ModEntityTypes() {}
}
