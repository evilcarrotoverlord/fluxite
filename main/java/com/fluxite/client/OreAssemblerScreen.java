package com.fluxite.client;

import com.fluxite.block.AssemblerFaceMode;
import com.fluxite.block.OreAssemblerBlock;
import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.data.OreYield;
import com.fluxite.energy.FeFormat;
import com.fluxite.menu.FluxiteScreen;
import com.fluxite.menu.OreAssemblerMenu;
import com.fluxite.menu.AdvancedModularMachineScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;
import net.minecraft.core.Direction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.SlotItemHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * GUI for the Ore Assembler. Same chrome, upgrade slots and side popup as the assembler; the
 * difference is the ore/output pair in the middle and a bar that reports the ore's yield.
 */
public class OreAssemblerScreen extends FluxiteScreen<OreAssemblerMenu> {

    private static final int ENERGY_BAR_X = 8;
    private static final int ENERGY_BAR_Y = 30;
    private static final int ENERGY_BAR_WIDTH = 100;

    private static final int PROGRESS_BAR_X = 76;
    private static final int PROGRESS_BAR_Y = 95;
    private static final int PROGRESS_BAR_WIDTH = 7;
    private static final int PROGRESS_BAR_HEIGHT = 56;

    private static final int TOGGLE_BUTTON_X = 150;
    private static final int TOGGLE_BUTTON_Y = 80;
    private static final int TOGGLE_BUTTON_SIZE = 18;

    private static final int COLOR_BLANK = 0xFF161616;
    private static final int[] MODE_CELL_COLOR = {
            0xFF3A3F45,
            0xFFD0D0D0,
            0xFFA9C3E8
    };

    private boolean popupOpen = false;

    public OreAssemblerScreen(OreAssemblerMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
        this.imageWidth = 176;
        this.imageHeight = 222;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = imageHeight - 96;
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

    private boolean isBatterySlot(Slot slot) {
        return slot instanceof SlotItemHandler sih && sih.getSlotIndex() == OreAssemblerBlockEntity.BATTERY_SLOT;
    }

    private boolean isUpgradeSlot(Slot slot) {
        if (!(slot instanceof SlotItemHandler sih)) return false;
        int index = sih.getSlotIndex();
        return index == OreAssemblerBlockEntity.UPGRADE_SLOT_A || index == OreAssemblerBlockEntity.UPGRADE_SLOT_B;
    }

    private void renderEnergyBar(GuiGraphics graphics, int x, int y) {
        OreAssemblerBlockEntity be = menu.blockEntity;
        long max = be.getMaxEnergyStoredLong();
        long stored = be.getEnergyStoredLong();

        AdvancedModularMachineScreen.drawEnergyBar(graphics, x + ENERGY_BAR_X, y + ENERGY_BAR_Y,
                ENERGY_BAR_WIDTH, stored, max, 0xFF00E5FF);

        String text = FeFormat.format(stored) + " / " + FeFormat.format(max) + " FE";
        int textWidth = font.width(text);
        int textX = x + ENERGY_BAR_X + Math.max(0, (ENERGY_BAR_WIDTH - textWidth) / 2);
        graphics.drawString(font, text, textX, y + ENERGY_BAR_Y - 10, 0xFFFFFF, true);
    }

    private void renderProgressBar(GuiGraphics graphics, int x, int y) {
        OreAssemblerBlockEntity be = menu.blockEntity;
        int barX = x + PROGRESS_BAR_X;
        int barY = y + PROGRESS_BAR_Y;
        AdvancedModularMachineScreen.drawVerticalProgressBar(graphics, barX, barY, PROGRESS_BAR_HEIGHT,
                be.getProgress(), OreYield.PROGRESS_TARGET, 0xFF845216);

        long fePerTick = be.getEnergyPerTick();
        String feText = fePerTick > 0 ? FeFormat.format(fePerTick) + " FE/t" : "-";
        int feWidth = font.width(feText);
        int feX = barX + PROGRESS_BAR_HEIGHT + (PROGRESS_BAR_WIDTH / 2) - (feWidth / 2);
        graphics.drawString(font, feText, feX, barY + 4, 0xAAAAAA, true);
    }

    private void renderSpeedIndicator(GuiGraphics graphics, int x, int y) {
        int speed = menu.blockEntity.getSpeedPercent();
        if (speed <= 0) return;
        String text = "Speed: " + (100 + speed) + "%";
        int textWidth = font.width(text);
        graphics.drawString(font, text, x + imageWidth - 8 - textWidth, y + inventoryLabelY, 0x888888, false);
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

    private Direction facing() {
        var state = menu.blockEntity.getBlockState();
        return state.hasProperty(OreAssemblerBlock.FACING) ? state.getValue(OreAssemblerBlock.FACING) : Direction.NORTH;
    }

    private int colorFor(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, facing());
        if (dir == null) return COLOR_BLANK;
        AssemblerFaceMode mode = menu.blockEntity.getSideMode(dir);
        return MODE_CELL_COLOR[mode.ordinal()];
    }

    private boolean enabled(SidePopup.Role role) {
        if (role == SidePopup.Role.FRONT) return false;
        return role == SidePopup.Role.UP || role == SidePopup.Role.DOWN
                || role == SidePopup.Role.LEFT || role == SidePopup.Role.RIGHT
                || role == SidePopup.Role.BACK;
    }

    private String modeName(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, facing());
        if (dir == null) return "";
        return faceName(menu.blockEntity.getSideMode(dir));
    }

