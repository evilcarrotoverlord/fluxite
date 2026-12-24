package com.fluxite.registry;

import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.AbilityModuleData;
import com.fluxite.data.BatteryData;
import com.fluxite.data.MachineContentsData;
import com.fluxite.data.WarpTargetData;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.component.DataComponentType;

public final class ModDataComponents {

    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENT_TYPES =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "fluxite");

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AbilityCoreData>> ABILITY_CORE_DATA =
            DATA_COMPONENT_TYPES.register("ability_core_data", () -> DataComponentType.<AbilityCoreData>builder()
                    .persistent(AbilityCoreData.CODEC)
                    .networkSynchronized(AbilityCoreData.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BatteryData>> BATTERY_DATA =
            DATA_COMPONENT_TYPES.register("battery_data", () -> DataComponentType.<BatteryData>builder()
                    .persistent(BatteryData.CODEC)
                    .networkSynchronized(BatteryData.STREAM_CODEC)
                    .build());

    /** Inventory + energy carried by an assembler / ore assembler / solar generator block item. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<MachineContentsData>> MACHINE_CONTENTS =
            DATA_COMPONENT_TYPES.register("machine_contents", () -> DataComponentType.<MachineContentsData>builder()
                    .persistent(MachineContentsData.CODEC)
                    .networkSynchronized(MachineContentsData.STREAM_CODEC)
                    .build());

    /** A module item's own 3 expansion-slot upgrades - see {@link AbilityModuleData}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AbilityModuleData>> ABILITY_MODULE_DATA =
            DATA_COMPONENT_TYPES.register("ability_module_data", () -> DataComponentType.<AbilityModuleData>builder()
                    .persistent(AbilityModuleData.CODEC)
                    .networkSynchronized(AbilityModuleData.STREAM_CODEC)
                    .build());

    /** Warp bookmark synced on the core so its GUI tooltip can price a warp right now
     *  (see {@link WarpTargetData}). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<WarpTargetData>> WARP_TARGET_DATA =
            DATA_COMPONENT_TYPES.register("warp_target_data", () -> DataComponentType.<WarpTargetData>builder()
                    .persistent(WarpTargetData.CODEC)
                    .networkSynchronized(WarpTargetData.STREAM_CODEC)
                    .build());

    /** A Crystallized Residue's contents. Persisted in full; synced to clients as a summary only. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.fluxite.data.ResiduePayload>> RESIDUE_PAYLOAD =
            DATA_COMPONENT_TYPES.register("residue_payload", () -> DataComponentType.<com.fluxite.data.ResiduePayload>builder()
                    .persistent(com.fluxite.data.ResiduePayload.CODEC)
                    .networkSynchronized(com.fluxite.data.ResiduePayload.STREAM_CODEC)
                    .build());

    public static void register(IEventBus modBus) {
        DATA_COMPONENT_TYPES.register(modBus);
    }

    private ModDataComponents() {}
}
