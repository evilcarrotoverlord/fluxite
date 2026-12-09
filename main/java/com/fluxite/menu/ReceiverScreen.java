package com.fluxite.menu;

import com.fluxite.energy.FeFormat;
import com.fluxite.menu.AdvancedModularMachineScreen;
import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.network.ReceiverBeamColourPacket;
import com.fluxite.network.SetMainReceiverPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

public class ReceiverScreen extends FluxiteScreen<ReceiverMenu> {

    private static final int LINE_X = 12;
    private static final int LINE_Y = 24;
    private static final int LINE_HEIGHT = 11;
    private static final int LINE_COUNT = 6;

    private static final int INFO_X = 12;
    private static final int INFO_Y = LINE_Y + LINE_HEIGHT * LINE_COUNT + 8;
    private static final int INFO_HEIGHT = LINE_HEIGHT * 5 + 8;

    private static final int BTN_W = 96;
    private static final int BTN_H = 14;
    private static final int BTN_A_X = LINE_X;
    private static final int BTN_B_X = BTN_A_X + BTN_W + 12;
    private static final int BTN_Y = INFO_Y + INFO_HEIGHT + 4;
    private static final int SWATCH_SIZE = 8;
    private static final int SWATCH_X = BTN_B_X + BTN_W + 6;

