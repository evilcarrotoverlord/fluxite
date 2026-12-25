package com.fluxite.registry;

import com.fluxite.block.AnomalyBlock;
import com.fluxite.block.FluxiteAssemblerBlock;
import com.fluxite.block.OreAssemblerBlock;
import com.fluxite.block.FluxiteBatteryBlock;
import com.fluxite.block.FluxiteCableBlock;
import com.fluxite.block.FluxiteLampBlock;
import com.fluxite.block.FluxiteOreBlock;
import com.fluxite.block.FluxmeterBlock;
import com.fluxite.block.GeneratorBlock;
import com.fluxite.block.SolarGeneratorBlock;
import com.fluxite.block.BaseCapacitorBlock;
import com.fluxite.block.CollectorExtenderBlock;
import com.fluxite.block.InfusedCapacitorBlock;
import com.fluxite.block.SynapticCapacitorBlock;
import com.fluxite.block.RailgunBlock;
import com.fluxite.block.ReceiverBlock;
import com.fluxite.block.TransformerBlock;
import com.fluxite.block.DysonTerminalBlock;
import com.fluxite.block.HeaterBlock;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

public final class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("fluxite");

    public static final DeferredBlock<OreAssemblerBlock> ORE_ASSEMBLER =
            BLOCKS.register("ore_assembler", () -> new OreAssemblerBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(4.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            .noOcclusion()));

    public static final DeferredBlock<FluxiteAssemblerBlock> FLUXITE_ASSEMBLER =
            BLOCKS.register("fluxite_assembler", () -> new FluxiteAssemblerBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(4.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            // The GeckoLib model doesn't fill a full cube; without this the block counts
                            // as a solid opaque cube, causing dark shading and culled neighbours.
                            .noOcclusion()));

    public static final DeferredBlock<SolarGeneratorBlock> SOLAR_GENERATOR =
            BLOCKS.register("fluxite_solar_generator", () -> new SolarGeneratorBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_BLUE)
                            .strength(3.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            // The GeckoLib panel doesn't fill a full cube; without this it counts
                            // as a solid opaque cube, causing dark shading and culled neighbours.
                            .noOcclusion()));

    public static final DeferredBlock<GeneratorBlock> GENERATOR =
            BLOCKS.register("fluxite_generator", () -> new GeneratorBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_BLUE)
                            .strength(3.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            // The GeckoLib engine doesn't fill a full cube; without this it counts
                            // as a solid opaque cube, causing dark shading and culled neighbours.
                            .noOcclusion()));

    public static final DeferredBlock<FluxiteCableBlock> FLUXITE_CABLE =
            BLOCKS.register("fluxite_cable", () -> new FluxiteCableBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(2.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            // cable.geo.json only fills the strut arms, not a full cube.
                            .noOcclusion()));

    public static final DeferredBlock<FluxiteBatteryBlock> FLUXITE_BATTERY =
            BLOCKS.register("fluxite_battery", () -> new FluxiteBatteryBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_PURPLE)
                            .strength(4.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            // battery.geo.json is a modular frame, not a full cube.
                            .noOcclusion()));

    public static final DeferredBlock<FluxmeterBlock> FLUXMETER =
            BLOCKS.register("fluxmeter", () -> new FluxmeterBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_CYAN)
                            .strength(3.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            // fluxmeter.geo.json is a frame + thin side plates, not a full cube.
                            .noOcclusion()));

    // ─── Railgun (merged in from the standalone "fluxiterg" addon) ─────────────

    public static final DeferredBlock<RailgunBlock> RAILGUN =
            BLOCKS.register("railgun", () -> new RailgunBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)
                    // The GeckoLib model doesn't fill a full cube; without this the block still
                    // counts as a solid opaque cube, causing dark shading and culled neighbours.
                    .noOcclusion()));

    public static final DeferredBlock<ReceiverBlock> RECEIVER =
            BLOCKS.register("receiver", () -> new ReceiverBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(3.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final DeferredBlock<BaseCapacitorBlock> CAPACITOR =
            BLOCKS.register("capacitor", () -> new BaseCapacitorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW)
                    .strength(4.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)));

    public static final DeferredBlock<InfusedCapacitorBlock> INFUSED_CAPACITOR =
            BLOCKS.register("infused_capacitor", () -> new InfusedCapacitorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW)
                    .strength(4.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)));

    public static final DeferredBlock<SynapticCapacitorBlock> SYNAPTIC_CAPACITOR =
            BLOCKS.register("synaptic_capacitor", () -> new SynapticCapacitorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(4.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)));

    public static final DeferredBlock<CollectorExtenderBlock> COLLECTOR_EXTENDER =
            BLOCKS.register("collector_extender", () -> new CollectorExtenderBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(3.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)
                    // Same as RAILGUN: collector_extender.geo.json doesn't fill the full cube.
                    .noOcclusion()));

    public static final DeferredBlock<DysonTerminalBlock> DYSON_TERMINAL =
            BLOCKS.register("dyson_terminal", () -> new DysonTerminalBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(3.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)));

    public static final DeferredBlock<TransformerBlock> TRANSFORMER =
            BLOCKS.register("transformer", () -> new TransformerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE)
                    .strength(4.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)
                    // Same as the capacitor: its geo model doesn't fill the full cube.
                    .noOcclusion()));

    public static final Map<DyeColor, DeferredBlock<FluxiteLampBlock>> LAMPS = new EnumMap<>(DyeColor.class);

    public static final DeferredBlock<FluxiteLampBlock> FLUXITE_LAMP =
            registerLamp("fluxite_lamp", DyeColor.CYAN);

    static {
        for (DyeColor color : DyeColor.values()) {
            if (color != DyeColor.CYAN) {
                registerLamp(color.getName() + "_fluxite_lamp", color);
            }
        }
    }

    private static DeferredBlock<FluxiteLampBlock> registerLamp(String name, DyeColor color) {
        DeferredBlock<FluxiteLampBlock> block = BLOCKS.register(name, () -> new FluxiteLampBlock(color,
                BlockBehaviour.Properties.of()
                        .mapColor(color.getMapColor())
                        .strength(3.0f, 6.0f)
                        .requiresCorrectToolForDrops()
                        .sound(SoundType.METAL)
                        // Lights up like a lamp; the geo model's 14x14x14 cube is not a full block.
                        .lightLevel(state -> 15)
                        .noOcclusion()));
        LAMPS.put(color, block);
        return block;
    }

    public static DeferredBlock<FluxiteLampBlock> lamp(DyeColor color) {
        DeferredBlock<FluxiteLampBlock> block = LAMPS.get(color);
        if (block == null) {
            throw new IllegalStateException("No fluxite lamp registered for " + color);
        }
        return block;
    }

    public static Collection<DeferredBlock<FluxiteLampBlock>> lamps() {
        return Collections.unmodifiableCollection(LAMPS.values());
    }

    public static final DeferredBlock<HeaterBlock> HEATER =
            BLOCKS.register("heater", () -> new HeaterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .strength(3.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    /** What an orbital strike leaves behind: a crater's worth of drops as one block. */
    public static final DeferredBlock<com.fluxite.block.CrystallizedResidueBlock> CRYSTALLIZED_RESIDUE =
            BLOCKS.register("crystallized_residue", () -> new com.fluxite.block.CrystallizedResidueBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_BLACK)
                            .strength(2.0f, 6.0f)
                            .lightLevel(state -> 15)
                            .sound(SoundType.AMETHYST_CLUSTER)
                            .noOcclusion()));

    /** Drains a Crystallized Residue into pipes/inventories. A vanilla-model block (see its class). */
    public static final DeferredBlock<com.fluxite.block.ResidueExtractorBlock> RESIDUE_EXTRACTOR =
            BLOCKS.register("residue_extractor", () -> new com.fluxite.block.ResidueExtractorBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_PURPLE)
                            .strength(3.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> state.getValue(com.fluxite.block.ResidueExtractorBlock.LIT) ? 7 : 0)
                            .dynamicShape()
                            .noOcclusion()
                            .sound(SoundType.METAL)));

    public static final DeferredBlock<FluxiteOreBlock> FLUXITE_ORE =
            BLOCKS.register("fluxite_ore", () -> new FluxiteOreBlock(UniformInt.of(1, 3),
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.STONE)
                            .strength(4.0f, 3.0f)
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> 5)
                            .sound(SoundType.STONE)));

    public static final DeferredBlock<FluxiteOreBlock> DEEPSLATE_FLUXITE_ORE =
            BLOCKS.register("deepslate_fluxite_ore", () -> new FluxiteOreBlock(UniformInt.of(1, 3),
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.DEEPSLATE)
                            .strength(4.0f, 3.0f)
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> 5)
                            .sound(SoundType.DEEPSLATE)));

    public static final DeferredBlock<Block> FLUXITE_BLOCK =
            BLOCKS.register("fluxite_block", () -> new Block(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_CYAN)
                            .strength(4.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> 8)
                            .sound(SoundType.METAL)));

    public static final DeferredBlock<Block> FLUXITE_PLATE_BLOCK =
            BLOCKS.register("fluxite_plate_block", () -> new Block(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_CYAN)
                            .strength(4.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)));

    public static final DeferredBlock<com.fluxite.block.FluxiteContainerBlock> FLUXITE_CONTAINER =
            BLOCKS.register("fluxite_container", () -> new com.fluxite.block.FluxiteContainerBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            .noOcclusion()));

    public static final DeferredBlock<com.fluxite.block.FluxiteFurnaceBlock> FLUXITE_FURNACE =
            BLOCKS.register("fluxite_furnace", () -> new com.fluxite.block.FluxiteFurnaceBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.5f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            .noOcclusion()));

    public static final DeferredBlock<AnomalyBlock> ANOMALY_BLOCK =
            BLOCKS.register("anomaly_block", () -> new AnomalyBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_BLACK)
                            .strength(5.0f, 6.0f)
                            .lightLevel(state -> 10)
                            .sound(SoundType.AMETHYST_CLUSTER)
                            .noOcclusion()
                            .isSuffocating((state, level, pos) -> false)
                            .isViewBlocking((state, level, pos) -> false)));

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }

    private ModBlocks() {}
}
