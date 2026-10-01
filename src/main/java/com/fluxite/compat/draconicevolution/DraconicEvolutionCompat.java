package com.fluxite.compat.draconicevolution;

import com.fluxite.FluxiteMod;
import com.fluxite.item.FluxiteGeoBlockItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registration for everything the Infusion Bridge adds. Only ever touched when Draconic Evolution
 * is on the classpath (ModList.isLoaded("draconicevolution")) - FluxiteMod guards init() and
 * ModCapabilities/ClientSetup/ModCreativeTabs guard their uses, so none of the DE-referencing
 * classes below are ever loaded without DE present.
 */
public final class DraconicEvolutionCompat {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(FluxiteMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(FluxiteMod.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, FluxiteMod.MODID);

    public static final DeferredBlock<InfusionBridgeBlock> INFUSION_BRIDGE =
            BLOCKS.register("infusion_bridge", () -> new InfusionBridgeBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_PURPLE)
                            .strength(4.0f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            // The geo model doesn't fill a full cube; without this the block counts
                            // as a solid opaque cube, causing dark shading and culled neighbours.
                            .noOcclusion()));

    public static final DeferredItem<FluxiteGeoBlockItem> INFUSION_BRIDGE_ITEM =
            ITEMS.register("infusion_bridge", () -> new FluxiteGeoBlockItem(INFUSION_BRIDGE.get(),
                    new Item.Properties(), geo("infusion_bridge.geo.json"), texture("fluxiteblock"),
                    anim("infusion_bridge")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InfusionBridgeBlockEntity>> INFUSION_BRIDGE_BE =
            BLOCK_ENTITIES.register("infusion_bridge", () -> BlockEntityType.Builder.of(
                    InfusionBridgeBlockEntity::new, INFUSION_BRIDGE.get()).build(null));

    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }

    /** The intake face follows the block's mount rotation (intake = the model's east face carried
     *  through mountRotation, e.g. EAST with FACING=NORTH on the floor). The output face exposes
     *  nothing: each exchange pushes the fragment straight into the output neighbour's own handler.
     *  Other faces expose nothing so hoppers/pipes only interact with the bridge through its port. */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, INFUSION_BRIDGE_BE.get(), (be, side) -> {
            if (be instanceof InfusionBridgeBlockEntity bridge && side == bridge.intakeDirection()) {
                return bridge.intakeHandler();
            }
            return null;
        });
    }

    private static ResourceLocation geo(String file) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/" + file);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/" + name + ".png");
    }

    private static ResourceLocation anim(String name) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "animations/item/" + name + ".animation.json");
    }

    private DraconicEvolutionCompat() {}
}