    public ReceiverScreen(ReceiverMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = SWATCH_X + SWATCH_SIZE + 10;
        this.imageHeight = BTN_Y + BTN_H + 10;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + BTN_A_X, y + BTN_Y, BTN_W, BTN_H)) {
            graphics.renderTooltip(font, Component.literal("Set this collector as your main receiver"), mouseX, mouseY);
        } else if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + BTN_B_X, y + BTN_Y, BTN_W, BTN_H)) {
            graphics.renderTooltip(font, Component.literal("Toggle the sun-beam colour"), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        AdvancedModularMachineScreen.drawNineSlice(graphics, x, y, imageWidth, imageHeight);
        AdvancedModularMachineScreen.drawTitleBar(graphics, x, y, imageWidth);

        graphics.fill(x + INFO_X - 4, y + INFO_Y - 4, x + imageWidth - 8, y + INFO_Y + INFO_HEIGHT, 0xFF1A1A1A);

        for (Slot slot : menu.slots) {
            AdvancedModularMachineScreen.drawSlot(graphics, x + slot.x - 1, y + slot.y - 1);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);

        ReceiverBlockEntity be = menu.blockEntity;
        int line = 0;

        String statusText;
        int statusColor;
        if (!be.isValidLocation()) {
            statusText = "Invalid location";
            statusColor = 0xFF7777;
        } else if (be.owner == null) {
            statusText = "Unowned";
            statusColor = 0x999999;
        } else if (!be.isMainReceiver) {
            // Only the owner's main receiver charges, so say that rather than a bare "Idle".
            statusText = "Not main receiver";
            statusColor = 0x999999;
        } else if (be.charging) {
            statusText = "Charging";
            statusColor = 0x55FF55;
        } else {
            statusText = "Idle";
            statusColor = 0xAADFFF;
        }

        String beamText = "";
        if (be.owner != null && be.isValidLocation()) {
            long dayTime = be.getLevel() != null ? be.getLevel().getDayTime() : -1L;
            if (dayTime >= 0) {
                long until = be.ticksUntilChargingWindow(dayTime);
                if (until == 0) {
                    long remaining = be.chargingWindowRemaining(dayTime);
                    beamText = "Beam " + ((remaining + 19) / 20) + "s left";
                } else {
                    beamText = "Beam in " + ((until + 19) / 20) + "s";
                }
            }
        }

        if (!beamText.isEmpty()) {
            graphics.drawString(font, statusText + "    " + beamText, LINE_X, LINE_Y + LINE_HEIGHT * line++, statusColor, false);
        } else {
            graphics.drawString(font, statusText, LINE_X, LINE_Y + LINE_HEIGHT * line++, statusColor, false);
        }

        graphics.drawString(font, "Rings: " + be.completedRingCount,
                LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xA0A0A0, false);

        int totalCaps = be.linkedCapacitorCount + be.linkedInfusedCapacitorCount + be.linkedSynapticCapacitorCount;
        graphics.drawString(font, "Capacitors: " + totalCaps,
                LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xA0A0A0, false);

        graphics.drawString(font, "Transformers: " + be.transformerCount,
                LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xA0A0A0, false);

        String capacityText = "Capacity: " + FeFormat.format(be.storedEnergy)
                + " / " + FeFormat.format(be.getCapacity()) + " RF";
        graphics.drawString(font, capacityText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xAADFFF, false);

        String transferText = "Output " + FeFormat.format(be.lastOutputPerTick)
                + " / " + FeFormat.format(be.transferRatePerTick) + " RF/t";
        if (be.charging && be.lastChargedPerTick > 0) {
            transferText += "  IN: " + FeFormat.format(be.lastChargedPerTick) + " RF/t";
        }
        graphics.drawString(font, transferText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0x77DD77, false);

        int infoLine = 0;
        String ownerName = "Unknown";
        if (be.owner != null) {
            var playerInfo = Minecraft.getInstance().getConnection().getPlayerInfo(be.owner);
            if (playerInfo != null) {
                ownerName = playerInfo.getProfile().getName();
            }
        }
        graphics.drawString(font, "Owner: " + ownerName, INFO_X, INFO_Y + LINE_HEIGHT * infoLine++, 0xA0A0A0, false);

        graphics.drawString(font, "Network: " + FeFormat.format(be.networkStoredEnergy)
                + " / " + FeFormat.format(be.networkCapacity) + " RF", INFO_X, INFO_Y + LINE_HEIGHT * infoLine++, 0xAADFFF, false);

        graphics.drawString(font, "Generation: " + FeFormat.format(be.networkGenerationPerTick) + " RF/t",
                INFO_X, INFO_Y + LINE_HEIGHT * infoLine++, 0x77DD77, false);

        graphics.drawString(font, "Sails: " + be.networkSailsWithoutFrames,
                INFO_X, INFO_Y + LINE_HEIGHT * infoLine++, 0xA0A0A0, false);

        graphics.drawString(font, "Frames: " + be.networkCompletedFrames,
                INFO_X, INFO_Y + LINE_HEIGHT * infoLine++, 0xA0A0A0, false);

        int by = BTN_Y;
        // Both buttons are refused by the server unless this receiver belongs to us, so reflect
        // that here rather than offering a control that silently does nothing.
        Player viewingPlayer = Minecraft.getInstance().player;
        boolean mine = be.owner == null || (viewingPlayer != null && be.owner.equals(viewingPlayer.getUUID()));

        int mainBtnX = BTN_A_X;
        String mainText = be.isMainReceiver ? "Main Receiver" : "Set Main Receiver";
        AdvancedModularMachineScreen.drawButton(graphics, mainBtnX, by, BTN_W, BTN_H, be.isMainReceiver && mine, mouseX, mouseY);
        graphics.drawString(font, mainText, mainBtnX + (BTN_W - font.width(mainText)) / 2, by + 3,
                be.isMainReceiver ? 0x55FF55 : (mine ? 0xDDDDDD : 0x777777), false);

        int colourBtnX = BTN_B_X;
        String colourText = be.usePlayerColour ? "Player beam" : "Yellow beam";
        AdvancedModularMachineScreen.drawButton(graphics, colourBtnX, by, BTN_W, BTN_H, be.usePlayerColour && mine, mouseX, mouseY);
        graphics.drawString(font, colourText, colourBtnX + (BTN_W - font.width(colourText)) / 2, by + 3,
                be.usePlayerColour ? 0x55FF55 : (mine ? 0xDDDDDD : 0x777777), false);

        int swatchX = SWATCH_X;
        int swatchY = by + (BTN_H - SWATCH_SIZE) / 2;
        int swatchBg = 0xFF333333;
        graphics.fill(swatchX, swatchY, swatchX + SWATCH_SIZE, swatchY + SWATCH_SIZE, swatchBg | 0xFF000000);
        graphics.fill(swatchX + 1, swatchY + 1, swatchX + SWATCH_SIZE - 1, swatchY + SWATCH_SIZE - 1,
                be.beamColor | 0xFF000000);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
            beginTitleBarDrag(mouseX, mouseY);
            return true;
        }
        if (button == 0) {
            // The server rejects both of these for a receiver owned by another player, so don't
            // send them in the first place.
            Player viewingPlayer = Minecraft.getInstance().player;
            ReceiverBlockEntity target = menu.blockEntity;
            boolean mine = target.owner == null
                    || (viewingPlayer != null && target.owner.equals(viewingPlayer.getUUID()));
            if (!mine) return false;
            double by = topPos + BTN_Y;
            double mainBtnScreenX = leftPos + BTN_A_X;
            if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, (int) mainBtnScreenX, (int) by, BTN_W, BTN_H)) {
                PacketDistributor.sendToServer(new SetMainReceiverPacket(menu.blockEntity.getBlockPos()));
                return true;
            }
            double colourBtnScreenX = leftPos + BTN_B_X;
            if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, (int) colourBtnScreenX, (int) by, BTN_W, BTN_H)) {
                PacketDistributor.sendToServer(new ReceiverBeamColourPacket(menu.blockEntity.getBlockPos()));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
