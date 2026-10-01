package com.fluxite.menu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Shared base for every Fluxite container screen. Tooltips used to drift per screen (some
 *  called renderTooltip explicitly, some relied on vanilla, RailgunScreen only drew its custom
 *  hovers) — this base guarantees vanilla slot tooltips on top of each screen's custom ones. */
public abstract class FluxiteScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {

    protected FluxiteScreen(T menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderCustomTooltips(graphics, mouseX, mouseY);
        renderTooltip(graphics, mouseX, mouseY);
    }

    /** Screen-specific hover tips (popup toggles, cube cells, bars). Slot tips always drawn by render(). */
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
    }
}
