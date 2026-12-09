package com.fluxite.menu;

import com.fluxite.block.SolarGeneratorBlockEntity;
import com.fluxite.energy.FeFormat;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Shared "advanced modular machine" UI: the reusable chrome primitives drawn from
 *  master_machine_sheet.png (called directly by FluxiteAssemblerScreen and AbilityCoreScreen)
 *  plus the Solar Generator's own screen instance at the bottom of the file. Sheet regions in
 *  texture pixels:
 *   (0,0)   24x24  window-frame 9-slice (corner 8px), blue accent stripe on row 1
 *   (24,0)  24x24  info-panel 9-slice (corner 8px), same layout as the window frame
 *   (64,0)  18x18  plain slot backing cell
 *   (64,20) 20x20  button, normal state (mid edges stretched from a thin source strip)
 *   (88,20) 20x20  button, pressed state
 *   (25,24) cap+mid+cap energy-bar background: u=25 cap, u=33 repeating 8px mid, u=41 cap
 *   (25,30) same layout, filled overlay (tinted by the colour passed in)
 *  drawVerticalProgressBar is the same energy-bar art rotated 90 degrees.
 *  Slot icons (tight sprites, centered in the 18x18 cell via draw*Icon):
 *   (56,1) 8x14 charge, (83,4) 8x6 power, (90,1) 12x12 upgrade, (101,0) 14x14 ability,
 *   (116,0) 12x14 defense, (108,14) 13x16 fuel. */
public class AdvancedModularMachineScreen extends FluxiteScreen<SolarGeneratorMenu> {

    // Shared chrome primitives - also called by FluxiteAssemblerScreen / AbilityCoreScreen.

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("fluxite", "textures/gui/master_machine_sheet.png");

    private static final int TEX_W = 128, TEX_H = 64;
    public static final int SLOT = 18;
    public static final int TITLE_H = 18;
    private static final int CORNER = 8;

    public static void drawNineSlice(GuiGraphics g, int x, int y, int w, int h) {
        drawNineSlice(g, x, y, w, h, 0, 0);
    }

    /** Info-panel background (sheet 24,0): same 9-slice layout as the window frame, for
     *  inset panels like the railgun's cube backdrop. Stays inside the window. */
    public static void drawInfoBackground(GuiGraphics g, int x, int y, int w, int h) {
        drawNineSlice(g, x, y, w, h, 24, 0);
    }

    private static void drawNineSlice(GuiGraphics g, int x, int y, int w, int h, int u, int v) {
        final int C = CORNER;
        if (w < C * 2 || h < C * 2) return;

        blit(g, x, y, u, v, C, C);
        blit(g, x + w - C, y, u + 16, v, C, C);
        blit(g, x, y + h - C, u, v + 16, C, C);
        blit(g, x + w - C, y + h - C, u + 16, v + 16, C, C);

        for (int px = C; px < w - C; px += C) {
            int sw = Math.min(C, w - C - px);
            blit(g, x + px, y, u + 8, v, sw, C);
            blit(g, x + px, y + h - C, u + 8, v + 16, sw, C);
        }
        for (int py = C; py < h - C; py += C) {
            int sh = Math.min(C, h - C - py);
            blit(g, x, y + py, u, v + 8, C, sh);
            blit(g, x + w - C, y + py, u + 16, v + 8, C, sh);
        }
        for (int px = C; px < w - C; px += C) {
            for (int py = C; py < h - C; py += C) {
                int sw = Math.min(C, w - C - px);
                int sh = Math.min(C, h - C - py);
                blit(g, x + px, y + py, u + 8, v + 8, sw, sh);
            }
        }
    }

    /** Title strip in the info-panel art (same footprint as before, no close button - the
     *  window closes the same way every other container screen does (E / Esc). */
    public static void drawTitleBar(GuiGraphics g, int x, int y, int w) {
        drawInfoBackground(g, x + 4, y + 4, w - 8, TITLE_H);
    }

