package com.fluxite.client;

import com.fluxite.client.model.GeneratorModel;
import com.fluxite.client.model.SolarGeneratorModel;
import com.fluxite.client.renderer.AnomalyBlockEntityRenderer;
import com.fluxite.client.renderer.FluxiteAssemblerBlockEntityRenderer;
import com.fluxite.client.renderer.OreAssemblerBlockEntityRenderer;
import com.fluxite.client.renderer.FluxiteBatteryBlockEntityRenderer;
import com.fluxite.client.renderer.FluxiteCableBlockEntityRenderer;
import com.fluxite.client.renderer.FluxiteLampBlockEntityRenderer;
import com.fluxite.client.renderer.FluxiteOreBlockEntityRenderer;
import com.fluxite.menu.AdvancedModularMachineScreen;
import com.fluxite.menu.DysonTerminalScreen;
import com.fluxite.menu.GeneratorScreen;
import com.fluxite.client.renderer.BaseCapacitorBlockEntityRenderer;
import com.fluxite.client.renderer.CollectorExtenderBlockEntityRenderer;
import com.fluxite.client.renderer.DysonTerminalBlockEntityRenderer;
import com.fluxite.client.renderer.InfusedCapacitorBlockEntityRenderer;
import com.fluxite.client.renderer.SynapticCapacitorBlockEntityRenderer;
import com.fluxite.client.renderer.InfusionBridgeBlockEntityRenderer;
import com.fluxite.client.renderer.RailgunBlockEntityRenderer;
import com.fluxite.client.renderer.ReceiverBlockEntityRenderer;
import com.fluxite.client.renderer.TransformerBlockEntityRenderer;
import com.fluxite.client.renderer.HeaterBlockEntityRenderer;
import com.fluxite.client.renderer.FluxmeterBlockEntityRenderer;
import com.fluxite.menu.RailgunScreen;
import com.fluxite.menu.HeaterScreen;
import com.fluxite.menu.ReceiverScreen;
import com.fluxite.client.renderer.ResidueExtractorBlockEntityRenderer;
import com.fluxite.menu.ResidueExtractorScreen;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModEntityTypes;
import com.fluxite.registry.ModMenus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class ClientSetup {

    private ClientSetup() {}

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.ABILITY_CORE_MENU.get(), AbilityCoreScreen::new);
        event.register(ModMenus.ORE_ASSEMBLER_MENU.get(), OreAssemblerScreen::new);
        event.register(ModMenus.ASSEMBLER_MENU.get(), FluxiteAssemblerScreen::new);
        // Uses AdvancedModularMachineScreen chrome (master_machine_sheet.png).
        event.register(ModMenus.SOLAR_GENERATOR_MENU.get(), AdvancedModularMachineScreen::new);
        event.register(ModMenus.GENERATOR_MENU.get(), GeneratorScreen::new);
        event.register(ModMenus.BATTERY_MENU.get(), BatteryScreen::new);
        // Railgun/Receiver (merged in from the standalone "fluxiterg" addon).
        event.register(ModMenus.RAILGUN_MENU.get(), RailgunScreen::new);
        event.register(ModMenus.RECEIVER_MENU.get(), ReceiverScreen::new);
        event.register(ModMenus.DYSON_TERMINAL_MENU.get(), DysonTerminalScreen::new);
        event.register(ModMenus.HEATER_MENU.get(), HeaterScreen::new);
        event.register(ModMenus.FLUXMETER_MENU.get(), FluxmeterScreen::new);
        event.register(ModMenus.FLUXITE_CONTAINER_MENU.get(), com.fluxite.menu.FluxiteContainerScreen::new);
        event.register(ModMenus.FLUXITE_FURNACE_MENU.get(), com.fluxite.menu.FluxiteFurnaceScreen::new);
        event.register(ModMenus.RESIDUE_EXTRACTOR_MENU.get(), ResidueExtractorScreen::new);
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        ModKeyMappings.register(event);
    }

    /** Fluxite block uses the desaturated fluxiteblock atlas; tint it back to full saturation. */
    @SubscribeEvent
    public static void onRegisterBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tintIndex) -> tintIndex == 0 ? 0xFF24E0E0 : 0xFFFFFFFF,
                ModBlocks.FLUXITE_BLOCK.get());
    }

    @SubscribeEvent
    public static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 0 ? 0xFF24E0E0 : 0xFFFFFFFF,
                ModBlocks.FLUXITE_BLOCK.get().asItem());
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.DRONE.get(), DroneRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.FLUXITE_CONSTRUCT.get(),
                com.fluxite.client.renderer.FluxiteConstructRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HEATER_BE.get(), ctx -> new HeaterBlockEntityRenderer());
        event.registerBlockEntityRenderer(ModBlockEntities.CRYSTALLIZED_RESIDUE_BE.get(),
                ctx -> new com.fluxite.client.renderer.CrystallizedResidueBlockEntityRenderer());
        // Required for RailgunBlock's RenderShape.ENTITYBLOCK_ANIMATED; also draws the shot
        // beam/charge effect and widens the render bounding box so the beam isn't culled.
        event.registerBlockEntityRenderer(ModBlockEntities.RAILGUN_BE.get(), context -> new RailgunBlockEntityRenderer());
        event.registerBlockEntityRenderer(ModBlockEntities.RECEIVER_BE.get(), ReceiverBlockEntityRenderer::new);
        // Capacitor: static model, but the fins glow (emissive) while a connected
        // receiver is charging, so it uses a custom renderer instead of plain GeoBlockRenderer.
        event.registerBlockEntityRenderer(ModBlockEntities.CAPACITOR_BE.get(), BaseCapacitorBlockEntityRenderer::new);
        // Infused capacitor: same as the plain capacitor, plus the "emmisive" rim bone always
        // keeps a light glow (never dark, brighter while charging).
        event.registerBlockEntityRenderer(ModBlockEntities.INFUSED_CAPACITOR_BE.get(), InfusedCapacitorBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SYNAPTIC_CAPACITOR_BE.get(), SynapticCapacitorBlockEntityRenderer::new);
        // Extender: rotates to FACING and picks the straight/corner bone set from CORNER.
        event.registerBlockEntityRenderer(ModBlockEntities.EXTENDER_BE.get(), CollectorExtenderBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DYSON_TERMINAL_BE.get(), DysonTerminalBlockEntityRenderer::new);
        // Assembler: geo/assembler.geo.json; furnace-style FACING rotation, glowing result
        // window while crafting, item icons rendered on the 8 input slots + window slot.
        event.registerBlockEntityRenderer(ModBlockEntities.ORE_ASSEMBLER.get(), OreAssemblerBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FLUXITE_ASSEMBLER.get(), FluxiteAssemblerBlockEntityRenderer::new);
        // Transformer: geo/transformer.geo.json, rotated so the model-south terminal-plate/frame
        // back presses against the connected structure while model-north points along FACING.
        event.registerBlockEntityRenderer(ModBlockEntities.TRANSFORMER_BE.get(), TransformerBlockEntityRenderer::new);
        // Solar generator: static geo model renders in-world; the block model is only for particles.
        event.registerBlockEntityRenderer(ModBlockEntities.SOLAR_GENERATOR.get(), context -> new GeoBlockRenderer<>(new SolarGeneratorModel()));
        // Generator: animated piston model ticking via setCustomAnimations while burning.
        event.registerBlockEntityRenderer(ModBlockEntities.GENERATOR.get(), context -> new GeoBlockRenderer<>(new GeneratorModel()));
        // Cable: static geo model + emissive red/blue collar tint by face mode.
        event.registerBlockEntityRenderer(ModBlockEntities.FLUXITE_CABLE.get(), FluxiteCableBlockEntityRenderer::new);
        // Battery: static modular frame + emissive charge bar with a rebuilt fill strip.
        event.registerBlockEntityRenderer(ModBlockEntities.FLUXITE_BATTERY.get(), FluxiteBatteryBlockEntityRenderer::new);
        // Lamp: static geo model; the 14x14x14 cube re-drawn emissive full-bright.
        event.registerBlockEntityRenderer(ModBlockEntities.FLUXITE_LAMP_BE.get(), FluxiteLampBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RESIDUE_EXTRACTOR_BE.get(), ResidueExtractorBlockEntityRenderer::new);
        // Fluxmeter: static geo model + two-line throughput text on the north monitor face.
        event.registerBlockEntityRenderer(ModBlockEntities.FLUXMETER_BE.get(), FluxmeterBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ANOMALY_BLOCK_BE.get(),
                context -> new AnomalyBlockEntityRenderer<>());
        // Ores: static stone-shell model + a full-bright redraw of the inner ore cube.
        event.registerBlockEntityRenderer(ModBlockEntities.FLUXITE_ORE_BE.get(), FluxiteOreBlockEntityRenderer::new);

        event.registerBlockEntityRenderer(ModBlockEntities.FLUXITE_CONTAINER.get(),
                ctx -> new com.fluxite.client.renderer.FluxiteContainerBlockEntityRenderer());
        event.registerBlockEntityRenderer(ModBlockEntities.FLUXITE_FURNACE.get(),
                ctx -> new com.fluxite.client.renderer.FluxiteFurnaceBlockEntityRenderer());

        // Infusion Bridge (reactor refueling) - only touches its classes with DE installed.
        if (net.neoforged.fml.ModList.get().isLoaded("draconicevolution")) {
            event.registerBlockEntityRenderer(
                    com.fluxite.compat.draconicevolution.DraconicEvolutionCompat.INFUSION_BRIDGE_BE.get(),
                    InfusionBridgeBlockEntityRenderer::new);
        }
    }
}
