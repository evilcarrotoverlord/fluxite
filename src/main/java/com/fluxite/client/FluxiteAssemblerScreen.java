package com.fluxite.client;

import com.fluxite.block.AssemblerFaceMode;
import com.fluxite.block.FluxiteAssemblerBlock;
import com.fluxite.block.FluxiteAssemblerBlockEntity;
import com.fluxite.energy.FeFormat;
import com.fluxite.menu.AdvancedModularMachineScreen;
import com.fluxite.menu.FluxiteAssemblerMenu;
import com.fluxite.menu.FluxiteScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Assembler GUI. The slot grid must match FluxiteAssemblerMenu's; chrome comes from the shared
 *  AdvancedModularMachineScreen. The battery slot carries the power icon and the two upgrade
 *  slots the upgrade icon, both centered in their cells from the shared master sheet.
 *
 *  Side popup: the shared SidePopup configured for the five non-display faces (UP/DOWN/LEFT/
 *  RIGHT/BACK - the front cell is greyed since the display face is always OFF). Left-click
 *  cycles a face forward (OFF -> NEUTRAL -> PUSH), right-click backwards. Each cell colour
 *  matches the plate's renderer tint and shows a thumbnail of the block next to that face. */
public class FluxiteAssemblerScreen extends FluxiteScreen<FluxiteAssemblerMenu> {

    private static final int ENERGY_BAR_X = 8;
    private static final int ENERGY_BAR_Y = 30;
    private static final int ENERGY_BAR_WIDTH = 100;
    private static final int ENERGY_BAR_HEIGHT = 7;

    /** Vertical craft-time progress bar, drawn with drawVerticalProgressBar's ROTATION BASE
     *  (x/y is the base, NOT the top-left): the -90deg transform renders the visible bar's
     *  LEFT edge at (x + length) and its BOTTOM at y, hanging UP. We want the bar's top level
     *  with the battery ("FE storage upgrade") slot and tucked against the right column, so
     *  X = visibleLeft(132) - length(56) = 76 and Y = visibleBottom(75). Visible result: screen
     *  x+132..x+138 / y+19..y+75, right beside the battery slot's backing top (y+19). */
    private static final int PROGRESS_BAR_X = 76;
    private static final int PROGRESS_BAR_Y = 95;
    private static final int PROGRESS_BAR_WIDTH = 7;
    private static final int PROGRESS_BAR_HEIGHT = 56;

    private static final int TOGGLE_BUTTON_X = 150;
    private static final int TOGGLE_BUTTON_Y = 80;
    private static final int TOGGLE_BUTTON_SIZE = 18;

    private static final int COLOR_BLANK = 0xFF161616;
    private static final int[] MODE_CELL_COLOR = {
            0xFF3A3F45, // OFF (dark, plate hidden)
            0xFFD0D0D0, // NEUTRAL (uncoloured base plate)
            0xFFA9C3E8  // PUSH (muted blue)
    };

    private boolean popupOpen = false;

    private boolean dragging;
    private double dragOffX, dragOffY;

    public FluxiteAssemblerScreen(FluxiteAssemblerMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
        this.imageWidth = 176;
        this.imageHeight = 222;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = imageHeight - 96;
    }