    public static boolean inTitleBar(double mx, double my, int x, int y, int w) {
        return mx >= x && mx < x + w && my >= y && my < y + TITLE_H;
    }

    public static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Plain 18x18 slot backing cell from the sheet (u=64,v=0). Draw specific item art
     *  (the draw*Icon helpers below) on top of this, centered in the cell. */
    public static void drawSlot(GuiGraphics g, int x, int y) {
        blit(g, x, y, 48, 20, SLOT, SLOT);
    }

    /** A slot backing dimmed to signal it isn't usable yet (e.g. an expansion slot whose module
     *  hasn't been placed). Same backing as {@link #drawSlot}, plus a translucent black overlay. */
    public static void drawSlotDisabled(GuiGraphics g, int x, int y) {
        blit(g, x, y, 48, 20, SLOT, SLOT);
        g.fill(x, y, x + SLOT, y + SLOT, 0x66000000);
    }

    // Slot icons consolidated into the master sheet (replacing the old per-slot PNGs). Each is
    // a TIGHT sprite with NO slot padding, so the draw*Icon helpers center it in the 18x18 cell;
    private static final int ICON_CHARGE_U = 103,  ICON_CHARGE_V = 13,  ICON_CHARGE_W = 8,  ICON_CHARGE_H = 14;
    private static final int ICON_POWER_U = 95,   ICON_POWER_V = 16,   ICON_POWER_W = 8,   ICON_POWER_H = 6;
    private static final int ICON_UPGRADE_U = 115, ICON_UPGRADE_V = 13, ICON_UPGRADE_W = 12, ICON_UPGRADE_H = 12;
    private static final int ICON_ABILITY_U = 114, ICON_ABILITY_V = 0, ICON_ABILITY_W = 14, ICON_ABILITY_H = 14;
    private static final int ICON_DEFENSE_U = 100, ICON_DEFENSE_V = 0, ICON_DEFENSE_W = 14, ICON_DEFENSE_H = 14;
    private static final int ICON_FUEL_U = 87,   ICON_FUEL_V = 0,   ICON_FUEL_W = 13,   ICON_FUEL_H = 16;

    /** Draw a tight sheet icon CENTERED in an 18x18 slot backing whose top-left corner is (sx,sy)
     *  - the same corner drawSlot was given. u/v/w/h select the icon rect in the sheet. */
    public static void drawSlotIcon(GuiGraphics g, int sx, int sy, int u, int v, int w, int h) {
        blit(g, sx + (SLOT - w) / 2, sy + (SLOT - h) / 2, u, v, w, h);
    }

    public static void drawChargeIcon(GuiGraphics g, int sx, int sy) { drawSlotIcon(g, sx, sy, ICON_CHARGE_U, ICON_CHARGE_V, ICON_CHARGE_W, ICON_CHARGE_H); }
    public static void drawPowerIcon(GuiGraphics g, int sx, int sy) { drawSlotIcon(g, sx, sy, ICON_POWER_U, ICON_POWER_V, ICON_POWER_W, ICON_POWER_H); }
    public static void drawUpgradeIcon(GuiGraphics g, int sx, int sy) { drawSlotIcon(g, sx, sy, ICON_UPGRADE_U, ICON_UPGRADE_V, ICON_UPGRADE_W, ICON_UPGRADE_H); }
    public static void drawAbilityIcon(GuiGraphics g, int sx, int sy) { drawSlotIcon(g, sx, sy, ICON_ABILITY_U, ICON_ABILITY_V, ICON_ABILITY_W, ICON_ABILITY_H); }
    public static void drawDefenseIcon(GuiGraphics g, int sx, int sy) { drawSlotIcon(g, sx, sy, ICON_DEFENSE_U, ICON_DEFENSE_V, ICON_DEFENSE_W, ICON_DEFENSE_H); }
    public static void drawFuelIcon(GuiGraphics g, int sx, int sy) {
        blit(g, sx + (SLOT - ICON_FUEL_W) / 2 + 1, sy + (SLOT - ICON_FUEL_H) / 2, ICON_FUEL_U, ICON_FUEL_V, ICON_FUEL_W, ICON_FUEL_H);
    }

