package com.fluxite.menu;

import com.fluxite.block.AssemblerFaceMode;
import com.fluxite.block.FluxiteFurnaceBlock;
import com.fluxite.block.FluxiteFurnaceBlockEntity;
import com.fluxite.client.SidePopup;
import com.fluxite.energy.FeFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Furnace GUI: energy bar on top, four lanes with a vertical progress bar between input and
 *  output, upgrade column on the right, and the same side popup as the assembler. */
public class FluxiteFurnaceScreen extends FluxiteScreen<FluxiteFurnaceMenu> {

    private static final int ENERGY_X = 8;
    private static final int ENERGY_Y = 33;
    private static final int ENERGY_W = 136;
    private static final int PROGRESS_LENGTH = 22;
    private static final int TOGGLE_X = 150;
    private static final int TOGGLE_Y = 24;
    private static final int TOGGLE_SIZE = 18;
    private static final int[] MODE_CELL_COLOR = {0xFF3A3F45, 0xFFD0D0D0, 0xFFA9C3E8};

    private boolean popupOpen;

    public FluxiteFurnaceScreen(FluxiteFurnaceMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = FluxiteFurnaceMenu.IMAGE_WIDTH;
        this.imageHeight = FluxiteFurnaceMenu.IMAGE_HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = FluxiteFurnaceMenu.INVENTORY_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        this.popupOpen = false;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        FluxiteFurnaceBlockEntity be = this.menu.blockEntity;
        AdvancedModularMachineScreen.drawNineSlice(g, x, y, this.imageWidth, this.imageHeight);
        AdvancedModularMachineScreen.drawTitleBar(g, x, y, this.imageWidth);

        for (Slot slot : this.menu.slots) {
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            AdvancedModularMachineScreen.drawSlot(g, sx, sy);
            if (slot.index == FluxiteFurnaceBlockEntity.STORAGE_SLOT) {
                AdvancedModularMachineScreen.drawPowerIcon(g, sx, sy);
            } else if (slot.index == FluxiteFurnaceBlockEntity.UPGRADE_SLOT_A
                    || slot.index == FluxiteFurnaceBlockEntity.UPGRADE_SLOT_B) {
                AdvancedModularMachineScreen.drawUpgradeIcon(g, sx, sy);
            }
        }

        long stored = be.getEnergyStoredLong();
        long max = be.getMaxEnergyStoredLong();
        AdvancedModularMachineScreen.drawEnergyBar(g, x + ENERGY_X, y + ENERGY_Y, ENERGY_W, stored, max, 0xFF00E5FF);
        String text = FeFormat.format(stored) + " / " + FeFormat.format(max) + " FE";
        g.drawString(this.font, text, x + ENERGY_X + Math.max(0, (ENERGY_W - this.font.width(text)) / 2),
                y + ENERGY_Y - 10, 0xFFFFFF, true);

        int barBottom = y + FluxiteFurnaceMenu.OUTPUT_Y - 3;
        for (int lane = 0; lane < FluxiteFurnaceBlockEntity.LANES; lane++) {
            // The helper's x/y is its rotation base: the 7px bar appears at x + length, rising from y.
            int barLeft = x + FluxiteFurnaceMenu.LANE_X0 + lane * FluxiteFurnaceMenu.LANE_STEP + 4;
            AdvancedModularMachineScreen.drawVerticalProgressBar(g, barLeft - PROGRESS_LENGTH, barBottom,
                    PROGRESS_LENGTH, be.getProgress(lane), be.getRequiredTicks(lane), 0xFFFF7A32);
        }

        if (be.getSpeedPercent() > 0) {
            String speed = "Speed: " + (100 + be.getSpeedPercent()) + "%";
            g.drawString(this.font, speed, x + this.imageWidth - 8 - this.font.width(speed),
                    y + this.inventoryLabelY, 0x888888, false);
        }

        AdvancedModularMachineScreen.drawButton(g, x + TOGGLE_X, y + TOGGLE_Y, TOGGLE_SIZE, TOGGLE_SIZE,
                this.popupOpen, mouseX, mouseY);
        AdvancedModularMachineScreen.drawButtonIcon(g, x + TOGGLE_X, y + TOGGLE_Y, TOGGLE_SIZE, this.popupOpen);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xDDDDDD, false);
        g.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xDDDDDD, false);
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics g, int mouseX, int mouseY) {
        if (this.popupOpen) {
            FluxiteFurnaceBlockEntity be = this.menu.blockEntity;
            SidePopup.render(g, this.font, this.leftPos, this.topPos, facing(), be.getLevel(), be.getBlockPos(),
                    role -> role != SidePopup.Role.FRONT, this::colorFor, this::modeName, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.popupOpen) {
            SidePopup.Role role = SidePopup.roleAt(this.leftPos, this.topPos, mx, my);
            if (role != null) {
                applyRole(role, button);
                return true;
            }
            if (SidePopup.inBounds(this.leftPos, this.topPos, mx, my)) return true;
        }
        if (button == 0 && AdvancedModularMachineScreen.inRect(mx, my, this.leftPos + TOGGLE_X,
                this.topPos + TOGGLE_Y, TOGGLE_SIZE, TOGGLE_SIZE)) {
            this.popupOpen = !this.popupOpen;
            return true;
        }
        if (button == 0 && !this.popupOpen
                && AdvancedModularMachineScreen.inTitleBar(mx, my, this.leftPos, this.topPos, this.imageWidth)) {
            beginTitleBarDrag(mx, my);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        if (this.popupOpen && SidePopup.inBounds(this.leftPos, this.topPos, mouseX, mouseY)) return false;
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    private void applyRole(SidePopup.Role role, int button) {
        Direction dir = SidePopup.resolve(role, facing());
        if (this.minecraft == null || dir == null || !this.menu.blockEntity.isConfigurable(dir)) return;
        int id = dir.ordinal() + (button == 1 ? FluxiteFurnaceBlockEntity.BUTTON_SIDE_MODE_REVERSE : 0);
        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
    }

    private Direction facing() {
        var state = this.menu.blockEntity.getBlockState();
        return state.hasProperty(FluxiteFurnaceBlock.FACING) ? state.getValue(FluxiteFurnaceBlock.FACING) : Direction.NORTH;
    }

    private int colorFor(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, facing());
        return dir == null ? 0xFF161616 : MODE_CELL_COLOR[this.menu.blockEntity.getSideMode(dir).ordinal()];
    }

    private String modeName(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, facing());
        if (dir == null) return "-";
        AssemblerFaceMode mode = this.menu.blockEntity.getSideMode(dir);
        return switch (mode) {
            case OFF -> "Off";
            case NEUTRAL -> "Neutral";
            case PUSH -> "Push";
        };
    }
}
