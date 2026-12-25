package com.fluxite.registry;

import com.fluxite.block.AnomalyBlockEntity;
import com.fluxite.block.FluxiteAssemblerBlockEntity;
import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.block.FluxiteCableBlockEntity;
import com.fluxite.block.FluxiteLampBlockEntity;
import com.fluxite.block.FluxiteOreBlockEntity;
import com.fluxite.block.FluxmeterBlockEntity;
import com.fluxite.block.GeneratorBlockEntity;
import com.fluxite.block.SolarGeneratorBlockEntity;
import com.fluxite.block.BaseCapacitorBlockEntity;
import com.fluxite.block.CollectorExtenderBlockEntity;
import com.fluxite.block.InfusedCapacitorBlockEntity;
import com.fluxite.block.SynapticCapacitorBlockEntity;
import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.block.TransformerBlockEntity;
import com.fluxite.block.DysonTerminalBlockEntity;
import com.fluxite.block.HeaterBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "fluxite");

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OreAssemblerBlockEntity>> ORE_ASSEMBLER =
            BLOCK_ENTITY_TYPES.register("ore_assembler", () -> BlockEntityType.Builder.of(
                    OreAssemblerBlockEntity::new, ModBlocks.ORE_ASSEMBLER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluxiteAssemblerBlockEntity>> FLUXITE_ASSEMBLER =
            BLOCK_ENTITY_TYPES.register("fluxite_assembler", () -> BlockEntityType.Builder.of(
                    FluxiteAssemblerBlockEntity::new, ModBlocks.FLUXITE_ASSEMBLER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluxiteOreBlockEntity>> FLUXITE_ORE_BE =
            BLOCK_ENTITY_TYPES.register("fluxite_ore", () -> BlockEntityType.Builder.of(
                    FluxiteOreBlockEntity::new, ModBlocks.FLUXITE_ORE.get(), ModBlocks.DEEPSLATE_FLUXITE_ORE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolarGeneratorBlockEntity>> SOLAR_GENERATOR =
            BLOCK_ENTITY_TYPES.register("fluxite_solar_generator", () -> BlockEntityType.Builder.of(
                    SolarGeneratorBlockEntity::new, ModBlocks.SOLAR_GENERATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GeneratorBlockEntity>> GENERATOR =
            BLOCK_ENTITY_TYPES.register("fluxite_generator", () -> BlockEntityType.Builder.of(
                    GeneratorBlockEntity::new, ModBlocks.GENERATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluxiteCableBlockEntity>> FLUXITE_CABLE =
            BLOCK_ENTITY_TYPES.register("fluxite_cable", () -> BlockEntityType.Builder.of(
                    FluxiteCableBlockEntity::new, ModBlocks.FLUXITE_CABLE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluxiteBatteryBlockEntity>> FLUXITE_BATTERY =
            BLOCK_ENTITY_TYPES.register("fluxite_battery", () -> BlockEntityType.Builder.of(
                    FluxiteBatteryBlockEntity::new, ModBlocks.FLUXITE_BATTERY.get()).build(null));

    // ─── Railgun (merged in from the standalone "fluxiterg" addon) ─────────────

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RailgunBlockEntity>> RAILGUN_BE =
            BLOCK_ENTITY_TYPES.register("railgun", () -> BlockEntityType.Builder.of(
                    RailgunBlockEntity::new, ModBlocks.RAILGUN.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReceiverBlockEntity>> RECEIVER_BE =
            BLOCK_ENTITY_TYPES.register("receiver", () -> BlockEntityType.Builder.of(
                    ReceiverBlockEntity::new, ModBlocks.RECEIVER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BaseCapacitorBlockEntity>> CAPACITOR_BE =
            BLOCK_ENTITY_TYPES.register("capacitor", () -> BlockEntityType.Builder.of(
                    BaseCapacitorBlockEntity::new, ModBlocks.CAPACITOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InfusedCapacitorBlockEntity>> INFUSED_CAPACITOR_BE =
            BLOCK_ENTITY_TYPES.register("infused_capacitor", () -> BlockEntityType.Builder.of(
                    InfusedCapacitorBlockEntity::new, ModBlocks.INFUSED_CAPACITOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SynapticCapacitorBlockEntity>> SYNAPTIC_CAPACITOR_BE =
            BLOCK_ENTITY_TYPES.register("synaptic_capacitor", () -> BlockEntityType.Builder.of(
                    SynapticCapacitorBlockEntity::new, ModBlocks.SYNAPTIC_CAPACITOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CollectorExtenderBlockEntity>> EXTENDER_BE =
            BLOCK_ENTITY_TYPES.register("collector_extender", () -> BlockEntityType.Builder.of(
                    CollectorExtenderBlockEntity::new, ModBlocks.COLLECTOR_EXTENDER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DysonTerminalBlockEntity>> DYSON_TERMINAL_BE =
            BLOCK_ENTITY_TYPES.register("dyson_terminal", () -> BlockEntityType.Builder.of(
                    DysonTerminalBlockEntity::new, ModBlocks.DYSON_TERMINAL.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TransformerBlockEntity>> TRANSFORMER_BE =
            BLOCK_ENTITY_TYPES.register("transformer", () -> BlockEntityType.Builder.of(
                    TransformerBlockEntity::new, ModBlocks.TRANSFORMER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.fluxite.block.CrystallizedResidueBlockEntity>> CRYSTALLIZED_RESIDUE_BE =
            BLOCK_ENTITY_TYPES.register("crystallized_residue", () -> BlockEntityType.Builder.of(
                    com.fluxite.block.CrystallizedResidueBlockEntity::new, ModBlocks.CRYSTALLIZED_RESIDUE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.fluxite.block.ResidueExtractorBlockEntity>> RESIDUE_EXTRACTOR_BE =
            BLOCK_ENTITY_TYPES.register("residue_extractor", () -> BlockEntityType.Builder.of(
                    com.fluxite.block.ResidueExtractorBlockEntity::new, ModBlocks.RESIDUE_EXTRACTOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeaterBlockEntity>> HEATER_BE =
            BLOCK_ENTITY_TYPES.register("heater", () -> BlockEntityType.Builder.of(
                    HeaterBlockEntity::new, ModBlocks.HEATER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluxiteLampBlockEntity>> FLUXITE_LAMP_BE =
            BLOCK_ENTITY_TYPES.register("fluxite_lamp", () -> BlockEntityType.Builder.of(
                    FluxiteLampBlockEntity::new,
                    ModBlocks.lamps().stream()
                            .map(net.neoforged.neoforge.registries.DeferredBlock::get)
                            .toArray(net.minecraft.world.level.block.Block[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluxmeterBlockEntity>> FLUXMETER_BE =
            BLOCK_ENTITY_TYPES.register("fluxmeter", () -> BlockEntityType.Builder.of(
                    FluxmeterBlockEntity::new, ModBlocks.FLUXMETER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.fluxite.block.FluxiteContainerBlockEntity>> FLUXITE_CONTAINER =
            BLOCK_ENTITY_TYPES.register("fluxite_container", () -> BlockEntityType.Builder.of(
                    com.fluxite.block.FluxiteContainerBlockEntity::new, ModBlocks.FLUXITE_CONTAINER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.fluxite.block.FluxiteFurnaceBlockEntity>> FLUXITE_FURNACE =
            BLOCK_ENTITY_TYPES.register("fluxite_furnace", () -> BlockEntityType.Builder.of(
                    com.fluxite.block.FluxiteFurnaceBlockEntity::new, ModBlocks.FLUXITE_FURNACE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AnomalyBlockEntity>> ANOMALY_BLOCK_BE =
            BLOCK_ENTITY_TYPES.register("anomaly_block", () -> BlockEntityType.Builder.of(
                    AnomalyBlockEntity::new, ModBlocks.ANOMALY_BLOCK.get()).build(null));

    public static void register(IEventBus modBus) {
        BLOCK_ENTITY_TYPES.register(modBus);
    }

    private ModBlockEntities() {}
}