    /** u=48,v=0 normal (20x20, 8px corners), u=68,v=2 pressed (19x18, top corners 8x6 -
     *  the face drops 2px, right/bottom edges land where the normal ones do). Mid edges tile
     *  from the source strips, the center stretches. */
    public static void drawButton(GuiGraphics g, int x, int y, int w, int h, boolean pressed, int mx, int my) {
        boolean hover = inRect(mx, my, x, y, w, h);
        if (pressed) {
            drawButtonBox(g, x, y, w, h, 68, 2, 19, 18, 8, 6, 8);
        } else {
            drawButtonBox(g, x, y, w, h, 48, 0, 20, 20, 8, 8, 8);
        }
        if (hover) g.fill(x, y, x + w, y + h, 0x33FFFFFF);
    }

    /** 9-slice button box from sheet rect (u,v,sw,sh): c-wide corners, topH-tall top corners,
     *  botH-tall bottom corners; edges tile, center stretches. */
    private static void drawButtonBox(GuiGraphics g, int x, int y, int w, int h,
            int u, int v, int sw, int sh, int c, int topH, int botH) {
        int rightU = u + sw - c;
        int botV = v + sh - botH;
        int midSrcW = Math.max(0, sw - c * 2);
        int midSrcH = Math.max(0, sh - topH - botH);

        blit(g, x, y, u, v, c, topH);
        blit(g, x + w - c, y, rightU, v, c, topH);
        blit(g, x, y + h - botH, u, botV, c, botH);
        blit(g, x + w - c, y + h - botH, rightU, botV, c, botH);

        for (int px = c; px < w - c; px += c) {
            int segW = Math.min(c, w - c - px);
            blit(g, x + px, y, u + c, v, segW, topH);
            blit(g, x + px, y + h - botH, u + c, botV, segW, botH);
        }
        for (int py = topH; py < h - botH; py += c) {
            int segH = Math.min(c, h - botH - py);
            blit(g, x, y + py, u, v + topH, c, segH);
            blit(g, x + w - c, y + py, rightU, v + topH, c, segH);
        }

        int midW = Math.max(0, w - c * 2);
        int midH = Math.max(0, h - topH - botH);
        if (midW > 0 && midH > 0 && midSrcW > 0 && midSrcH > 0) {
            g.blit(TEXTURE, x + c, y + topH, midW, midH, u + c, v + topH, midSrcW, midSrcH, TEX_W, TEX_H);
        }
    }

    public static void drawButtonIcon(GuiGraphics g, int bx, int by, int buttonSize, boolean pressed) {
        int iconX = bx + (buttonSize - 8) / 2;
        int iconY = by + (pressed ? 6 : 4);
        g.blit(TEXTURE, iconX, iconY, 87, 16, 8, 8, TEX_W, TEX_H);
    }

    /** Horizontal energy bar: cap(8) + repeating 8px mid segments + cap(8), 3 sub-strips
     *  tall (3+1+3=7px) per segment. Empty art at (25,24): rows 24/27/28; filled overlay
     *  (tinted by colorArgb) at (25,30): rows 30/33/34. Same 8px widths as before. */
    public static void drawEnergyBar(GuiGraphics g, int x, int y, int totalW, long cur, long max, int colorArgb) {
        drawEnergyBar(g, x, y, totalW, cur, max, colorArgb, 1);
    }

