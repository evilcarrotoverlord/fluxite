package com.fluxite.menu;

import com.fluxite.block.HeaterBlockEntity;
import com.fluxite.menu.FluxiteScreen;
import com.fluxite.network.HeaterRadiusPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

public class HeaterScreen extends FluxiteScreen<HeaterMenu> {
    private static final int SLIDER_X = 20;
    private static final int SLIDER_Y = 40;
    private static final int SLIDER_W = 120;
    private boolean dragging = false;

    public HeaterScreen(HeaterMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        AdvancedModularMachineScreen.drawNineSlice(graphics, x, y, imageWidth, imageHeight);
        AdvancedModularMachineScreen.drawTitleBar(graphics, x, y, imageWidth);
        for (Slot slot : menu.slots) {
            AdvancedModularMachineScreen.drawSlot(graphics, x + slot.x - 1, y + slot.y - 1);
        }

        HeaterBlockEntity be = menu.blockEntity;
        AdvancedModularMachineScreen.drawEnergyBar(graphics, x + 8, y + 22, imageWidth - 16, be.storedEnergy, be.CAPACITY, 0xFFFF5555);

        int sx = x + SLIDER_X;
        int sy = y + SLIDER_Y;
        graphics.fill(sx, sy, sx + SLIDER_W, sy + 4, 0xFF181818);
        int knob = sx + (be.radius - 16) * SLIDER_W / (32 - 16);
        graphics.fill(knob, sy - 2, knob + 4, sy + 6, 0xFFFFFFFF);
        graphics.drawString(font, "Radius: " + be.radius, sx, sy - 12, 0xFFFFFF, false);
        graphics.drawString(font, "RF/t: " + be.consumptionPerTick(), sx, sy + 10, 0xFFFFFF, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = leftPos + SLIDER_X;
        int y = topPos + SLIDER_Y;
        if (button == 0 && mouseX >= x && mouseX <= x + SLIDER_W && mouseY >= y - 4 && mouseY <= y + 8) {
            dragging = true;
            updateRadius(mouseX);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging) {
            updateRadius(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateRadius(double mouseX) {
        int x = leftPos + SLIDER_X;
        int frac = (int) ((mouseX - x) / SLIDER_W * (32 - 16));
        int r = 16 + Math.max(0, Math.min(32 - 16, frac));
        menu.blockEntity.radius = r;
        PacketDistributor.sendToServer(new HeaterRadiusPacket(menu.blockEntity.getBlockPos(), r));
    }
}