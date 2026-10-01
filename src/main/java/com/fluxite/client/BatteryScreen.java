package com.fluxite.client;

import com.fluxite.block.BatteryFaceMode;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.data.BatteryData;
import com.fluxite.energy.BatteryItemEnergyStorage;
import com.fluxite.energy.FeFormat;
import com.fluxite.menu.AdvancedModularMachineScreen;
import com.fluxite.menu.BatteryMenu;
import com.fluxite.menu.FluxiteScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.lwjgl.glfw.GLFW;

/** Fluxite Battery GUI: shared AdvancedModularMachineScreen chrome, the storage-cell slot (top
 *  left, power icon) and charge slot (above the bar, charge icon), an energy bar mid-pane
 *  with the in/out transfer-rate readouts beneath it, and a toggle button that opens the shared
 *  SidePopup face-config popup. Each popup cell shows its face's current mode colour; left-click
 *  cycles a face forward, right-click backward, the popup stays open so several faces can be set
 *  at once, Escape or a click outside closes it, and hovering a cell captions which block sits on
 *  that side of the machine. Energy and faces come from the block entity (placed) or the stack's
 *  BatteryData component (held item). */
public class BatteryScreen extends FluxiteScreen<BatteryMenu> {

    // The energy bar sits mid-pane; the rates read out beneath it.
    private static final int ENERGY_BAR_X = 8;
    private static final int ENERGY_BAR_Y = 46;
    private static final int ENERGY_BAR_WIDTH = 160;
    private static final int TRANSFER_Y = 57;

    // Face-config toggle (bottom-right); the shared SidePopup hangs above it. The battery has no
    // FACING property, so the popup resolves every role against NORTH.
    private static final int TOGGLE_BUTTON_X = 150;
    private static final int TOGGLE_BUTTON_Y = 72;
    private static final int TOGGLE_BUTTON_SIZE = 20;
    private static final Direction BATTERY_FACING = Direction.NORTH;

    /** Same soft palette as the renderer's plate tints, so the GUI tells you what the model shows. */
    private static final int COLOR_BLANK = 0xFF161616;
    private static final int[] MODE_CELL_COLOR = {
            0xFF3A3F45, // DISABLED (dark, off)
            0xFFD0D0D0, // NEUTRAL (soft grey)
            0xFFA9C3E8, // PUSH (muted blue)
            0xFFE8B0A9  // PULL (muted red)
    };

    /** Face-mode names (indexed by BatteryFaceMode ordinal) for the popup's hover tooltip. */
    private static final String[] FACE_NAMES = {
            "Disabled", "Neutral", "Push", "Pull"
    };

    private static final int[] TIER_BAR_COLOR = {
            0xFF158528, // Tier 1: rgb(21,133,40)
            0xFF845216, // Tier 2: rgb(132,82,22)
            0xFF157985  // Tier 3: rgb(21,121,133)
    };
    private static final int BASE_BAR_COLOR = 0xFFFFFFFF;

    private boolean popupOpen;

    // Title-bar dragging (shared chrome, see AdvancedModularMachineScreen)
    private boolean dragging;
    private double dragOffX, dragOffY;

    public BatteryScreen(BatteryMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
        this.imageWidth = 176;
        this.imageHeight = 200;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 96;
    }

    @Override
    protected void init() {
        super.init();
        popupOpen = false;
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xDDDDDD, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xDDDDDD, false);

