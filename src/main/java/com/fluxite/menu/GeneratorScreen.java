package com.fluxite.menu;

import com.fluxite.block.GeneratorBlockEntity;
import com.fluxite.energy.FeFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.items.SlotItemHandler;

/** The Generator's screen - same chrome, energy bar and slot layout as the solar panel
 *  (power-upgrade slot at 8, charge slot at 70), with the fuel slot slotted in the middle
 *  and a vertical burn-progress bar beside it. Reuses AdvancedModularMachineScreen's static
 *  drawing primitives so the two machines look identical. */
public class GeneratorScreen extends FluxiteScreen<GeneratorMenu> {

    private static final int ENERGY_BAR_X = 8;
    private static final int ENERGY_BAR_Y = 46;
    private static final int ENERGY_BAR_WIDTH = 160;
    private static final int GEN_LINE_Y = 57;

    /** Vertical burn bar (fuel REMAINING vs total, orange) sitting in the 13px gap between the
     *  fuel slot (menu x=39, backing ends at x+56) and the charge slot (menu x=70, backing starts
     *  at x+69) - flush against the fuel slot, never over the charge slot. drawVerticalProgressBar's
     *  x/y is the ROTATION BASE, not the top-left: the -90deg transform renders the bar's left
     *  edge at (x + length) and its bottom at y, hanging UP from there. So to land on screen
     *  x+58..x+65 / y+23..y+41 (aligned to the slot row, 1px higher than the slot centerline) we
     *  pass base (x + 40, y + 41), length 18. */
    private static final int BURN_BAR_BASE_X = 40;
    private static final int BURN_BAR_BOTTOM_Y = 41;
    private static final int BURN_BAR_LENGTH = 18;

    private boolean dragging;
    private double dragOffX, dragOffY;

    public GeneratorScreen(GeneratorMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
        this.imageWidth = 176;
        this.imageHeight = 200;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 96;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        AdvancedModularMachineScreen.drawNineSlice(g, x, y, imageWidth, imageHeight);
        AdvancedModularMachineScreen.drawTitleBar(g, x, y, imageWidth);

        GeneratorBlockEntity be = (GeneratorBlockEntity) menu.blockEntity;
        long stored = be.getEnergyStoredLong();
        long max = be.getMaxEnergyStoredLong();
        AdvancedModularMachineScreen.drawEnergyBar(g, x + ENERGY_BAR_X, y + ENERGY_BAR_Y, ENERGY_BAR_WIDTH, stored, max, 0xFFFFFFFF);

        String energy = FeFormat.format(stored) + " / " + FeFormat.format(max) + " FE";
        int textX = ENERGY_BAR_X + Math.max(0, (ENERGY_BAR_WIDTH - font.width(energy)) / 2);
        g.drawString(font, energy, x + textX, y + ENERGY_BAR_Y, 0xFFFFFF, true);

        // Burn progress: fuel REMAINING vs total (drains as the fuel was consumed) - orange.
        // Empty when nothing is burning, so an idle generator never shows a stale full bar.
        long burnTotal = Math.max(1L, be.getBurnTicks());
        long remaining = (long) Math.max(0.0d, Math.min(burnTotal, be.getBurnTicksRemaining()));
        AdvancedModularMachineScreen.drawVerticalProgressBar(g, x + BURN_BAR_BASE_X, y + BURN_BAR_BOTTOM_Y,
                BURN_BAR_LENGTH, remaining, burnTotal, 0xFFFF7A32);

        for (Slot slot : menu.slots) {
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            AdvancedModularMachineScreen.drawSlot(g, sx, sy);
            // Slot icons: speed-upgrade uses the upgrade icon, charge uses the charge icon, and the fuel
            // slot carries the sheet's fuel icon as its background - the "minecraft fuel background",
            // now sourced from the master sheet like every other slot icon.
            if (isSlot(slot, GeneratorBlockEntity.SPEED_UPGRADE_SLOT)) {
                AdvancedModularMachineScreen.drawUpgradeIcon(g, sx, sy);
            } else if (isSlot(slot, GeneratorBlockEntity.CHARGE_SLOT)) {
                AdvancedModularMachineScreen.drawChargeIcon(g, sx, sy);
            } else if (isSlot(slot, GeneratorBlockEntity.FUEL_SLOT)) {
                AdvancedModularMachineScreen.drawFuelIcon(g, sx, sy);
            }
        }
    }

    private boolean isSlot(Slot slot, int handlerIndex) {
        return slot instanceof SlotItemHandler sih && sih.getSlotIndex() == handlerIndex;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xDDDDDD, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xDDDDDD, false);

        GeneratorBlockEntity be = (GeneratorBlockEntity) menu.blockEntity;
        long genPerTick = be.getCurrentGenPerTick();
        String genText = genPerTick > 0 ? "+" + FeFormat.format(genPerTick) + " FE/t" : "No fuel";
        int genColor = genPerTick > 0 ? 0xAADFFF : 0x999999;
        g.drawString(font, genText, ENERGY_BAR_X, GEN_LINE_Y, genColor, false);
    }

    // ─── INPUT (title bar drag) ──────────────────────────────────────────────

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mx, my, leftPos, topPos, imageWidth)) {
            dragging = true;
            dragOffX = mx - leftPos;
            dragOffY = my - topPos;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            leftPos = Mth.clamp((int) (mx - dragOffX), 0, Math.max(0, width - imageWidth));
            topPos = Mth.clamp((int) (my - dragOffY), 0, Math.max(0, height - imageHeight));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }
}