package com.fluxite.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import com.fluxite.compat.draconicevolution.DraconicEvolutionCompat;

/** The dedicated "Fluxite" creative tab - registering an item does not put it in any tab
 *  by itself, that's this separate step. */
public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "fluxite");

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> FLUXITE_TAB =
            CREATIVE_MODE_TABS.register("fluxite_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fluxite"))
                    .icon(() -> new ItemStack(ModItems.CAPACITOR_ITEM.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.ABILITY_CORE.get());
                        output.accept(ModItems.FE_STORAGE_T1.get());
                        output.accept(ModItems.FE_STORAGE_T2.get());
                        output.accept(ModItems.FE_STORAGE_T3.get());
                        output.accept(ModItems.RESISTOR_NODE_T1.get());
                        output.accept(ModItems.RESISTOR_NODE_T2.get());
                        output.accept(ModItems.RESISTOR_NODE_T3.get());
                        output.accept(ModItems.POWER_T1.get());
                        output.accept(ModItems.POWER_T2.get());
                        output.accept(ModItems.POWER_T3.get());
                        output.accept(ModItems.EFFICIENCY_T1.get());
                        output.accept(ModItems.EFFICIENCY_T2.get());
                        output.accept(ModItems.EFFICIENCY_T3.get());
                        output.accept(ModItems.SPEED_T1.get());
                        output.accept(ModItems.SPEED_T2.get());
                        output.accept(ModItems.SPEED_T3.get());
                        output.accept(ModItems.FLUXITE_DRONE.get());
                        output.accept(ModItems.FLUXITE_WARP.get());
                        output.accept(ModItems.FLUXITE_BLINK_STRIKE.get());
                        output.accept(ModItems.FLUXITE_PLATE.get());
                        output.accept(ModItems.FLUXITE_PLATE_INFUSED.get());
                        output.accept(ModItems.FLUXITE_CIRCUIT.get());
                        output.accept(ModItems.FLUXITE_LOGIC_ARRAY.get());
                        output.accept(ModItems.FLUXITE_NEURAL_PROCESSOR.get());
                        output.accept(ModItems.FLUXITE_CONSTRUCT_SPAWN_EGG.get());
                        output.accept(ModItems.FLUXITE_ANOMALY.get());
                        output.accept(ModItems.ANOMALY_BLOCK.get());
                        output.accept(ModItems.FLUXITE_SHARD.get());
                        output.accept(ModItems.FLUXITE_ORE.get());
                        output.accept(ModItems.DEEPSLATE_FLUXITE_ORE.get());
                        output.accept(ModItems.FLUXITE_BLOCK.get());
                        output.accept(ModItems.FLUXITE_PLATE_BLOCK.get());
                        output.accept(ModItems.ORE_ASSEMBLER.get());
        output.accept(ModItems.FLUXITE_ASSEMBLER.get());
                        output.accept(ModItems.SOLAR_GENERATOR.get());
output.accept(ModItems.GENERATOR.get());
                        output.accept(ModItems.FLUXITE_CABLE.get());
                        output.accept(ModItems.FLUXITE_BATTERY.get());
                        output.accept(ModItems.RAILGUN_ITEM.get());
                        output.accept(ModItems.RECEIVER_ITEM.get());
                        output.accept(ModItems.CAPACITOR_ITEM.get());
                        output.accept(ModItems.INFUSED_CAPACITOR_ITEM.get());
                        output.accept(ModItems.SYNAPTIC_CAPACITOR_ITEM.get());
                        output.accept(ModItems.COLLECTOR_EXTENDER_ITEM.get());
						output.accept(ModItems.DYSON_TERMINAL_ITEM.get());
                        // Infusion Bridge (reactor refueling) only exists with DE installed.
                        if (net.neoforged.fml.ModList.get().isLoaded("draconicevolution")) {
                            output.accept(DraconicEvolutionCompat.INFUSION_BRIDGE_ITEM.get());
                        }
                        output.accept(ModItems.TRANSFORMER_ITEM.get());
                        for (DyeColor color : DyeColor.values()) {
                            output.accept(ModItems.lampItem(color).get());
                        }
                        output.accept(ModItems.FLUXITE_CONTAINER_ITEM.get());
                        output.accept(ModItems.FLUXITE_FURNACE_ITEM.get());
                        output.accept(ModItems.HEATER_ITEM.get());
                        output.accept(ModItems.RESIDUE_EXTRACTOR.get());
                        // A test crystal, so the extractor and the tooltip can be tried without firing the laser.
                        ItemStack sampleResidue = new ItemStack(ModItems.CRYSTALLIZED_RESIDUE.get());
                        sampleResidue.set(ModDataComponents.RESIDUE_PAYLOAD.get(), com.fluxite.data.ResiduePayload.of(java.util.List.of(
                                new com.fluxite.data.ResiduePayload.Entry(new ItemStack(net.minecraft.world.item.Items.COBBLESTONE), 40960),
                                new com.fluxite.data.ResiduePayload.Entry(new ItemStack(net.minecraft.world.item.Items.DIRT), 12288),
                                new com.fluxite.data.ResiduePayload.Entry(new ItemStack(net.minecraft.world.item.Items.IRON_ORE), 640),
                                new com.fluxite.data.ResiduePayload.Entry(new ItemStack(net.minecraft.world.item.Items.DIAMOND), 48))));
                        output.accept(sampleResidue);
                        output.accept(ModItems.FLUXMETER_ITEM.get());
                        output.accept(ModItems.SOLAR_SAIL.get());
                        output.accept(ModItems.DYSON_FRAME.get());
                        output.accept(ModItems.DYSON_LASER.get());
                        output.accept(ModItems.DYSON_LASER_CONTROL_MODULE.get());
        output.accept(ModItems.ADVANCED_DYSON_LASER_CONTROL_MODULE.get());
                    })
                    .build());

    public static void register(IEventBus modBus) {
        CREATIVE_MODE_TABS.register(modBus);
    }

    private ModCreativeTabs() {}
}