        long flow = menu.isBlockMode() ? menu.blockEntity.getLastTickFlow() : 0L;
        long maxRate = transferRate() * enabledFaces();
        String sign = flow > 0 ? "+" : (flow < 0 ? "-" : "");
        String transferText = "Transfer: " + sign + FeFormat.format(Math.abs(flow))
                + " / " + FeFormat.format(maxRate) + " FE/t";
        int transferColor = flow > 0 ? 0x6FD6FF : (flow < 0 ? 0xFFB36F : 0x999999);
        graphics.drawString(font, transferText, ENERGY_BAR_X, TRANSFER_Y, transferColor, false);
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
            if (isSlot(slot, FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT)) {
                AdvancedModularMachineScreen.drawPowerIcon(graphics, sx, sy);
            } else if (isSlot(slot, FluxiteBatteryBlockEntity.CHARGE_SLOT)) {
                AdvancedModularMachineScreen.drawChargeIcon(graphics, sx, sy);
            }
        }

        int color = getTierColor();
        AdvancedModularMachineScreen.drawEnergyBar(graphics, x + ENERGY_BAR_X, y + ENERGY_BAR_Y,
                ENERGY_BAR_WIDTH, getEnergyStored(), getMaxEnergyStored(), color);

        String energy = FeFormat.format(getEnergyStored()) + " / " + FeFormat.format(getMaxEnergyStored()) + " FE";
        int textX = ENERGY_BAR_X + Math.max(0, (ENERGY_BAR_WIDTH - font.width(energy)) / 2);
        graphics.drawString(font, energy, x + textX, y + ENERGY_BAR_Y, 0xFFFFFF, true);

        int bx = x + TOGGLE_BUTTON_X;
        int by = y + TOGGLE_BUTTON_Y;
        AdvancedModularMachineScreen.drawButton(graphics, bx, by, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE, popupOpen, mouseX, mouseY);
        AdvancedModularMachineScreen.drawButtonIcon(graphics, bx, by, TOGGLE_BUTTON_SIZE, popupOpen);
    }

    private boolean isSlot(Slot slot, int handlerIndex) {
        return slot instanceof SlotItemHandler sih && sih.getSlotIndex() == handlerIndex;
    }

    // ─── input (popup + title-bar drag) ────────────────────────────────────

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (popupOpen) {
            SidePopup.Role role = SidePopup.roleAt(leftPos, topPos, mouseX, mouseY);
            if (role != null) {
                Direction dir = SidePopup.resolve(role, BATTERY_FACING);
                if (dir != null) {
                    int index = dir.get3DDataValue();
                    // Left = forward, right = reverse (id 100+index); the menu routes to block/hand.
                    int id = button == 1 ? 100 + index : index;
                    this.minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
                    return true; // stay open so more faces can be set
                }
            }
            if (SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) return true;
            popupOpen = false;
            return true;
        }
        if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + TOGGLE_BUTTON_X, topPos + TOGGLE_BUTTON_Y, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE)) {
            popupOpen = !popupOpen;
            return true;
        }
        if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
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

    /** Escape closes the popup first; a second press closes the window. */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (popupOpen && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            popupOpen = false;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Covered slots shouldn't show a hover highlight or tooltip while the popup is open. */
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        if (SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) return false;
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (popupOpen) {
            renderPopup(graphics, leftPos, topPos, mouseX, mouseY);
        }
        if (!popupOpen && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + TOGGLE_BUTTON_X, topPos + TOGGLE_BUTTON_Y, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE)) {
            graphics.renderTooltip(font, Component.translatable("fluxite.tooltip.battery_faces"), mouseX, mouseY);
        }
    }

    private void renderPopup(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        var level = menu.isBlockMode() ? menu.blockEntity.getLevel() : null;
        var pos = menu.isBlockMode() ? menu.blockEntity.getBlockPos() : null;
        SidePopup.render(graphics, font, x, y, BATTERY_FACING, level, pos, r -> true, this::cellColor, this::modeName, mouseX, mouseY);
    }

    /** Face-mode name for the shared popup's hover tooltip ("Push"/"Pull"/"Neutral"/"Disabled"). */
    private String modeName(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, BATTERY_FACING);
        if (dir == null) return "-";
        int[] faces = getFaces();
        int mode = dir.get3DDataValue() < faces.length ? faces[dir.get3DDataValue()] : -1;
        return mode == -1 ? "-" : FACE_NAMES[mode];
    }

    /** Face-mode colour for a popup role: DISABLED off, then the soft NEUTRAL/PUSH/PULL tints. */
    private int cellColor(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, BATTERY_FACING);
        if (dir == null) return COLOR_BLANK;
        int[] faces = getFaces();
        int mode = faces[dir.get3DDataValue()];
        if (mode < 0 || mode >= MODE_CELL_COLOR.length) return COLOR_BLANK;
        return MODE_CELL_COLOR[mode];
    }

    // ─── energy + face + rate reads (block or held item) ────────────────────

    private BatteryItemEnergyStorage itemEnergy() {
        return new BatteryItemEnergyStorage(menu.batteryStack);
    }

    private long getEnergyStored() {
        if (menu.isBlockMode()) return menu.blockEntity.getEnergyStoredLong();
        return itemEnergy().getEnergyStoredLong();
    }

    private long getMaxEnergyStored() {
        if (menu.isBlockMode()) return menu.blockEntity.getMaxEnergyStoredLong();
        return itemEnergy().getMaxEnergyStoredLong();
    }

    private long transferRate() {
        if (menu.isBlockMode()) return menu.blockEntity.getTransferRatePerTick();
        return itemEnergy().getTransferRatePerTick();
    }

    private int getTierColor() {
        int tier = menu.isBlockMode()
                ? menu.blockEntity.getStorageTier()
                : itemEnergy().getStorageTier();
        if (tier >= 0 && tier < TIER_BAR_COLOR.length) return TIER_BAR_COLOR[tier];
        return BASE_BAR_COLOR;
    }

    private int[] getFaces() {
        int[] faces = new int[Direction.values().length];
        if (menu.isBlockMode()) {
            for (int i = 0; i < Direction.values().length; i++) {
                faces[i] = menu.blockEntity.getFace(Direction.values()[i]).ordinal();
            }
        } else {
            BatteryData data = menu.batteryStack.get(com.fluxite.registry.ModDataComponents.BATTERY_DATA.get());
            if (data != null && data.faces().length == faces.length) {
                System.arraycopy(data.faces(), 0, faces, 0, faces.length);
            }
        }
        return faces;
    }

    /** Faces that participate at all (anything but DISABLED); each may move transferRate() FE/t. */
    private int enabledFaces() {
        int count = 0;
        for (int face : getFaces()) {
            if (BatteryFaceMode.values()[face] != BatteryFaceMode.DISABLED) count++;
        }
        return count;
    }
}