    /** Same bar at any thickness. The art is a 3x3 grid - left/mid/right columns by top/mid/bottom
     *  rows - so a thicker bar grows the MIDDLE row and keeps the 3px caps at their natural size,
     *  rather than scaling the whole thing (which smears the caps and the seam).
     *  @param midH height of the middle row; total height is 6 + midH. */
    public static void drawEnergyBar(GuiGraphics g, int x, int y, int totalW, long cur, long max, int colorArgb, int midH) {
        int mid = Math.max(1, midH);
        drawBarSegments(g, x, y, totalW, mid, 25, 33, 41, 24, 27, 28);

        if (max <= 0) return;
        int filled = (int) ((cur * (long) totalW) / max);
        if (filled <= 0) return;

        setTint(g, colorArgb);
        drawFilledBarSegments(g, x, y, totalW, filled, mid, 25, 33, 41, 30, 33, 34);
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    /** Same bar art as drawEnergyBar, rotated 90° so it runs top-to-bottom instead of
     *  left-to-right - one continuous bar in the same style, not a separate sprite, fill
     *  rises from the bottom. length = the bar's screen height. */
    public static void drawVerticalProgressBar(GuiGraphics g, int x, int y, int length, long cur, long max, int colorArgb) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(-90));
        g.pose().translate(0, length, 0);
        drawEnergyBar(g, 0, 0, length, cur, max, colorArgb);
        g.pose().popPose();
    }

    private static void drawBarSegments(GuiGraphics g, int x, int y, int totalW, int midH,
            int uEmpty, int uMid, int uEnd, int vTop, int vMid, int vBot) {
        final int CAP = 8;
        int midW = Math.max(0, totalW - CAP * 2);
        int botY = y + 3 + midH;

        blit(g, x, y, uEmpty, vTop, CAP, 3);
        blitMiddleRow(g, x, y + 3, uEmpty, vMid, CAP, midH);
        blit(g, x, botY, uEmpty, vBot, CAP, 3);

        for (int step = 0; step < midW; step += 8) {
            int segmentW = Math.min(8, midW - step);
            blit(g, x + CAP + step, y, uMid, vTop, segmentW, 3);
            blitMiddleRow(g, x + CAP + step, y + 3, uMid, vMid, segmentW, midH);
            blit(g, x + CAP + step, botY, uMid, vBot, segmentW, 3);
        }

        blit(g, x + totalW - CAP, y, uEnd, vTop, CAP, 3);
        blitMiddleRow(g, x + totalW - CAP, y + 3, uEnd, vMid, CAP, midH);
        blit(g, x + totalW - CAP, botY, uEnd, vBot, CAP, 3);
    }

    private static void drawFilledBarSegments(GuiGraphics g, int x, int y, int totalW, int filled, int midH,
            int uStart, int uMid, int uEnd, int vTop, int vMid, int vBot) {
        final int CAP = 8;
        int midW = Math.max(0, totalW - CAP * 2);
        int botY = y + 3 + midH;

        int fStart = Math.min(CAP, filled);
        blit(g, x, y, uStart, vTop, fStart, 3);
        blitMiddleRow(g, x, y + 3, uStart, vMid, fStart, midH);
        blit(g, x, botY, uStart, vBot, fStart, 3);

        if (filled > CAP && midW > 0) {
            int fMid = Math.min(midW, filled - CAP);
            for (int step = 0; step < fMid; step += 8) {
                int segmentW = Math.min(8, fMid - step);
                blit(g, x + CAP + step, y, uMid, vTop, segmentW, 3);
                blitMiddleRow(g, x + CAP + step, y + 3, uMid, vMid, segmentW, midH);
                blit(g, x + CAP + step, botY, uMid, vBot, segmentW, 3);
            }
        }

        if (filled > totalW - CAP) {
            int fEnd = Math.min(CAP, filled - (totalW - CAP));
            if (fEnd > 0) {
                blit(g, x + totalW - CAP, y, uEnd, vTop, fEnd, 3);
                blitMiddleRow(g, x + totalW - CAP, y + 3, uEnd, vMid, fEnd, midH);
                blit(g, x + totalW - CAP, botY, uEnd, vBot, fEnd, 3);
            }
        }
    }
    private static void setTint(GuiGraphics g, int colorArgb) {
        float a = ((colorArgb >> 24) & 0xFF) / 255.0f;
        float r = ((colorArgb >> 16) & 0xFF) / 255.0f;
        float gr = ((colorArgb >> 8) & 0xFF) / 255.0f;
        float b = (colorArgb & 0xFF) / 255.0f;
        if (a == 0) a = 1.0f;
        g.setColor(r, gr, b, a);
    }

    /** Integer-only blit - prevents sub-pixel blur. */
    private static void blit(GuiGraphics g, int x, int y, int u, int v, int w, int h) {
        g.blit(TEXTURE, x, y, (float) u, (float) v, w, h, TEX_W, TEX_H);
    }

    /** Repeats the art's 1px middle row to reach the requested height.
     *
     *  <p>{@link #blit} uses one rect for BOTH source and destination, so asking it for a 14px
     *  middle row would sample v..v+14 in the sheet and run straight through the bottom row's
     *  pixels (and whatever sits above them). Repeating the single row instead keeps every blit at
     *  native 1px, which is what makes a thicker bar crisp instead of smeared.
     */
    private static void blitMiddleRow(GuiGraphics g, int x, int y, int u, int v, int w, int h) {
        for (int row = 0; row < h; row++) {
            blit(g, x, y + row, u, v, w, 1);
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // Solar Generator's own screen (instance side)
    // ════════════════════════════════════════════════════════════════════════

    // Battery-style mid-pane layout: energy bar across the middle with the stored/max text on
    // it, and the generation rate reading out beneath it.
    private static final int ENERGY_BAR_X = 8;
    private static final int ENERGY_BAR_Y = 46;
    private static final int ENERGY_BAR_WIDTH = 160;
    private static final int GEN_LINE_Y = 57;

    public AdvancedModularMachineScreen(SolarGeneratorMenu menu, Inventory playerInv, Component title) {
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

        drawNineSlice(g, x, y, imageWidth, imageHeight);
        drawTitleBar(g, x, y, imageWidth);

        // Energy bar, driven by the real block entity
        SolarGeneratorBlockEntity be = (SolarGeneratorBlockEntity) menu.blockEntity;
        long stored = be.getEnergyStoredLong();
        long max = be.getMaxEnergyStoredLong();
        drawEnergyBar(g, x + ENERGY_BAR_X, y + ENERGY_BAR_Y, ENERGY_BAR_WIDTH, stored, max, 0xFFFFFFFF);

        String energy = FeFormat.format(stored) + " / " + FeFormat.format(max) + " FE";
        int textX = ENERGY_BAR_X + Math.max(0, (ENERGY_BAR_WIDTH - font.width(energy)) / 2);
        g.drawString(font, energy, x + textX, y + ENERGY_BAR_Y, 0xFFFFFF, true);

        for (Slot slot : menu.slots) {
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            drawSlot(g, sx, sy);
            if (isSlot(slot, SolarGeneratorBlockEntity.POWER_UPGRADE_SLOT)) {
                drawUpgradeIcon(g, sx, sy);
            } else if (isSlot(slot, SolarGeneratorBlockEntity.CHARGE_SLOT)) {
                drawChargeIcon(g, sx, sy);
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

        SolarGeneratorBlockEntity be = (SolarGeneratorBlockEntity) menu.blockEntity;
        long genPerTick = be.getCurrentGenPerTick();
        String genText = genPerTick > 0 ? "+" + FeFormat.format(genPerTick) + " FE/t" : "Not generating";
        int genColor = genPerTick > 0 ? 0xAADFFF : 0x999999;
        g.drawString(font, genText, ENERGY_BAR_X, GEN_LINE_Y, genColor, false);
    }

    // ─── INPUT (title bar drag) ──────────────────────────────────────────────

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && inTitleBar(mx, my, leftPos, topPos, imageWidth)) {
            beginTitleBarDrag(mx, my);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
