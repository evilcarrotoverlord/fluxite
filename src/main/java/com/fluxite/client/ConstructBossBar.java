package com.fluxite.client;

import com.fluxite.menu.AdvancedModularMachineScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class ConstructBossBar {

    private static final int BAR_WIDTH = 182;

    private ConstructBossBar() {}

    /** Draws the construct's bar with the same art as the machine UI energy bars. */
    @SubscribeEvent
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        Component name = event.getBossEvent().getName();
        if (!(name.getContents() instanceof TranslatableContents contents)
                || !contents.getKey().equals("fluxite.boss.construct")) {
            return;
        }
        event.setCanceled(true);
        event.setIncrement(23);
        GuiGraphics g = event.getGuiGraphics();
        AdvancedModularMachineScreen.drawEnergyBar(g, event.getX(), event.getY(), BAR_WIDTH,
                Math.round(event.getBossEvent().getProgress() * 1000), 1000, 0xFF24E0E0, 3);
        g.drawCenteredString(Minecraft.getInstance().font, name,
                event.getX() + BAR_WIDTH / 2, event.getY() - 9, 0xFFFFFF);
    }
}
