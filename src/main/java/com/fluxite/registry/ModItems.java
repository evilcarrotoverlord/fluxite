package com.fluxite.registry;

import com.fluxite.item.AbilityCoreItem;
import com.fluxite.item.DamageUpgradeItem;
import com.fluxite.item.DysonLaserControlModuleItem;
import com.fluxite.item.AdvancedDysonModuleItem;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.FluxiteBatteryItem;
import com.fluxite.item.FluxiteBlinkStrikeItem;
import com.fluxite.item.FluxiteDroneItem;
import com.fluxite.item.FluxiteGeoBlockItem;
import com.fluxite.item.FluxiteWarpItem;
import com.fluxite.item.ResistorNodeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.item.SolarSailItem;
import com.fluxite.registry.ModBlocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;

public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("fluxite");

    public static final DeferredHolder<Item, AbilityCoreItem> ABILITY_CORE =
            ITEMS.register("ability_core", () -> new AbilityCoreItem(new Item.Properties()));

    public static final DeferredHolder<Item, StorageUpgradeItem> FE_STORAGE_T1 =
            ITEMS.register("fe_storage_upgrade_t1", () -> new StorageUpgradeItem(0, new Item.Properties()));
    public static final DeferredHolder<Item, StorageUpgradeItem> FE_STORAGE_T2 =
            ITEMS.register("fe_storage_upgrade_t2", () -> new StorageUpgradeItem(1, new Item.Properties()));
    public static final DeferredHolder<Item, StorageUpgradeItem> FE_STORAGE_T3 =
            ITEMS.register("fe_storage_upgrade_t3", () -> new StorageUpgradeItem(2, new Item.Properties()));

    public static final DeferredHolder<Item, ResistorNodeItem> RESISTOR_NODE_T1 =
            ITEMS.register("resistor_node_t1", () -> new ResistorNodeItem(0, new Item.Properties()));
    public static final DeferredHolder<Item, ResistorNodeItem> RESISTOR_NODE_T2 =
            ITEMS.register("resistor_node_t2", () -> new ResistorNodeItem(1, new Item.Properties()));
    public static final DeferredHolder<Item, ResistorNodeItem> RESISTOR_NODE_T3 =
            ITEMS.register("resistor_node_t3", () -> new ResistorNodeItem(2, new Item.Properties()));

    public static final DeferredHolder<Item, DamageUpgradeItem> POWER_T1 =
            ITEMS.register("power_upgrade_t1", () -> new DamageUpgradeItem(0, new Item.Properties()));
    public static final DeferredHolder<Item, DamageUpgradeItem> POWER_T2 =
            ITEMS.register("power_upgrade_t2", () -> new DamageUpgradeItem(1, new Item.Properties()));
    public static final DeferredHolder<Item, DamageUpgradeItem> POWER_T3 =
            ITEMS.register("power_upgrade_t3", () -> new DamageUpgradeItem(2, new Item.Properties()));

    public static final DeferredHolder<Item, EfficiencyUpgradeItem> EFFICIENCY_T1 =
            ITEMS.register("efficiency_upgrade_t1", () -> new EfficiencyUpgradeItem(0, new Item.Properties()));
    public static final DeferredHolder<Item, EfficiencyUpgradeItem> EFFICIENCY_T2 =
            ITEMS.register("efficiency_upgrade_t2", () -> new EfficiencyUpgradeItem(1, new Item.Properties()));
    public static final DeferredHolder<Item, EfficiencyUpgradeItem> EFFICIENCY_T3 =
            ITEMS.register("efficiency_upgrade_t3", () -> new EfficiencyUpgradeItem(2, new Item.Properties()));

    public static final DeferredHolder<Item, SpeedUpgradeItem> SPEED_T1 =
            ITEMS.register("speed_upgrade_t1", () -> new SpeedUpgradeItem(0, new Item.Properties()));
    public static final DeferredHolder<Item, SpeedUpgradeItem> SPEED_T2 =
            ITEMS.register("speed_upgrade_t2", () -> new SpeedUpgradeItem(1, new Item.Properties()));
    public static final DeferredHolder<Item, SpeedUpgradeItem> SPEED_T3 =
            ITEMS.register("speed_upgrade_t3", () -> new SpeedUpgradeItem(2, new Item.Properties()));

    public static final DeferredHolder<Item, FluxiteBlinkStrikeItem> FLUXITE_BLINK_STRIKE =
            ITEMS.register("fluxite_blink_strike", () -> new FluxiteBlinkStrikeItem(new Item.Properties()));

    public static final DeferredHolder<Item, Item> FLUXITE_DRONE =
            ITEMS.register("fluxite_drone", () -> new FluxiteDroneItem(new Item.Properties()));
    public static final DeferredHolder<Item, Item> FLUXITE_WARP =
            ITEMS.register("fluxite_warp", () -> new FluxiteWarpItem(new Item.Properties()));

    public static final DeferredHolder<Item, Item> FLUXITE_PLATE =
            ITEMS.register("fluxite_plate", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> FLUXITE_CIRCUIT =
            ITEMS.register("fluxite_circuit", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> FLUXITE_LOGIC_ARRAY =
            ITEMS.register("fluxite_logic_array", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> FLUXITE_NEURAL_PROCESSOR =
            ITEMS.register("fluxite_neural_processor", () -> new Item(new Item.Properties()));

    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> FLUXITE_CONSTRUCT_SPAWN_EGG =
            ITEMS.register("fluxite_construct_spawn_egg", () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(
                    ModEntityTypes.FLUXITE_CONSTRUCT, 0x22303C, 0x45F6F6, new Item.Properties()));

    public static final DeferredHolder<Item, Item> FLUXITE_ANOMALY =
            ITEMS.register("fluxite_anomaly", () -> new Item(new Item.Properties()
                    .rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> ANOMALY_BLOCK =
            ITEMS.registerSimpleBlockItem("anomaly_block", ModBlocks.ANOMALY_BLOCK);

    public static final DeferredHolder<Item, Item> FLUXITE_SHARD =
            ITEMS.register("fluxite_shard", () -> new Item(new Item.Properties()));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> FLUXITE_ORE =
            ITEMS.register("fluxite_ore", () -> new FluxiteGeoBlockItem(ModBlocks.FLUXITE_ORE.get(),
                    new Item.Properties(), geo("fluxite_ore.geo.json"), blockTexture("fluxiteblock"), itemAnimation("fluxite_ore")));
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> DEEPSLATE_FLUXITE_ORE =
            ITEMS.register("deepslate_fluxite_ore", () -> new FluxiteGeoBlockItem(ModBlocks.DEEPSLATE_FLUXITE_ORE.get(),
                    new Item.Properties(), geo("fluxite_ore.geo.json"), blockTexture("fluxiteblock"), itemAnimation("fluxite_ore")));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> FLUXITE_BLOCK =
            ITEMS.registerSimpleBlockItem("fluxite_block", ModBlocks.FLUXITE_BLOCK);
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> FLUXITE_PLATE_BLOCK =
            ITEMS.registerSimpleBlockItem("fluxite_plate_block", ModBlocks.FLUXITE_PLATE_BLOCK);
    public static final DeferredHolder<Item, Item> FLUXITE_PLATE_INFUSED =
            ITEMS.register("fluxite_plate_infused", () -> new Item(new Item.Properties()));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> ORE_ASSEMBLER =
            ITEMS.register("ore_assembler", () -> new FluxiteGeoBlockItem(ModBlocks.ORE_ASSEMBLER.get(),
                    new Item.Properties(), geo("ore_assembler.geo.json"), blockTexture("fluxiteblock"), itemAnimation("ore_assembler")));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> FLUXITE_ASSEMBLER =
            ITEMS.register("fluxite_assembler", () -> new FluxiteGeoBlockItem(ModBlocks.FLUXITE_ASSEMBLER.get(),
                    new Item.Properties(), geo("assembler.geo.json"), blockTexture("fluxiteblock"), itemAnimation("assembler")));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> SOLAR_GENERATOR =
            ITEMS.register("fluxite_solar_generator", () -> new FluxiteGeoBlockItem(ModBlocks.SOLAR_GENERATOR.get(),
                    new Item.Properties(), geo("fluxite_solar_generator.geo.json"), blockTexture("fluxiteblock"), itemAnimation("fluxite_solar_generator")));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> GENERATOR =
            ITEMS.register("fluxite_generator", () -> new FluxiteGeoBlockItem(ModBlocks.GENERATOR.get(),
                    new Item.Properties(), geo("fluxite_generator.geo.json"), blockTexture("fluxiteblock"), itemAnimation("fluxite_generator")));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> FLUXITE_CABLE =
            ITEMS.register("fluxite_cable", () -> new FluxiteGeoBlockItem(ModBlocks.FLUXITE_CABLE.get(),
                    new Item.Properties(), geo("cable.geo.json"), blockTexture("fluxiteblock"), itemAnimation("fluxite_cable")));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteBatteryItem> FLUXITE_BATTERY =
            ITEMS.register("fluxite_battery", () -> new FluxiteBatteryItem(ModBlocks.FLUXITE_BATTERY.get()));

    // ─── Railgun (merged in from the standalone "fluxiterg" addon) ─────────────

    public static final DeferredHolder<Item, SolarSailItem> SOLAR_SAIL =
            ITEMS.register("solar_sail", () -> new SolarSailItem(new Item.Properties()));

    /** Ready-made frame ring, shot into a sail-complete, owned pixel by a railgun in frame mode
     *  (see RailgunBlockEntity.frameMode) to fill its frameCount. */
    public static final DeferredHolder<Item, Item> DYSON_FRAME =
            ITEMS.register("dyson_frame", () -> new Item(new Item.Properties()));

    /** The laser itself, assembled in bulk and consumed as the top-middle ingredient of the
     *  Dyson Laser Control Module. */
    public static final DeferredHolder<Item, Item> DYSON_LASER =
            ITEMS.register("dyson_laser", () -> new Item(new Item.Properties()));

    /** Seven fluxite plates around a neural processor with the laser slotted in at the top middle.
     *  A stackable module (see DysonLaserControlModuleItem) so its expansion row can hold the
     *  one stack of power upgrades the orbital beam's width scales by. */
    public static final DeferredHolder<Item, Item> DYSON_LASER_CONTROL_MODULE =
            ITEMS.register("dyson_lasercontrolmodule",
                    () -> new DysonLaserControlModuleItem(new Item.Properties()));

    /** Upgraded Dyson Laser Control Module.
     *
     *  <p>Crafted around an existing {@link #DYSON_LASER_CONTROL_MODULE} (see
     *  {@code AdvancedDysonModuleRecipe}), which is why it carries the same upgrade row - the recipe
     *  copies the source module's {@link com.fluxite.data.AbilityModuleData} onto the result, so
     *  the chips and fire mode survive the upgrade instead of being wiped.
     *
     *  <p>Behaves exactly like the basic module whenever the real sun is usable. When it is not -
     *  wrong dimension, below the horizon, or no line of sight - the module punches a portal into
     *  the sky instead of firing from the sun, adding
     *  {@link AdvancedDysonModuleItem#PORTAL_EXTRA_FOCUS_COST} to the shot's laser-focus draw. */
    public static final DeferredHolder<Item, Item> ADVANCED_DYSON_LASER_CONTROL_MODULE =
            ITEMS.register("advanced_dyson_lasercontrolmodule",
                    () -> new AdvancedDysonModuleItem(new Item.Properties()));

    // Geo-rendered block items depict the same model as their in-world block entity.
    /** Railgun item: NO bounds override (auto-fit, the look that renders fine) + x1.5 boost, and a
     *  slight -Z display offset so the model sits a touch toward the viewer in a frame (making up
     *  for the boost pushing it back). NOTE: this is the frame/front direction; if the held-item
     *  side of the same axis goes the wrong way in hand, we split the offset per context. */
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> RAILGUN_ITEM =
            ITEMS.register("railgun", () -> new FluxiteGeoBlockItem(ModBlocks.RAILGUN.get(),
                    new Item.Properties(), geo("railgun.geo.json"), blockTexture("fluxiteblock"), itemAnimation("railgun"),
                    null, 1.5f, new float[]{0f, 0f, -0.1f}));
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> RECEIVER_ITEM =
            ITEMS.register("receiver", () -> new FluxiteGeoBlockItem(ModBlocks.RECEIVER.get(),
                    new Item.Properties(), geo("collector.geo.json"), blockTexture("fluxiteblock"), itemAnimation("collector")));
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> CAPACITOR_ITEM =
            ITEMS.register("capacitor", () -> new FluxiteGeoBlockItem(ModBlocks.CAPACITOR.get(),
                    new Item.Properties(), geo("capacitor.geo.json"), blockTexture("fluxiteblock"), itemAnimation("capacitor")));
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> INFUSED_CAPACITOR_ITEM =
            ITEMS.register("infused_capacitor", () -> new FluxiteGeoBlockItem(ModBlocks.INFUSED_CAPACITOR.get(),
                    new Item.Properties(), geo("infused_capacitor.geo.json"), blockTexture("fluxiteblock"), itemAnimation("infused_capacitor")));
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> SYNAPTIC_CAPACITOR_ITEM =
            ITEMS.register("synaptic_capacitor", () -> new FluxiteGeoBlockItem(ModBlocks.SYNAPTIC_CAPACITOR.get(),
                    new Item.Properties(), geo("synaptic_capacitor.geo.json"), blockTexture("fluxiteblock"), itemAnimation("synaptic_capacitor")));
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> COLLECTOR_EXTENDER_ITEM =
            ITEMS.register("collector_extender", () -> new FluxiteGeoBlockItem(ModBlocks.COLLECTOR_EXTENDER.get(),
                    new Item.Properties(), geo("collector_extender.geo.json"), blockTexture("fluxiteblock"), itemAnimation("collector_extender")));
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> DYSON_TERMINAL_ITEM =
            ITEMS.register("dyson_terminal", () -> new FluxiteGeoBlockItem(ModBlocks.DYSON_TERMINAL.get(),
                    new Item.Properties(), geo("dyson_terminal.geo.json"), blockTexture("fluxiteblock"), itemAnimation("dyson_terminal")));
    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> TRANSFORMER_ITEM =
            ITEMS.register("transformer", () -> new FluxiteGeoBlockItem(ModBlocks.TRANSFORMER.get(),
                    new Item.Properties(), geo("transformer.geo.json"), blockTexture("fluxiteblock"), itemAnimation("transformer")));

    public static final Map<DyeColor, net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem>> LAMP_ITEMS =
            new EnumMap<>(DyeColor.class);

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> FLUXITE_LAMP_ITEM =
            registerLampItem(DyeColor.CYAN);

    static {
        for (DyeColor color : DyeColor.values()) {
            if (color != DyeColor.CYAN) {
                registerLampItem(color);
            }
        }
    }

    private static net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> registerLampItem(DyeColor color) {
        String name = color == DyeColor.CYAN ? "fluxite_lamp" : color.getName() + "_fluxite_lamp";
        net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> item =
                ITEMS.register(name, () -> new FluxiteGeoBlockItem(ModBlocks.lamp(color).get(),
                        new Item.Properties(), geo("fluxite_lamp.geo.json"), blockTexture("fluxiteblock"),
                        itemAnimation("fluxite_lamp")));
        LAMP_ITEMS.put(color, item);
        return item;
    }

    public static net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> lampItem(DyeColor color) {
        net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> item = LAMP_ITEMS.get(color);
        if (item == null) {
            throw new IllegalStateException("No fluxite lamp item registered for " + color);
        }
        return item;
    }

    /** The portable crystal: one item (never stacks) carrying the whole payload. */
    public static final net.neoforged.neoforge.registries.DeferredItem<com.fluxite.item.CrystallizedResidueItem> CRYSTALLIZED_RESIDUE =
            ITEMS.register("crystallized_residue", () -> new com.fluxite.item.CrystallizedResidueItem(
                    ModBlocks.CRYSTALLIZED_RESIDUE.get(), new Item.Properties().stacksTo(1),
                    geo("crystallized_residue.geo.json"), blockTexture("fluxiteblock"), itemAnimation("crystallized_residue")));

    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> RESIDUE_EXTRACTOR =
            ITEMS.register("residue_extractor", () -> new net.minecraft.world.item.BlockItem(
                    ModBlocks.RESIDUE_EXTRACTOR.get(), new Item.Properties()));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> HEATER_ITEM =
            ITEMS.register("heater", () -> new FluxiteGeoBlockItem(ModBlocks.HEATER.get(),
                    new Item.Properties(), geo("heater.geo.json"), blockTexture("fluxiteblock"), itemAnimation("heater")));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> FLUXMETER_ITEM =
            ITEMS.register("fluxmeter", () -> new FluxiteGeoBlockItem(ModBlocks.FLUXMETER.get(),
                    new Item.Properties(), geo("fluxmeter_item.geo.json"), blockTexture("fluxiteblock"), itemAnimation("fluxmeter")));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> FLUXITE_CONTAINER_ITEM =
            ITEMS.register("fluxite_container", () -> new FluxiteGeoBlockItem(ModBlocks.FLUXITE_CONTAINER.get(),
                    new Item.Properties(), geo("fluxite_container.geo.json"), blockTexture("fluxiteblock"), itemAnimation("fluxite_container")));

    public static final net.neoforged.neoforge.registries.DeferredItem<FluxiteGeoBlockItem> FLUXITE_FURNACE_ITEM =
            ITEMS.register("fluxite_furnace", () -> new FluxiteGeoBlockItem(ModBlocks.FLUXITE_FURNACE.get(),
                    new Item.Properties(), geo("fluxite_furnace.geo.json"), blockTexture("fluxiteblock"), itemAnimation("fluxite_furnace")));

    private static ResourceLocation geo(String file) {
        return ResourceLocation.fromNamespaceAndPath(com.fluxite.FluxiteMod.MODID, "geo/" + file);
    }

    private static ResourceLocation blockTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(com.fluxite.FluxiteMod.MODID, "textures/block/" + name + ".png");
    }

    private static ResourceLocation itemAnimation(String name) {
        return ResourceLocation.fromNamespaceAndPath(com.fluxite.FluxiteMod.MODID, "animations/item/" + name + ".animation.json");
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    private ModItems() {}
}
