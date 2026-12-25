package com.fluxite.client;

import com.fluxite.client.renderer.AnomalyItemRenderer;
import com.fluxite.client.renderer.AnomalyRender;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModItems;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

import java.io.IOException;

/** Anomaly shader and anomaly item renderer. */
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class ConstructClientEvents {

    private ConstructClientEvents() {}

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath("fluxite", "rendertype_anomaly"),
                        DefaultVertexFormat.POSITION_COLOR),
                AnomalyRender::setShader);
    }

    @SubscribeEvent
    public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        IClientItemExtensions extensions = new IClientItemExtensions() {
            private AnomalyItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new AnomalyItemRenderer();
                return renderer;
            }
        };
        event.registerItem(extensions, ModItems.FLUXITE_ANOMALY.get());
        event.registerItem(extensions, ModBlocks.ANOMALY_BLOCK.get().asItem());
    }
}
