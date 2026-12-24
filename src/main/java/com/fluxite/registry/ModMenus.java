package com.fluxite.registry;

import com.fluxite.menu.AbilityCoreMenu;
import com.fluxite.menu.BatteryMenu;
import com.fluxite.menu.DysonTerminalMenu;
import com.fluxite.menu.FluxiteAssemblerMenu;
import com.fluxite.menu.OreAssemblerMenu;
import com.fluxite.menu.GeneratorMenu;
import com.fluxite.menu.SolarGeneratorMenu;
import com.fluxite.menu.RailgunMenu;
import com.fluxite.menu.ReceiverMenu;
import com.fluxite.menu.HeaterMenu;
import com.fluxite.menu.FluxmeterMenu;
import com.fluxite.menu.ResidueExtractorMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, "fluxite");

    public static final DeferredHolder<MenuType<?>, MenuType<AbilityCoreMenu>> ABILITY_CORE_MENU =
            MENU_TYPES.register("ability_core", () -> IMenuTypeExtension.create(AbilityCoreMenu::fromNetwork));

    public static final DeferredHolder<MenuType<?>, MenuType<OreAssemblerMenu>> ORE_ASSEMBLER_MENU =
            MENU_TYPES.register("ore_assembler", () -> IMenuTypeExtension.create(OreAssemblerMenu::fromNetwork));

    public static final DeferredHolder<MenuType<?>, MenuType<FluxiteAssemblerMenu>> ASSEMBLER_MENU =
            MENU_TYPES.register("fluxite_assembler", () -> IMenuTypeExtension.create(FluxiteAssemblerMenu::fromNetwork));

    public static final DeferredHolder<MenuType<?>, MenuType<SolarGeneratorMenu>> SOLAR_GENERATOR_MENU =
            MENU_TYPES.register("fluxite_solar_generator", () -> IMenuTypeExtension.create(SolarGeneratorMenu::fromNetwork));

    public static final DeferredHolder<MenuType<?>, MenuType<GeneratorMenu>> GENERATOR_MENU =
            MENU_TYPES.register("fluxite_generator", () -> IMenuTypeExtension.create(GeneratorMenu::fromNetwork));

    public static final DeferredHolder<MenuType<?>, MenuType<BatteryMenu>> BATTERY_MENU =
            MENU_TYPES.register("fluxite_battery", () -> IMenuTypeExtension.create(BatteryMenu::fromNetwork));

    // ─── Railgun (merged in from the standalone "fluxiterg" addon) ─────────────

    public static final DeferredHolder<MenuType<?>, MenuType<RailgunMenu>> RAILGUN_MENU =
            MENU_TYPES.register("railgun", () -> IMenuTypeExtension.create(RailgunMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ReceiverMenu>> RECEIVER_MENU =
            MENU_TYPES.register("receiver", () -> IMenuTypeExtension.create(ReceiverMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DysonTerminalMenu>> DYSON_TERMINAL_MENU =
            MENU_TYPES.register("dyson_terminal", () -> IMenuTypeExtension.create(DysonTerminalMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<HeaterMenu>> HEATER_MENU =
            MENU_TYPES.register("heater", () -> IMenuTypeExtension.create(HeaterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<FluxmeterMenu>> FLUXMETER_MENU =
            MENU_TYPES.register("fluxmeter", () -> IMenuTypeExtension.create(FluxmeterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ResidueExtractorMenu>> RESIDUE_EXTRACTOR_MENU =
            MENU_TYPES.register("residue_extractor", () -> IMenuTypeExtension.create(ResidueExtractorMenu::fromNetwork));

    public static final DeferredHolder<MenuType<?>, MenuType<com.fluxite.menu.FluxiteContainerMenu>> FLUXITE_CONTAINER_MENU =
            MENU_TYPES.register("fluxite_container", () -> IMenuTypeExtension.create(com.fluxite.menu.FluxiteContainerMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<com.fluxite.menu.FluxiteFurnaceMenu>> FLUXITE_FURNACE_MENU =
            MENU_TYPES.register("fluxite_furnace", () -> IMenuTypeExtension.create(com.fluxite.menu.FluxiteFurnaceMenu::new));

    public static void register(IEventBus modBus) {
        MENU_TYPES.register(modBus);
    }

    private ModMenus() {}
}