    private String sidesSummary() {
        Direction f = facing();
        return "Sides: " + shortName(f) + " " + faceName(menu.blockEntity.getSideMode(f.getOpposite()))
                + " | E " + faceName(menu.blockEntity.getSideMode(Direction.EAST))
                + " | W " + faceName(menu.blockEntity.getSideMode(Direction.WEST))
                + " | Up " + faceName(menu.blockEntity.getSideMode(Direction.UP))
                + " | Down " + faceName(menu.blockEntity.getSideMode(Direction.DOWN));
    }

    private static String shortName(Direction dir) {
        return switch (dir) {
            case NORTH -> "N";
            case SOUTH -> "S";
            case EAST  -> "E";
            case WEST  -> "W";
            case UP    -> "Up";
            case DOWN  -> "Down";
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
        if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + TOGGLE_BUTTON_X, topPos + TOGGLE_BUTTON_Y, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE)) {
            popupOpen = !popupOpen;
            return true;
        }
        if (button == 0 && !popupOpen && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
            beginTitleBarDrag(mouseX, mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void applyRole(SidePopup.Role role, int button) {
        if (minecraft == null) return;
        Direction dir = SidePopup.resolve(role, facing());
        if (dir == null || !menu.blockEntity.isConfigurable(dir)) return;

        int id = OreAssemblerBlockEntity.BUTTON_SIDE_MODE_BASE + dir.ordinal()
                + (button == 1 ? OreAssemblerBlockEntity.BUTTON_SIDE_MODE_REVERSE : 0);
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        if (SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) return false;
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (popupOpen) {
            renderPopup(graphics, leftPos, topPos, mouseX, mouseY);
            return;
        }
        if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + TOGGLE_BUTTON_X, topPos + TOGGLE_BUTTON_Y, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE)) {
            graphics.renderTooltip(font, Component.literal(sidesSummary()), mouseX, mouseY);
            return;
        }
        renderOreTooltip(graphics, mouseX, mouseY);
    }

    /** Spells out how the current ore's rate was arrived at, so a surprising number can be traced. */
    private void renderOreTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        OreAssemblerBlockEntity be = menu.blockEntity;
        var ore = be.getOreStack();
        if (ore.isEmpty()) return;
        if (!isHoveringOreSlot(mouseX, mouseY)) return;

        List<Component> lines = new ArrayList<>();
lines.add(Component.literal("Yield: " + be.getYieldPerTick() + " /tick")
                .withStyle(ChatFormatting.GRAY));
if (be.getYieldPerTick() <= 0) {
            lines.add(Component.literal("No worldgen data - this ore cannot grow")
                    .withStyle(ChatFormatting.RED));
            // Render before bailing: the reason the machine refuses the ore IS the useful part,
            // and returning here used to swallow the tooltip entirely.
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        if (be.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel
                && ore.getItem() instanceof net.minecraft.world.item.BlockItem blockItem) {
            OreYield.Info info = OreYield.of(serverLevel, blockItem.getBlock());
            lines.add(Component.literal("Biomes: " + info.biomeCount()
                            + (info.biomeCount() > OreYield.MAX_BIOMES
                                    ? " (capped at " + OreYield.MAX_BIOMES + ")" : ""))
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("Tries/chunk: " + trim(info.tries()))
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("Cluster size: " + trim(info.clusterSize()))
                    .withStyle(ChatFormatting.GRAY));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private boolean isHoveringOreSlot(double mouseX, double mouseY) {
        for (Slot slot : menu.slots) {
            if (slot instanceof SlotItemHandler sih
                    && sih.getSlotIndex() == OreAssemblerBlockEntity.ORE_SLOT
                    && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                            leftPos + slot.x, topPos + slot.y, 16, 16)) {
                return true;
            }
        }
        return false;
    }

    private static String trim(float value) {
        return value == Math.floor(value) ? String.valueOf((int) value) : String.format("%.1f", value);
    }
}
