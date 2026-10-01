package com.fluxite.menu;

import com.fluxite.energy.FeFormat;
import com.fluxite.menu.AdvancedModularMachineScreen;
import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.network.ReceiverBeamColourPacket;
import com.fluxite.network.SetMainReceiverPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

/** Receiver/Collector's screen: a pure status panel with no player inventory - the menu has no
 *  item slots (capacitor upgrades enter by right-clicking the block, see BaseCapacitorBlock), so
 *  this just reads out the collector's own bank and the owner's whole network. */
public class ReceiverScreen extends FluxiteScreen<ReceiverMenu> {

    private static final int LINE_X = 12;
    private static final int LINE_Y = 24;
    private static final int LINE_HEIGHT = 11;
    private static final int LINE_COUNT = 11;

    // Buttons share the bottom row of the panel, side by side and thicker: set-main-receiver on
    // the left, the beam-colour toggle on the right (its swatch sits just to the right of it).
    private static final int BTN_W = 96;
    private static final int BTN_H = 14;
    private static final int BTN_A_X = LINE_X;
    private static final int BTN_B_X = BTN_A_X + BTN_W + 12;
    private static final int BTN_Y = LINE_Y + LINE_HEIGHT * LINE_COUNT + 4;
    private static final int SWATCH_SIZE = 8;
    private static final int SWATCH_X = BTN_B_X + BTN_W + 6;

    // Title-bar dragging (shared chrome, see AdvancedModularMachineScreen)
    private boolean dragging;
    private double dragOffX, dragOffY;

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
        } else if (be.charging) {
            statusText = "Charging...";
            statusColor = 0x55FF55;
        } else {
            statusText = "Idle";
            statusColor = 0xAADFFF;
        }
        graphics.drawString(font, statusText, LINE_X, LINE_Y + LINE_HEIGHT * line++, statusColor, false);

        if (be.owner != null && be.isValidLocation()) {
            long dayTime = be.getLevel() != null ? be.getLevel().getDayTime() : -1L;
            if (dayTime >= 0) {
                long until = be.ticksUntilChargingWindow(dayTime);
                if (until == 0) {
                    long remaining = be.chargingWindowRemaining(dayTime);
                    String beamText = "Beam active: " + ((remaining + 19) / 20) + "s left";
                    graphics.drawString(font, beamText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0x55FF55, false);
                } else {
                    String beamText = "Beam in: " + ((until + 19) / 20) + "s";
                    graphics.drawString(font, beamText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xFFAA55, false);
                }
            }
        }

        graphics.drawString(font, "Rings: " + be.completedRingCount,
                LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xA0A0A0, false);

        StringBuilder caps = new StringBuilder();
        if (be.linkedCapacitorCount > 0) {
            caps.append(be.linkedCapacitorCount).append("(normal)");
        }
        if (be.linkedInfusedCapacitorCount > 0) {
            if (caps.length() > 0) caps.append(" ");
            caps.append(be.linkedInfusedCapacitorCount).append("(infused)");
        }
        if (be.linkedSynapticCapacitorCount > 0) {
            if (caps.length() > 0) caps.append(" ");
            caps.append(be.linkedSynapticCapacitorCount).append("(synaptic)");
        }
        graphics.drawString(font, "Capacitors: " + caps, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xA0A0A0, false);

        graphics.drawString(font, "Transformers: " + be.transformerCount,
                LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xA0A0A0, false);

        String transferText = "Transfer: " + FeFormat.format(be.lastOutputPerTick)
                + " / " + FeFormat.format(be.transferRatePerTick) + " FE/t";
        graphics.drawString(font, transferText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0x77DD77, false);

        String chargeText = "Charging: +" + FeFormat.format(be.lastChargedPerTick) + " FE/t into structure";
        graphics.drawString(font, chargeText, LINE_X, LINE_Y + LINE_HEIGHT * line++, be.charging ? 0x55FF55 : 0x777777, false);

        String collectorText = "Collector: " + FeFormat.format(be.storedEnergy) + " / " + FeFormat.format(be.getCapacity()) + " FE";
        graphics.drawString(font, collectorText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xAADFFF, false);

        String networkText = "Network: " + FeFormat.format(be.networkStoredEnergy) + " / " + FeFormat.format(be.networkCapacity) + " FE";
        graphics.drawString(font, networkText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xAADFFF, false);

        String generationText = "+" + FeFormat.format(be.networkGenerationPerTick) + " FE/t";
        graphics.drawString(font, generationText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0x77DD77, false);

        String sailsText = "Sails: " + be.networkTotalSails;
        graphics.drawString(font, sailsText, LINE_X, LINE_Y + LINE_HEIGHT * line++, 0xA0A0A0, false);

        // Real chrome buttons (shared GUI sheet) - the "Set/Main Receiver" toggle and the beam
        // colour toggle each render pressed when their remote side is active, with a label on top.
        // renderLabels is drawn inside AbstractContainerScreen's leftPos/topPos translate, so
        // these use window-local coords (mouseClicked hits the same spots in screen space).
        int by = BTN_Y;
        int mainBtnX = BTN_A_X;
        String mainText = be.isMainReceiver ? "Main Receiver" : "Set Main Receiver";
        AdvancedModularMachineScreen.drawButton(graphics, mainBtnX, by, BTN_W, BTN_H, be.isMainReceiver, mouseX, mouseY);
        graphics.drawString(font, mainText, mainBtnX + (BTN_W - font.width(mainText)) / 2, by + 3,
                be.isMainReceiver ? 0x55FF55 : 0xDDDDDD, false);

        int colourBtnX = BTN_B_X;
        String colourText = be.usePlayerColour ? "Player beam" : "Yellow beam";
        AdvancedModularMachineScreen.drawButton(graphics, colourBtnX, by, BTN_W, BTN_H, be.usePlayerColour, mouseX, mouseY);
        graphics.drawString(font, colourText, colourBtnX + (BTN_W - font.width(colourText)) / 2, by + 3,
                be.usePlayerColour ? 0x55FF55 : 0xDDDDDD, false);

        int swatchX = SWATCH_X;
        int swatchY = by + (BTN_H - SWATCH_SIZE) / 2;
        int swatchBg = 0xFF333333;
        graphics.fill(swatchX, swatchY, swatchX + SWATCH_SIZE, swatchY + SWATCH_SIZE, swatchBg | 0xFF000000);
        graphics.fill(swatchX + 1, swatchY + 1, swatchX + SWATCH_SIZE - 1, swatchY + SWATCH_SIZE - 1,
                be.beamColor | 0xFF000000);
    }

    // ─── INPUT (title bar drag) ──────────────────────────────────────────────

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
            dragging = true;
            dragOffX = mouseX - leftPos;
            dragOffY = mouseY - topPos;
            return true;
        }
        if (button == 0) {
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

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging) {
            leftPos = Mth.clamp((int) (mouseX - dragOffX), 0, Math.max(0, width - imageWidth));
            topPos = Mth.clamp((int) (mouseY - dragOffY), 0, Math.max(0, height - imageHeight));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }
}