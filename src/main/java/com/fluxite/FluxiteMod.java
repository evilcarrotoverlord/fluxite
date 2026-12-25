package com.fluxite;

import com.fluxite.ability.AbilityRegistry;
import com.fluxite.ability.FluxiteBlinkStrikeAbility;
import com.fluxite.ability.FluxiteDroneAbility;
import com.fluxite.ability.FluxiteWarpAbility;
import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.event.ModEvents;
import com.fluxite.network.ModNetworking;
import com.fluxite.client.DysonConfigScreenFactory;
import com.fluxite.config.DysonConfig;
import com.fluxite.registry.ModAttachments;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModCapabilities;
import com.fluxite.registry.ModCreativeTabs;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModEntityTypes;
import com.fluxite.registry.ModItems;
import com.fluxite.registry.ModMenus;
import com.fluxite.registry.ModRecipes;
import com.fluxite.registry.ModSounds;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

@Mod(FluxiteMod.MODID)
public class FluxiteMod {

    public static final String MODID = "fluxite";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FluxiteMod(IEventBus modBus, ModContainer container) {
        LOGGER.info("[Fluxite] init start (version {})", container.getModInfo().getVersion());
        container.registerConfig(ModConfig.Type.COMMON, DysonConfig.SPEC);
        if (FMLEnvironment.dist.isClient()) {
            container.registerExtensionPoint(IConfigScreenFactory.class, DysonConfigScreenFactory.WITH_CONFIG_SCREEN);
        }
        ModItems.register(modBus);
        ModDataComponents.register(modBus);
        ModMenus.register(modBus);
        ModCreativeTabs.register(modBus);
        ModAttachments.register(modBus);
        ModEntityTypes.register(modBus);
        ModBlocks.register(modBus);
        ModBlockEntities.register(modBus);
        ModRecipes.register(modBus);
        ModSounds.register(modBus);
        modBus.addListener(RegisterCapabilitiesEvent.class, ModCapabilities::register);
        // The Infusion Bridge (reactor refueling automation) only registers with DE installed.
        if (ModList.get().isLoaded("draconicevolution")) {
            com.fluxite.compat.draconicevolution.DraconicEvolutionCompat.init(modBus);
        }
        modBus.addListener(RegisterPayloadHandlersEvent.class, ModNetworking::register);
        modBus.addListener(net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent.class, event ->
                event.put(ModEntityTypes.FLUXITE_CONSTRUCT.get(),
                        com.fluxite.entity.FluxiteConstructEntity.createAttributes().build()));

        NeoForge.EVENT_BUS.register(ModEvents.class);
        com.fluxite.ability.OrbitalLaserResidue.register();

        // FMLCommonSetupEvent fires after registries are populated; calling
        // DeferredHolder#get() in the constructor throws "unbound value".
        modBus.addListener(FMLCommonSetupEvent.class, event -> {
            LOGGER.info("[Fluxite] common setup");
            AbilityRegistry.register(ModItems.FLUXITE_DRONE.get(), new FluxiteDroneAbility());
            AbilityRegistry.register(ModItems.FLUXITE_WARP.get(), new FluxiteWarpAbility());
            AbilityRegistry.register(ModItems.FLUXITE_BLINK_STRIKE.get(), new FluxiteBlinkStrikeAbility());
            AbilityRegistry.register(ModItems.DYSON_LASER_CONTROL_MODULE.get(), new OrbitalLaserAbility());
    // Same ability as the basic module - the advanced one only differs in what it does when the
    // sun is unusable, which OrbitalLaserAbility asks about via AdvancedDysonModuleItem.
    AbilityRegistry.register(ModItems.ADVANCED_DYSON_LASER_CONTROL_MODULE.get(), new OrbitalLaserAbility());
        });
        LOGGER.info("[Fluxite] init done");
    }
}
