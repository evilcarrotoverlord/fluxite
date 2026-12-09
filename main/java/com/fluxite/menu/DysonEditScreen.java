package com.fluxite.menu;

import com.fluxite.client.gui.SphereCubeWidget;
import com.fluxite.network.DysonEditTogglePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Collections;

public class DysonEditScreen extends Screen {
    private static final int CUBE_CENTER_X = 130;
    private static final int CUBE_CENTER_Y = 142;
    private static final int CUBE_RADIUS = 55;

    private final SphereCubeWidget cubeWidget = new SphereCubeWidget();

    public DysonEditScreen() {
        super(Component.literal("Dyson Editor"));
    }

    @Override
    protected void init() {
        super.init();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = 0; // screen coords
        // background
        graphics.fill(0, 0, width, height, 0x80000000);
        String title = "Dyson Editor (admin) - click a cell to toggle full/empty";
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
        int cx = width / 2;
        int cy = height / 2;
        float gameTimeT = Minecraft.getInstance().level != null
                ? Minecraft.getInstance().level.getGameTime() + partialTick : 0f;
        cubeWidget.render(graphics, cx, cy, CUBE_RADIUS, mouseX, mouseY,
                -1, -1, null, gameTimeT);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int cx = width / 2, cy = height / 2;
        if (cubeWidget.mouseClicked(mouseX, mouseY, button, cx, cy, CUBE_RADIUS)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        int cx = width / 2, cy = height / 2;
        boolean handled = cubeWidget.mouseReleased(mouseX, mouseY, cx, cy, CUBE_RADIUS, (face, pixel) -> {
            PacketDistributor.sendToServer(new DysonEditTogglePacket(face, pixel));
        });
        return handled || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        int cx = width / 2, cy = height / 2;
        if (cubeWidget.mouseDragged(dx, dy, cx, cy, CUBE_RADIUS)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int cx = width / 2, cy = height / 2;
        if (cubeWidget.isOver(mouseX, mouseY, cx, cy, CUBE_RADIUS)) {
            if (cubeWidget.mouseScrolled(verticalAmount)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}