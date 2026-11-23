package com.fluxite.menu;

import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.energy.FeFormat;
import com.fluxite.menu.AdvancedModularMachineScreen;
import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.client.DysonSphereClientCache;
import com.fluxite.client.gui.SphereCubeWidget;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.RailgunMode;
import com.fluxite.data.SpherePixel;
import com.fluxite.network.ShootSailPacket;
import com.fluxite.network.StartSailMovePacket;
import com.fluxite.network.ToggleRailgunModePacket;
import com.fluxite.network.UpdatePlayerColorPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Railgun's screen, using the shared AdvancedModularMachineScreen chrome.
 *
 *  The targeting cube is the centrepiece: a rotatable 6-face grid (one cell per sphere pixel,
 *  resolution from DysonSphereClientCache#gridSize) around a sun-textured core - drag to spin it,
 *  click a cell on a face turned toward you
 *  to aim this railgun there. Firing then happens server-side on its own (RailgunBlockEntity.tick)
 *  whenever it is charged, loaded and has line of sight, so this screen needn't stay open.
 *
 *  Below the cube: a compact RGB slider row (R/G/B tracks, live "#RRGGBB" value and swatch) that
 *  edits the owner's sphere colour directly on the main screen - no popup to get lost behind the
 *  sun. The status line rides the top-right of the title bar, the capacitor readout overlays the
 *  energy bar and the target hint sits directly under it. Hover tooltips cover the energy bar
 *  (including the per-shot cost), the sail slot and every cube cell. */
public class RailgunScreen extends FluxiteScreen<RailgunMenu> {

    private static final int ENERGY_BAR_X = 8;
    private static final int ENERGY_BAR_Y = 22;
    private static final int ENERGY_BAR_WIDTH = 244;

    private static final int CUBE_CENTER_X = 130;
    private static final int CUBE_CENTER_Y = 142;
    private static final int CUBE_RADIUS = 55;

    /** Info-panel backdrop behind the cube: right under the hint lines, above the RGB/mode
     *  row, strictly inside the window. The title strip above uses the same info art. */
    private static final int CUBE_BG_X = 20;
    private static final int CUBE_BG_Y = 46;
    private static final int CUBE_BG_W = 220;
    private static final int CUBE_BG_H = 184;

    // Status line, top-right of the shared title bar (was below the energy bar).
    private static final int STATUS_Y = 9;
    // Stored/capacity readout overlaid on the energy bar; the target + move hints sit just under it.
    private static final int HINT_Y = ENERGY_BAR_Y + 12;
    private static final int MOVE_HINT_Y = HINT_Y + 11;

    // Sail vs frame mode toggle button (chrome button), on the RGB header row right next to the "RGB" label.
    private static final int MODE_BTN_W = 84;
    private static final int MODE_BTN_H = 14;

    // RGB sliders live directly on the main screen (below the cube), replacing the old popup and
    // the custom-colour button. The track shows the live value; the header row shows "#RRGGBB" and
    // a swatch of the current colour.
    private static final int RGB_X = 16;
    private static final int RGB_Y = 234;
    private static final int RGB_TRACK_W = 130;
    private static final int SLIDER_H = 6;
    private static final int SLIDER_ROW = 8;
    private static final int SWATCH_SIZE = 8;

    // Sail vs frame mode toggle button, on the RGB header row right next to the "RGB" label.
    private static final int MODE_BTN_X = RGB_X + 30;
    private static final int MODE_BTN_Y = RGB_Y - 1;

    private final SphereCubeWidget cubeWidget = new SphereCubeWidget();

    // RGB slider state (always visible on the main screen).
    private boolean rgbInit;
    private int pickerChannel = -1;   // slider currently being dragged, -1 = none
    private final int[] pickerRgb = new int[3];

    /** {face, pixel} of a completed, owned pixel marked for relocation, or null when movement
     *  mode is off. Set with a right-click; the next left-click on an empty cell starts the move. */
    private int[] moveSource;

    public RailgunScreen(RailgunMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 260;
        this.imageHeight = 368;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 49;
        this.inventoryLabelY = 278;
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
        // Empty feed slots show their ammo type as a ghost icon.
        int[][] feedIcons = { {102, 27, 14, 14}, {112, 40, 16, 12}, {116, 25, 12, 15} };
        for (int i = 0; i < 3; i++) {
            Slot feedSlot = menu.slots.get(i);
            if (!feedSlot.hasItem()) {
                AdvancedModularMachineScreen.drawSlotIcon(graphics, x + feedSlot.x - 1, y + feedSlot.y - 1,
                        feedIcons[i][0], feedIcons[i][1], feedIcons[i][2], feedIcons[i][3]);
            }
        }
        ResourceLocation frameTex = ResourceLocation.fromNamespaceAndPath("fluxite", "textures/gui/frame.png");
        for (int i = 0; i < 3; i++) {
            Slot feedSlot = menu.slots.get(i);
            graphics.blit(frameTex, x + feedSlot.x - 1, y + feedSlot.y - 1, 0, 0, 18, 18, 18, 18);
        }

        RailgunBlockEntity be = menu.blockEntity;
        AdvancedModularMachineScreen.drawEnergyBar(graphics, x + ENERGY_BAR_X, y + ENERGY_BAR_Y,
                ENERGY_BAR_WIDTH, be.storedEnergy, be.capacity, 0xFF00E5FF);

        float gameTimeT = minecraft != null && minecraft.level != null
                ? minecraft.level.getGameTime() + partialTick : 0f;
        AdvancedModularMachineScreen.drawInfoBackground(graphics,
                x + CUBE_BG_X, y + CUBE_BG_Y, CUBE_BG_W, CUBE_BG_H);
        // Scissor the cube (sun core included) onto the info-panel backdrop: pan/zoom can push
        // the rotated cube past the panel's edge, and clipping here keeps it inside the box
        // instead of spilling over the window chrome. When the GUI is scaled down, the scissor
        // rect must be in screen space (not the scaled pose space), so we divide by guiScale.
        int cull = 3;
        graphics.enableScissor(x + CUBE_BG_X + cull, y + CUBE_BG_Y + cull,
                x + CUBE_BG_X + CUBE_BG_W - cull, y + CUBE_BG_Y + CUBE_BG_H - cull);
        cubeWidget.render(graphics, x + CUBE_CENTER_X, y + CUBE_CENTER_Y, CUBE_RADIUS, mouseX, mouseY,
                be.targetFace, be.targetPixel, moveSource, gameTimeT);
        graphics.disableScissor();

        // RGB sliders are plain main-screen content drawn after the cube (and below it, so there
        // is no layering fight with the sun at all).
        renderRgbSliders(graphics, x, y);

        // Mode toggle button (sail launching vs frame launching), next to the RGB header.
        drawModeButton(graphics, mouseX, mouseY);
    }

    /** The player's current sphere colour, mirrored from the last sync so the selected swatch and
     *  the preview always match what the sun actually shows. */
    private int currentColour() {
        if (minecraft == null || minecraft.player == null) return 0xFFFFFF;
        return DysonSphereClientCache.colorOf(minecraft.player.getUUID());
    }

    /** One-shot copy of the player's current colour so the sliders start where the sun shows. */
    private void ensureRgb() {
        if (rgbInit || minecraft == null || minecraft.player == null) return;
        int c = currentColour();
        pickerRgb[0] = (c >> 16) & 0xFF;
        pickerRgb[1] = (c >> 8) & 0xFF;
        pickerRgb[2] = c & 0xFF;
        rgbInit = true;
    }

    private void renderRgbSliders(GuiGraphics graphics, int x, int y) {
        ensureRgb();
        int rx = x + RGB_X;
        int ry = y + RGB_Y;

        // Header row: label + live hex value + a swatch of the colour (replaces the old popup's
        // "value and colour" readout; the custom-colour button is gone).
        int shown = (pickerRgb[0] << 16) | (pickerRgb[1] << 8) | pickerRgb[2];
        String hex = "#" + String.format("%06X", shown);
        graphics.drawString(font, "RGB", rx, ry, 0xA0A0A0, false);
        graphics.drawString(font, hex, rx + RGB_TRACK_W + 10, ry, 0xFFFFFF, false);
        int swX = rx + RGB_TRACK_W + 12 + font.width(hex);
        graphics.fill(swX, ry, swX + SWATCH_SIZE, ry + SWATCH_SIZE, 0xFF000000 | shown);

        int trackLeft = rx;
        for (int i = 0; i < 3; i++) {
            int sy = ry + 18 + i * SLIDER_ROW;
            graphics.fill(trackLeft, sy, trackLeft + RGB_TRACK_W, sy + SLIDER_H, 0xFF000000);
            int knobX = trackLeft + pickerRgb[i] * RGB_TRACK_W / 255;
            graphics.fill(knobX, sy, knobX + 2, sy + SLIDER_H, 0xFFFFFFFF);
            int labelColor = i == 0 ? 0xFF7777 : i == 1 ? 0x77FF77 : 0x7777FF;
            graphics.drawString(font, ((char) ('R' + i)) + " " + pickerRgb[i],
                    trackLeft + RGB_TRACK_W + 10, sy, labelColor, false);
        }
    }

    private int pickerValueAt(double mouseX, int trackLeft, int trackW) {
        float frac = (float) (mouseX - trackLeft) / trackW;
        return Mth.clamp(Math.round(frac * 255f), 0, 255);
    }

    /** Applies the current slider colour to the local cache so the preview (and the sun itself)
     *  updates live while dragging. */
    private void applyPickerPreview() {
        if (minecraft == null || minecraft.player == null) return;
        int c = (pickerRgb[0] << 16) | (pickerRgb[1] << 8) | pickerRgb[2];
        DysonSphereClientCache.setColor(minecraft.player.getUUID(), c);
    }

    /** Sends the chosen colour to the server; called on slider release, not on every drag tick. */
    private void commitPicker() {
        int c = (pickerRgb[0] << 16) | (pickerRgb[1] << 8) | pickerRgb[2];
        if (minecraft != null && minecraft.player != null) {
            DysonSphereClientCache.setColor(minecraft.player.getUUID(), c);
        }
        PacketDistributor.sendToServer(new UpdatePlayerColorPacket(c));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xA0A0A0, false);

        RailgunBlockEntity be = menu.blockEntity;
        RailgunMode effective = be.effectiveMode();

        String statusText;
        int statusColor;
        // Laser mode consumes a fluxite laser per shot like the other two, so it has a load
        // requirement too - it just also draws its energy from the orbital network.
        boolean hasLoad = be.itemHandler.getStackInSlot(RailgunBlockEntity.slotFor(effective))
                .is(RailgunBlockEntity.expectedAmmo(effective));
        if (!be.isValidLocation()) {
            statusText = "Invalid location";
            statusColor = 0xFF7777;
        } else if (!be.hasTarget()) {
            statusText = "No target";
            statusColor = 0x999999;
        } else if (!hasLoad) {
            statusText = switch (effective) {
                case FRAME -> "No frames";
                case LASER -> "No lasers";
                default -> "No sails";
            };
            statusColor = 0x999999;
        } else if (!be.isLaserMode() && be.storedEnergy < be.costPerShot) {
            statusText = "No power";
            statusColor = 0xFFAA55;
        } else if (!be.hasLineOfSightToSun()) {
            statusText = "Obstructed";
            statusColor = 0xFF7777;
        } else {
            statusText = "Firing";
            statusColor = 0x55FF55;
        }
        // Status rides the top-right of the title bar.
        graphics.drawString(font, statusText, imageWidth - 6 - font.width(statusText), STATUS_Y, statusColor, false);

        // The railgun's own capacitor readout is overlaid on the energy bar (white w/ shadow reads
        // on both the filled cyan and the empty dark track); cost/shot lives in the bar tooltip.
        String rateText = FeFormat.format(be.storedEnergy) + " / " + FeFormat.format(be.capacity) + " FE";
        int rateWidth = font.width(rateText);
        graphics.drawString(font, rateText, (imageWidth - rateWidth) / 2, ENERGY_BAR_Y, 0xFFFFFF, false);

        // Target hint + move-mode line sit right under the power bar.
        String centeredHint;
        int hintColor;
        if (be.hasTarget()) {
            SpherePixel target = DysonSphereClientCache.pixel(be.targetFace, be.targetPixel);
            int gridSize = DysonSphereClientCache.gridSize();
            int col = be.targetPixel % gridSize, row = be.targetPixel / gridSize;
            String prefix = "Target: face " + be.targetFace + " (" + col + "," + row + ") - ";
            centeredHint = switch (effective) {
                case FRAME -> prefix + target.frameCount + " / " + DysonConfig.framesPerPixel() + " frames";
                case LASER -> prefix + target.laserCount + " / " + SpherePixel.LASERS_PER_PIXEL + " lasers";
                default -> prefix + target.sailCount + " / " + DysonConfig.sailsPerPixel() + " sails";
            };
            hintColor = 0xAADFFF;
        } else {
            centeredHint = "No target - drag to rotate, click to target it";
            hintColor = 0x999999;
        }
        graphics.drawString(font, centeredHint, ENERGY_BAR_X, HINT_Y, hintColor, false);

        if (be.owner != null) {
            String ownerName = DysonSphereClientCache.nameOf(be.owner);
            String ownerText = "Owner: " + (ownerName != null ? ownerName : "Unknown");
            int ownerWidth = font.width(ownerText);
            graphics.drawString(font, ownerText, imageWidth - 30 - ownerWidth, inventoryLabelY, 0xA0A0A0, false);
        }

        if (moveSource != null) {
            String moveMode = "Move mode - click a highlighted pixel to move " + moveSource[0] + "," + moveSource[1];
            graphics.drawString(font, moveMode, ENERGY_BAR_X, MOVE_HINT_Y, 0x66FF88, false);
        }
    }

    private void drawModeButton(GuiGraphics graphics, int mouseX, int mouseY) {
        int bx = leftPos + MODE_BTN_X;
        int by = topPos + MODE_BTN_Y;
        RailgunMode mode = menu.blockEntity.mode;
        AdvancedModularMachineScreen.drawButton(graphics, bx, by, MODE_BTN_W, MODE_BTN_H,
                mode == RailgunMode.FRAME || mode == RailgunMode.LASER, mouseX, mouseY);
        String label = "MODE: " + mode.label();
        graphics.drawString(font, label, bx + (MODE_BTN_W - font.width(label)) / 2,
                by + (MODE_BTN_H - 9) / 2, mode.colour(), false);
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        renderHoverTooltip(graphics, mouseX, mouseY);
    }

    /** "Provided against needed", coloured green when the railgun could fire and red when it could
     *  not. The pool comes from the same static the server validates against, computed over the
     *  client's own copy of the grid, so the readout can never disagree with what will actually
     *  be allowed.
     *
     *  <p>The cost scales with the power upgrades slotted in the owner's control module, which is
     *  only knowable when the railgun belongs to the player looking at it; for someone else's
     *  railgun the unupgraded cost is shown instead. */
    private static List<Component> laserCapacityLines(RailgunBlockEntity be) {
        Minecraft minecraft = Minecraft.getInstance();
        UUID owner = be.owner;
        List<Component> lines = new ArrayList<>();

        // The ceiling on a shot is the FOCUS capacity - 400M per completed 16-module pixel, summed over
        // the owner's complete pixels - not the old sails-derived laser pool. That pool was the
        // figure back when a beam drew straight off the network; with the focuses in place it
        // describes nothing the player can spend, and a single framed pixel read as several
        // teraFE when the real limit was 400M.
        long capacity = SpherePixel.focusCapacity(DysonSphereClientCache.grid(), owner);
        long banked = SpherePixel.focusStored(DysonSphereClientCache.grid(), owner);

        int upgrades = 0;
        boolean ownRailgun = owner != null && minecraft.player != null
                && owner.equals(minecraft.player.getUUID());
        if (ownRailgun) {
            upgrades = OrbitalLaserAbility.resolveSlotted(minecraft.player)
                    .map(resolved -> resolved.context().powerItemCount())
                    .orElse(0);
        }
        long cost = OrbitalLaserAbility.laserCost(upgrades);
        // Green only when the focus can both hold a shot this size and already has it banked,
        // which is what the server will actually allow.
        boolean enough = capacity >= cost && banked >= cost;
        int colour = enough ? 0x55FF55 : 0xFF5555;

        lines.add(Component.literal("Laser capacity: " + FeFormat.format(banked)
                        + " / " + FeFormat.format(capacity) + " FE")
                .withStyle(style -> style.withColor(colour)));
        // This is the NETWORK draw and is not the same number as the energy bar's own per-shot
        // cost, which is the railgun's flat capacitor fee - so both are worth showing here.
        lines.add(Component.literal("Network cost: " + FeFormat.format(cost) + " FE")
                .withStyle(style -> style.withColor(colour)));
        if (capacity > 0 && banked < capacity) {
            long rate = (long) SpherePixel.focusCount(DysonSphereClientCache.grid(), owner)
                    * SpherePixel.FOCUS_CHARGE_PER_TICK;
            long seconds = rate <= 0 ? 0 : (capacity - banked + rate - 1) / rate / 20;
            lines.add(Component.literal("Charging: " + FeFormat.format(rate) + " FE/t"
                            + (seconds > 0 ? " - full in " + seconds + "s" : ""))
                    .withStyle(style -> style.withColor(0xAAAAAA)));
        }
        if (!ownRailgun) {
            lines.add(Component.literal("Cost assumes no control-module upgrades")
                    .withStyle(style -> style.withColor(0x999999)));
        }
        return lines;
    }

    private void renderTooltipLines(GuiGraphics graphics, int mouseX, int mouseY, Component... components) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component component : components) {
            lines.add(component.getVisualOrderText());
        }
        graphics.renderTooltip(font, lines, mouseX, mouseY);
    }

    private void renderHoverTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        int[] hover = cubeWidget.hoveredCell(mouseX, mouseY, x + CUBE_CENTER_X, y + CUBE_CENTER_Y, CUBE_RADIUS);
        if (hover != null) {
            int face = hover[0], pixelIndex = hover[1];
            SpherePixel pixel = DysonSphereClientCache.pixel(face, pixelIndex);
            int gridSize = DysonSphereClientCache.gridSize();
            int col = pixelIndex % gridSize, row = pixelIndex / gridSize;

            RailgunBlockEntity be = menu.blockEntity;
            Component head = Component.literal("Face " + face + " (" + col + "," + row + ")");
            if (be.targetFace == face && be.targetPixel == pixelIndex) {
                head = head.copy().append(Component.literal("  \u2190 target"));
            }

            String ownerName = DysonSphereClientCache.nameOf(pixel.owner);
            Component ownerLine = pixel.owner == null
                    ? Component.literal("Unowned")
                    : Component.literal(ownerName != null ? "Owner: " + ownerName : "Owner: unknown player");
            java.util.List<Component> lines = new ArrayList<>();
            lines.add(head);
            if (be.effectiveMode() == RailgunMode.FRAME || be.effectiveMode() == RailgunMode.LASER) {
                lines.add(Component.literal(pixel.sailCount + " / " + DysonConfig.sailsPerPixel() + " sails"));
                lines.add(Component.literal(pixel.frameCount + " / " + DysonConfig.framesPerPixel() + " frames"));
            } else {
                lines.add(Component.literal(pixel.sailCount + " / " + DysonConfig.sailsPerPixel() + " sails"));
            }
            if (pixel.laserCount > 0 || be.effectiveMode() == RailgunMode.LASER) {
                lines.add(Component.literal(pixel.laserCount + " / " + SpherePixel.LASERS_PER_PIXEL
                        + (pixel.isLaserComplete() ? " lasers (complete)" : " lasers")));
                // The lens focus is a separate little network the module draws from, so it gets
                // its own line: what the beam can spend right now, and what it is banking towards.
                long stored = pixel.focusStored;
                lines.add(Component.literal("Focus charge: "
                        + FeFormat.format(stored) + " / " + FeFormat.format(SpherePixel.FOCUS_CAPACITY)
                        + " FE"));
                long rate = pixel.isLaserComplete() ? SpherePixel.FOCUS_CHARGE_PER_TICK : 0L;
                if (rate > 0 && stored < SpherePixel.FOCUS_CAPACITY) {
                    lines.add(Component.literal("Charging: " + FeFormat.format(rate) + " FE/t"));
                }
            }
            if (pixel.isComplete(DysonConfig.sailsPerPixel(), DysonConfig.framesPerPixel())) {
                int connections = SpherePixel.connectionCount(DysonSphereClientCache.pixels(face),
                        gridSize, pixelIndex, pixel.owner,
                        DysonConfig.sailsPerPixel(), DysonConfig.framesPerPixel());
                double generation = DysonConfig.sailsPerPixel() * 2.0 * (1.0 + 0.10 * connections);
                lines.add(Component.literal("Dyson frame - complete"));
                lines.add(Component.literal("Generation: " + FeFormat.format((long) generation) + " FE/t"));
                if (connections > 0) {
                    lines.add(Component.literal("Connected frames: " + connections + " (+" + (connections * 10) + "%)"));
                }
            } else if (pixel.sailCount >= DysonConfig.sailsPerPixel()
                    && pixel.frameCount > 0 && pixel.frameCount < DysonConfig.framesPerPixel()) {
                lines.add(Component.literal("Frames shipping - can't move"));
            }
            lines.add(ownerLine);
            if (DysonSphereClientCache.isPixelLocked(face, pixelIndex)) {
                lines.add(Component.literal("Being moved - locked"));
            }
            if (moveSource != null
                    && moveSource.length == 2
                    && !(moveSource[0] == face && moveSource[1] == pixelIndex)
                    && DysonSphereClientCache.isReachableMoveTarget(
                            moveSource[0], moveSource[1], face, pixelIndex)) {
                lines.add(Component.literal("Move " + moveSource[0] + "," + moveSource[1] + " here"));
            }
            renderTooltipLines(graphics, mouseX, mouseY, lines.toArray(new Component[0]));
            return;
        }

        // Mode toggle tooltip.
        if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                x + MODE_BTN_X, y + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H)) {
            RailgunBlockEntity be = menu.blockEntity;
            RailgunMode mode = be.mode;
            String detail = switch (mode) {
                case AUTO -> "Auto: launches whatever is loaded ("
                        + (be.effectiveMode() == RailgunMode.FRAME ? "frames" : "sails") + " now)";
                case SAIL -> "Fires solar sails to build pixels";
                case FRAME -> "Fires dyson frames into your sail-complete pixels";
                case LASER -> "Fires orbital lasers into your own pixels (network energy)";
            };
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Mode: " + mode.label()));
            lines.add(Component.literal(detail));
            // The laser readout only means something once the railgun actually resolves to laser
            // work - an AUTO railgun holding sails has no laser cost to report.
            if (be.effectiveMode() == RailgunMode.LASER) {
                lines.addAll(laserCapacityLines(be));
            }
            renderTooltipLines(graphics, mouseX, mouseY, lines.toArray(new Component[0]));
            return;
        }

        // Empty feed-slot hints; a loaded slot already shows its own item tooltip.
        String[] feedNames = {"solar sails", "dyson frames", "fluxite lasers"};
        for (int i = 0; i < 3; i++) {
            Slot feedSlot = menu.slots.get(i);
            if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + feedSlot.x - 1, y + feedSlot.y - 1, 18, 18)
                    && !feedSlot.hasItem()) {
                renderTooltipLines(graphics, mouseX, mouseY,
                        Component.literal("Load " + feedNames[i]),
                        Component.literal("Each shot consumes one " + feedNames[i]));
                return;
            }
        }

        if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + ENERGY_BAR_X, y + ENERGY_BAR_Y,
                ENERGY_BAR_WIDTH, 7)) {
            RailgunBlockEntity be = menu.blockEntity;
            renderTooltipLines(graphics, mouseX, mouseY,
                    Component.literal(FeFormat.format(be.storedEnergy) + " / " + FeFormat.format(be.capacity) + " FE"),
                    Component.literal(FeFormat.format(be.costPerShot) + " FE per shot"));
        }
    }

    // ─── INPUT (cube widget + RGB sliders + title bar drag) ─────────────────────────

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int cx = leftPos + CUBE_CENTER_X, cy = topPos + CUBE_CENTER_Y;

        // Mode toggle button flips the railgun between sail and frame launching.
        if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + MODE_BTN_X, topPos + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H)) {
            PacketDistributor.sendToServer(new ToggleRailgunModePacket(menu.blockEntity.getBlockPos()));
            return true;
        }

        // RGB sliders live on the main screen: dragging a track starts with a click on it.
        if (button == 0) {
            ensureRgb();
            int trackLeft = leftPos + RGB_X;
            for (int i = 0; i < 3; i++) {
                int sy = topPos + RGB_Y + 18 + i * SLIDER_ROW;
                if (mouseY >= sy && mouseY < sy + SLIDER_H
                        && mouseX >= trackLeft && mouseX < trackLeft + RGB_TRACK_W) {
                    pickerChannel = i;
                    pickerRgb[i] = pickerValueAt(mouseX, trackLeft, RGB_TRACK_W);
                    applyPickerPreview();
                    return true;
                }
            }
        }

        // Right-click on a completed, owned pixel enters movement mode for it; right-clicking
        // it again (or any other not-movable cell) leaves movement mode.
        if (button == 1 && cubeWidget.isOver(mouseX, mouseY, cx, cy, CUBE_RADIUS)) {
            int[] cell = cubeWidget.hitTest(mouseX, mouseY, cx, cy, CUBE_RADIUS);
            if (cell != null) {
                toggleMoveSource(cell[0], cell[1]);
                return true;
            }
        }

        if (cubeWidget.mouseClicked(mouseX, mouseY, button, cx, cy, CUBE_RADIUS)) {
            return true;
        }

        if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
            beginTitleBarDrag(mouseX, mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void toggleMoveSource(int face, int pixel) {
        if (moveSource != null && moveSource[0] == face && moveSource[1] == pixel) {
            moveSource = null;
            return;
        }
        if (minecraft == null || minecraft.player == null) {
            moveSource = null;
            return;
        }
        SpherePixel p = DysonSphereClientCache.pixel(face, pixel);
        int framesPerPixel = DysonConfig.framesPerPixel();
        boolean sailComplete = p.sailCount >= DysonConfig.sailsPerPixel();
        boolean partialFrames = p.frameCount > 0 && p.frameCount < framesPerPixel;
        // A pixel being framed right now is frozen; only sail-complete pixels (and fully built
        // dyson frames, which slide to a neighbour) can move.
        boolean movable = p.owner != null
                && p.owner.equals(minecraft.player.getUUID())
                && sailComplete
                && !partialFrames
                && !DysonSphereClientCache.isPixelLocked(face, pixel);
        moveSource = movable ? new int[]{face, pixel} : null;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (pickerChannel >= 0) {
            ensureRgb();
            int trackLeft = leftPos + RGB_X;
            pickerRgb[pickerChannel] = pickerValueAt(mouseX, trackLeft, RGB_TRACK_W);
            pickerChannel = -1;
            commitPicker();
            return true;
        }
        int cx = leftPos + CUBE_CENTER_X, cy = topPos + CUBE_CENTER_Y;
        boolean handled = cubeWidget.mouseReleased(mouseX, mouseY, cx, cy, CUBE_RADIUS, (face, pixel) -> {
            if (moveSource != null) {
                // Fully-built dyson frames slide to any pixel the cube BFS can reach through
                // unoccupied cells; reject the release client-side so a stray click can't lock a
                // cell for full flight, or fly toward something the server will refuse anyway.
                SpherePixel source = DysonSphereClientCache.pixel(moveSource[0], moveSource[1]);
                if (source.isComplete(DysonConfig.sailsPerPixel(), DysonConfig.framesPerPixel())
                        && !DysonSphereClientCache.isReachableMoveTarget(
                                moveSource[0], moveSource[1], face, pixel)) {
                    moveSource = null;
                    return;
                }
                PacketDistributor.sendToServer(new StartSailMovePacket(menu.blockEntity.getBlockPos(),
                        moveSource[0], moveSource[1], face, pixel));
                moveSource = null;
            } else {
                PacketDistributor.sendToServer(new ShootSailPacket(menu.blockEntity.getBlockPos(), face, pixel));
            }
        });
        endTitleBarDrag();
        return handled || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (pickerChannel >= 0) {
            ensureRgb();
            int trackLeft = leftPos + RGB_X;
            pickerRgb[pickerChannel] = pickerValueAt(mouseX, trackLeft, RGB_TRACK_W);
            applyPickerPreview();
            return true;
        }
        if (cubeWidget.mouseDragged(dx, dy, leftPos + CUBE_CENTER_X, topPos + CUBE_CENTER_Y, CUBE_RADIUS)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        // Scroll over the cube zooms the sphere view; anywhere else falls through.
        if (cubeWidget.isOver(mouseX, mouseY, leftPos + CUBE_CENTER_X, topPos + CUBE_CENTER_Y, CUBE_RADIUS)) {
            if (cubeWidget.mouseScrolled(verticalAmount)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }
}