    @Override
    protected void init() {
        super.init();
        popupOpen = false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (popupOpen) {
            SidePopup.Role role = SidePopup.roleAt(leftPos, topPos, mouseX, mouseY);
            if (role != null) {
                applyRole(role, button);
                return true;
            }
            if (SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) {
                return true;
            }
        }
        if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY, leftPos + TOGGLE_BUTTON_X, topPos + TOGGLE_BUTTON_Y, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE)) {
            popupOpen = !popupOpen;
            return true;
        }
        if (button == 0 && !popupOpen && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
            dragging = true;
            dragOffX = mouseX - leftPos;
            dragOffY = mouseY - topPos;
            return true;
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

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        if (SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) return false;
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    /** Sends a forward cycle (left) or reverse cycle (right) for the resolved face; the menu
     *  ignores it if the face isn't configurable. */
    private void applyRole(SidePopup.Role role, int button) {
        if (minecraft == null) return;
        Direction dir = SidePopup.resolve(role, facing());
        if (dir == null || !menu.blockEntity.isConfigurable(dir)) return;

        int id = FluxiteAssemblerBlockEntity.BUTTON_SIDE_MODE_BASE + dir.ordinal()
                + (button == 1 ? FluxiteAssemblerBlockEntity.BUTTON_SIDE_MODE_REVERSE : 0);
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private Direction facing() {
        var state = menu.blockEntity.getBlockState();
        return state.hasProperty(FluxiteAssemblerBlock.FACING) ? state.getValue(FluxiteAssemblerBlock.FACING) : Direction.NORTH;
    }

    /** Face-mode colour for a popup role; only the four configurable roles are ever painted. */
    private int colorFor(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, facing());
        if (dir == null) return COLOR_BLANK;
        AssemblerFaceMode mode = menu.blockEntity.getSideMode(dir);
        return MODE_CELL_COLOR[mode.ordinal()];
    }

    /** The popup configures every side except the display face (FRONT) - that one is always OFF. */
    private boolean enabled(SidePopup.Role role) {
        if (role == SidePopup.Role.FRONT) return false;
        return role == SidePopup.Role.UP || role == SidePopup.Role.DOWN
                || role == SidePopup.Role.LEFT || role == SidePopup.Role.RIGHT
                || role == SidePopup.Role.BACK;
    }

    /** Face mode name for an enabled role (used by the shared popup's hover tooltip). */
    private String modeName(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, facing());
        if (dir == null) return "-";
        return faceName(menu.blockEntity.getSideMode(dir));
    }

    /** Compact per-face readout for the toggle tooltip, e.g. "E Push W Pull Up Off Down Off". */
    private String sidesSummary() {
        StringBuilder sb = new StringBuilder();
        for (Direction dir : FluxiteAssemblerBlockEntity.CONFIGURABLE_SIDES) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(shortName(dir)).append(' ').append(faceName(menu.blockEntity.getSideMode(dir)));
        }
        return sb.toString();
    }

    private static String shortName(Direction dir) {
        return switch (dir) {
            case EAST -> "E";
            case WEST -> "W";
            case UP -> "Up";
            case DOWN -> "Down";
            case NORTH -> "N";
            case SOUTH -> "S";
        };
    }

    private static String faceName(AssemblerFaceMode mode) {
        return switch (mode) {
            case OFF -> "Off";
            case NEUTRAL -> "Neutral";
            case PUSH -> "Push";
        };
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
            if (isBatterySlot(slot)) {
                AdvancedModularMachineScreen.drawPowerIcon(graphics, sx, sy);
            } else if (isUpgradeSlot(slot)) {
                AdvancedModularMachineScreen.drawUpgradeIcon(graphics, sx, sy);
            }
        }

        renderEnergyBar(graphics, x, y);
        renderProgressBar(graphics, x, y);
        renderSpeedIndicator(graphics, x, y);
        renderToggleButton(graphics, x, y, mouseX, mouseY);
    }

    private void renderSpeedIndicator(GuiGraphics graphics, int x, int y) {
        FluxiteAssemblerBlockEntity be = menu.blockEntity;
        int speed = be.getSpeedPercent();
        if (speed <= 0) return;
        String text = "Speed: " + (100 + speed) + "%";
        int textWidth = font.width(text);
        int textX = x + imageWidth - 8 - textWidth;
        int textY = y + inventoryLabelY;
        graphics.drawString(font, text, textX, textY, 0x888888, false);
    }

    private void renderToggleButton(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        int bx = x + TOGGLE_BUTTON_X;
        int by = y + TOGGLE_BUTTON_Y;
        AdvancedModularMachineScreen.drawButton(graphics, bx, by, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE, popupOpen, mouseX, mouseY);
        AdvancedModularMachineScreen.drawButtonIcon(graphics, bx, by, TOGGLE_BUTTON_SIZE, popupOpen);
    }

    private void renderPopup(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        var be = menu.blockEntity;
        SidePopup.render(graphics, font, x, y, facing(), be.getLevel(), be.getBlockPos(),
                this::enabled, this::colorFor, this::modeName, mouseX, mouseY);
    }

    private boolean isBatterySlot(Slot slot) {
        return slot instanceof SlotItemHandler sih && sih.getSlotIndex() == FluxiteAssemblerBlockEntity.BATTERY_SLOT;
    }

    private boolean isUpgradeSlot(Slot slot) {
        if (!(slot instanceof SlotItemHandler sih)) return false;
        int index = sih.getSlotIndex();
        return index == FluxiteAssemblerBlockEntity.UPGRADE_SLOT_A || index == FluxiteAssemblerBlockEntity.UPGRADE_SLOT_B;
    }

    private void renderEnergyBar(GuiGraphics graphics, int x, int y) {
        int barX = x + ENERGY_BAR_X;
        int barY = y + ENERGY_BAR_Y;
        FluxiteAssemblerBlockEntity be = menu.blockEntity;
        long max = be.getMaxEnergyStoredLong();
        long stored = be.getEnergyStoredLong();

        AdvancedModularMachineScreen.drawEnergyBar(graphics, barX, barY, ENERGY_BAR_WIDTH, stored, max, 0xFF00E5FF);

        String text = FeFormat.format(stored) + " / " + FeFormat.format(max) + " FE";
        int textWidth = font.width(text);
        int textX = barX + Math.max(0, (ENERGY_BAR_WIDTH - textWidth) / 2);
        graphics.drawString(font, text, textX, barY - 10, 0xFFFFFF, true);
    }

    private void renderProgressBar(GuiGraphics graphics, int x, int y) {
        FluxiteAssemblerBlockEntity be = menu.blockEntity;
        int required = be.getRequiredTicks();
        int progress = be.getProgress();

        // drawVerticalProgressBar's x/y is the ROTATION BASE, not the top-left: the visible bar's
        // left edge lands at (x + length) and its bottom at y, hanging UP. With PROGRESS_BAR_X/Y
        // as the base the bar shows at x+132..x+138 / y+19..y+75 - left of the upgrade column
        // (backing at x+149) and level with the battery slot's backing top (y+19).
        int barX = x + PROGRESS_BAR_X;
        int barY = y + PROGRESS_BAR_Y;
        AdvancedModularMachineScreen.drawVerticalProgressBar(graphics, barX, barY, PROGRESS_BAR_HEIGHT, progress, required, 0xFF845216);

        long fePerTick = be.getEnergyPerTick();
        String feText = fePerTick > 0 ? FeFormat.format(fePerTick) + " FE/t" : "-";
        int feWidth = font.width(feText);
        // Center the label under the VISIBLE bar: after the -90deg transform the bar's left edge
        // is at (barX + PROGRESS_BAR_HEIGHT) and its bottom is exactly barY.
        int feX = barX + PROGRESS_BAR_HEIGHT + (PROGRESS_BAR_WIDTH / 2) - (feWidth / 2);
        int feY = barY + 4;
        graphics.drawString(font, feText, feX, feY, 0xAAAAAA, true);
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (popupOpen) {
            renderPopup(graphics, leftPos, topPos, mouseX, mouseY);
        }
        if (!popupOpen && AdvancedModularMachineScreen.inRect(mouseX, mouseY, leftPos + TOGGLE_BUTTON_X, topPos + TOGGLE_BUTTON_Y, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE)) {
            graphics.renderTooltip(font, Component.literal(sidesSummary()), mouseX, mouseY);
        }
    }
}