package com.fluxite.menu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** The container GUI, drawn with the same chrome as every other Fluxite machine screen. */
public class FluxiteContainerScreen extends FluxiteScreen<FluxiteContainerMenu> {

    public FluxiteContainerScreen(FluxiteContainerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = FluxiteContainerMenu.IMAGE_WIDTH;
        this.imageHeight = FluxiteContainerMenu.IMAGE_HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = FluxiteContainerMenu.INVENTORY_X;
        this.inventoryLabelY = FluxiteContainerMenu.INVENTORY_LABEL_Y;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        AdvancedModularMachineScreen.drawNineSlice(g, x, y, this.imageWidth, this.imageHeight);
        AdvancedModularMachineScreen.drawTitleBar(g, x, y, this.imageWidth);
        for (Slot slot : this.menu.slots) {
            AdvancedModularMachineScreen.drawSlot(g, x + slot.x - 1, y + slot.y - 1);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xDDDDDD, false);
        g.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xDDDDDD, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mx, my, this.leftPos, this.topPos, this.imageWidth)) {
            beginTitleBarDrag(mx, my);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
