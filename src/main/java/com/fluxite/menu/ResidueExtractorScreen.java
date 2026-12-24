package com.fluxite.menu;

import com.fluxite.block.ResidueExtractorBlock;
import com.fluxite.block.ResidueExtractorBlockEntity;
import com.fluxite.block.ResidueExtractorFaceMode;
import com.fluxite.client.SidePopup;
import com.fluxite.energy.FeFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Extractor GUI: power bar, crystal slot feeding a progress bar, battery/upgrade column, the
 *  27-slot output buffer, and the shared side popup (left-click Off -> Input -> Output,
 *  right-click backwards). */
public class ResidueExtractorScreen extends FluxiteScreen<ResidueExtractorMenu> {

    private static final int BAR_X = 8;
    private static final int ENERGY_Y = 30;
    private static final int BAR_WIDTH = 100;
    private static final int PROGRESS_X = 34;
    private static final int PROGRESS_Y = 51;
    private static final int PROGRESS_WIDTH = 92;
    private static final int TOGGLE_X = 126;
    private static final int TOGGLE_Y = 24;
    private static final int TOGGLE_SIZE = 18;

    private static final int INPUT_COLOR = 0xFFE8B0A9;
    private static final int OUTPUT_COLOR = 0xFFA9C3E8;
    private static final int OFF_COLOR = 0xFF3A3F45;

    private boolean popupOpen = false;

    public ResidueExtractorScreen(ResidueExtractorMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
        this.imageWidth = 176;
        this.imageHeight = 224;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 132;
    }

    @Override
    protected void init() {
        super.init();
        popupOpen = false;
    }

    private Direction facing() {
        var state = menu.blockEntity.getBlockState();
        return state.hasProperty(ResidueExtractorBlock.FACING) ? state.getValue(ResidueExtractorBlock.FACING) : Direction.NORTH;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (popupOpen) {
            SidePopup.Role role = SidePopup.roleAt(leftPos, topPos, mouseX, mouseY);
            if (role != null) {
                Direction dir = SidePopup.resolve(role, facing());
                if (dir != null && minecraft != null && menu.blockEntity.isConfigurable(dir)) {
                    int id = ResidueExtractorBlockEntity.BUTTON_SIDE_MODE_BASE + dir.ordinal()
                            + (button == 1 ? ResidueExtractorBlockEntity.BUTTON_SIDE_MODE_REVERSE : 0);
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
                }
                return true;
            }
            if (SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) return true;
        }
        if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + TOGGLE_X, topPos + TOGGLE_Y, TOGGLE_SIZE, TOGGLE_SIZE)) {
            popupOpen = !popupOpen;
            return true;
        }
        if (button == 0 && !popupOpen && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
            beginTitleBarDrag(mouseX, mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        if (popupOpen && SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) return false;
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xDDDDDD, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xDDDDDD, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        AdvancedModularMachineScreen.drawNineSlice(graphics, x, y, imageWidth, imageHeight);
        AdvancedModularMachineScreen.drawTitleBar(graphics, x, y, imageWidth);

        for (Slot slot : menu.slots) {
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            AdvancedModularMachineScreen.drawSlot(graphics, sx, sy);
            if (slot instanceof SlotItemHandler handlerSlot) {
                int index = handlerSlot.getSlotIndex();
                if (index == ResidueExtractorBlockEntity.BATTERY_SLOT) {
                    AdvancedModularMachineScreen.drawPowerIcon(graphics, sx, sy);
                } else if (index == ResidueExtractorBlockEntity.UPGRADE_SLOT_A
                        || index == ResidueExtractorBlockEntity.UPGRADE_SLOT_B) {
                    AdvancedModularMachineScreen.drawUpgradeIcon(graphics, sx, sy);
                }
            }
        }

        ResidueExtractorBlockEntity be = menu.blockEntity;

        long stored = be.getEnergyStoredLong();
        long max = be.getMaxEnergyStoredLong();
        AdvancedModularMachineScreen.drawEnergyBar(graphics, x + BAR_X, y + ENERGY_Y, BAR_WIDTH, stored, max, 0xFF00E5FF);
        String energy = FeFormat.format(stored) + " / " + FeFormat.format(max) + " FE";
        graphics.drawString(font, energy, x + BAR_X + Math.max(0, (BAR_WIDTH - font.width(energy)) / 2),
                y + ENERGY_Y - 10, 0xFFFFFF, true);

        long total = be.getTotalLoaded();
        long done = total - be.getRemaining();
        AdvancedModularMachineScreen.drawEnergyBar(graphics, x + PROGRESS_X, y + PROGRESS_Y, PROGRESS_WIDTH,
                be.getRemaining() > 0 ? done : 0, Math.max(1, total), 0xFFB070FF, 4);

        String status = switch (be.getStatus()) {
            case ResidueExtractorBlockEntity.STATUS_WORKING -> String.format("%,d left", be.getRemaining());
            case ResidueExtractorBlockEntity.STATUS_NO_POWER -> "No power";
            case ResidueExtractorBlockEntity.STATUS_OUTPUT_FULL -> "Output full";
            default -> "Insert a crystal";
        };
        boolean stalled = be.getStatus() == ResidueExtractorBlockEntity.STATUS_NO_POWER
                || be.getStatus() == ResidueExtractorBlockEntity.STATUS_OUTPUT_FULL;
        graphics.drawString(font, status, x + PROGRESS_X + (PROGRESS_WIDTH - font.width(status)) / 2,
                y + PROGRESS_Y + 13, stalled ? 0xFF7060 : 0xBBBBBB, true);

        String rate = be.getItemsPerSecond() + "/s  " + FeFormat.format(be.getFePerSecond() / 20) + " FE/t";
        graphics.drawString(font, rate, x + imageWidth - 8 - font.width(rate), y + inventoryLabelY, 0x888888, false);

        AdvancedModularMachineScreen.drawButton(graphics, x + TOGGLE_X, y + TOGGLE_Y, TOGGLE_SIZE, TOGGLE_SIZE,
                popupOpen, mouseX, mouseY);
        AdvancedModularMachineScreen.drawButtonIcon(graphics, x + TOGGLE_X, y + TOGGLE_Y, TOGGLE_SIZE, popupOpen);
    }

    private static String modeName(ResidueExtractorFaceMode mode) {
        return switch (mode) {
            case OFF -> "Off";
            case INPUT -> "Input (crystals)";
            case OUTPUT -> "Output (materials)";
        };
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        ResidueExtractorBlockEntity be = menu.blockEntity;
        if (popupOpen) {
            Direction facing = facing();
            SidePopup.render(graphics, font, leftPos, topPos, facing, be.getLevel(), be.getBlockPos(),
                    role -> role != SidePopup.Role.FRONT,
                    role -> {
                        Direction dir = SidePopup.resolve(role, facing);
                        if (dir == null) return OFF_COLOR;
                        return switch (be.getSideMode(dir)) {
                            case OFF -> OFF_COLOR;
                            case INPUT -> INPUT_COLOR;
                            case OUTPUT -> OUTPUT_COLOR;
                        };
                    },
                    role -> {
                        Direction dir = SidePopup.resolve(role, facing);
                        return dir == null ? "-" : modeName(be.getSideMode(dir));
                    },
                    mouseX, mouseY);
            return;
        }
        if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, leftPos + TOGGLE_X, topPos + TOGGLE_Y, TOGGLE_SIZE, TOGGLE_SIZE)) {
            graphics.renderTooltip(font, Component.literal("Side config (power accepted on all sides)"), mouseX, mouseY);
        }
    }
}
