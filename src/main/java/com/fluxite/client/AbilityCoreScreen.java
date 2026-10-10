package com.fluxite.client;

import com.fluxite.ability.Ability;
import com.fluxite.ability.AbilityRegistry;
import com.fluxite.ability.AbilitySlotResolver;
import com.fluxite.ability.FluxiteWarpAbility;
import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.AbilityCoreEnergyStorage;
import com.fluxite.energy.FeFormat;
import com.fluxite.inventory.AbilityItemStackHandler;
import com.fluxite.menu.AbilityCoreMenu;
import com.fluxite.menu.AdvancedModularMachineScreen;
import com.fluxite.menu.FluxiteScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

import java.util.ArrayList;
import java.util.List;

/** Ability Core GUI: shared AdvancedModularMachineScreen chrome, per-slot-type icons drawn
 *  centered from the shared master sheet (power/defense/ability/upgrade), a tier-coloured charge
 *  bar, the bound key over each ability slot, and live stat tooltips for ability slots. Icons
 *  are tight sprites centered in the 18x18 cell via AdvancedModularMachineScreen.drawSlotIcon.
 *
 *  Slot.index is overwritten by AbstractContainerMenu.addSlot() with the menu-wide slot
 *  position, so handler-local indices must go through handlerIndexOf()
 *  (SlotItemHandler#getSlotIndex) - never slot.index. */
public class AbilityCoreScreen extends FluxiteScreen<AbilityCoreMenu> {

    private static final int SLOT_TEX_SIZE = 18; // the cell (fallback backdrop + border)

    // Tier bar colors - same values as the item's inventory-icon bar.
    private static final int[] TIER_BAR_COLOR = {
            0xFF158528, // Tier 1: rgb(21,133,40)
            0xFF845216, // Tier 2: rgb(132,82,22)
            0xFF157985  // Tier 3: rgb(21,121,133)
    };

    // Charge bar sits on the same row as the title, to its right.
    private static final int BAR_X = 92;
    private static final int BAR_Y = 7;
    private static final int BAR_HEIGHT = 7;

    public AbilityCoreScreen(AbilityCoreMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
        this.imageWidth = 178;   // trimmed down from 230 - was mostly empty space
        this.imageHeight = 200;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 96; // sits just above the grid (grid starts at y=106) instead of inside it
    }

    /** This MC version hardcodes label colours meant for light panels, so both labels are
     *  drawn here in a light colour that shows on the dark frame. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xDDDDDD, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xDDDDDD, false);
    }

    /** The real handler-local slot number - see class doc. Falls back to slot.index for plain Slots (player inv). */
    private static int handlerIndexOf(Slot slot) {
        return slot instanceof SlotItemHandler sih ? sih.getSlotIndex() : slot.index;
    }

    private int barWidth() {
        return imageWidth - BAR_X - 8;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        AdvancedModularMachineScreen.drawNineSlice(graphics, x, y, imageWidth, imageHeight);
        AdvancedModularMachineScreen.drawTitleBar(graphics, x, y, imageWidth);

        // Slot icons come from the shared master sheet via drawSlotIcon (draw*Icon helpers),
        // which centers each tight sprite in the 18x18 cell.
        for (Slot slot : menu.slots) {
            int handlerIndex = handlerIndexOf(slot);
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            AdvancedModularMachineScreen.drawSlot(graphics, sx, sy);

            if (handlerIndex == UpgradeTiers.STORAGE_SLOT_INDEX && slot instanceof SlotItemHandler) {
                AdvancedModularMachineScreen.drawPowerIcon(graphics, sx, sy);
            } else if (handlerIndex == UpgradeTiers.DEFENSE_SLOT_INDEX && slot instanceof SlotItemHandler) {
                AdvancedModularMachineScreen.drawDefenseIcon(graphics, sx, sy);
            } else if (AbilityItemStackHandler.isAbilitySlot(handlerIndex) && slot instanceof SlotItemHandler) {
                AdvancedModularMachineScreen.drawAbilityIcon(graphics, sx, sy);
            } else if (AbilityItemStackHandler.isExpansionSlot(handlerIndex) && slot instanceof SlotItemHandler) {
                int expansionIndex = (handlerIndex - UpgradeTiers.EXPANSION_SLOT_START) / UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY;
                boolean hasModule = !menu.getSlotsHandler().getStackInSlot(
                        UpgradeTiers.ABILITY_SLOT_START + expansionIndex).isEmpty();
                if (hasModule) {
                    AdvancedModularMachineScreen.drawUpgradeIcon(graphics, sx, sy);
                } else {
                    // Expansion slots only work once their module sits in the ability slot above.
                    AdvancedModularMachineScreen.drawSlotDisabled(graphics, sx, sy);
                }
            }
            // else: player inventory/hotbar slots - just the shared plain slot backing.
        }

        renderChargeBar(graphics, x, y);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
            beginTitleBarDrag(mouseX, mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void renderChargeBar(GuiGraphics graphics, int x, int y) {
        int barX = x + BAR_X;
        int barY = y + BAR_Y;
        int width = barWidth();

        AbilityCoreEnergyStorage energy = new AbilityCoreEnergyStorage(menu.coreStack);
        int tier = energy.getStorageTier();

        String text;
        if (tier < 0) {
            AdvancedModularMachineScreen.drawEnergyBar(graphics, barX, barY, width, 0, 0, 0);
            text = "Empty";
        } else {
            long max = energy.getMaxEnergyStoredLong();
            long stored = energy.getEnergyStoredLong();
            int color = TIER_BAR_COLOR[Math.min(tier, TIER_BAR_COLOR.length - 1)];
            AdvancedModularMachineScreen.drawEnergyBar(graphics, barX, barY, width, stored, max, 0xFF000000 | (color & 0xFFFFFF));
            text = FeFormat.format(stored) + " / " + FeFormat.format(max) + " FE";
        }

        // Always-visible current/total readout, centered over the bar.
        int textWidth = font.width(text);
        int textX = barX + Math.max(0, (width - textWidth) / 2);
        int textY = barY + (BAR_HEIGHT / 2) - 4;
        graphics.drawString(font, text, textX, textY, 0xFFFFFF, true);
    }

    private void renderAbilityKeyLabels(GuiGraphics graphics) {
        // Item icons are drawn through a depth-writing 3D pass, so push the label forward in
        // Z to guarantee it stays on top of the icon.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300);
        for (Slot slot : menu.slots) {
            int handlerIndex = handlerIndexOf(slot);
            if (!(slot instanceof SlotItemHandler) || !AbilityItemStackHandler.isAbilitySlot(handlerIndex)) continue;
            int abilityIndex = handlerIndex - UpgradeTiers.ABILITY_SLOT_START;
            if (abilityIndex < 0 || abilityIndex >= ModKeyMappings.ABILITY_SLOTS.length) continue;

            String label = ModKeyMappings.ABILITY_SLOTS[abilityIndex].getTranslatedKeyMessage().getString();
            int sx = leftPos + slot.x;
            int sy = topPos + slot.y;
            graphics.drawString(font, label, sx + 1, sy + SLOT_TEX_SIZE - 9, 0xFFFFFF, true);
        }
        graphics.pose().popPose();
    }

    /** Appends the live damage/power/speed/efficiency stats for a hovered ability slot. */
    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> tooltip = new ArrayList<>(super.getTooltipFromContainerItem(stack));

        if (hoveredSlot == null || !(hoveredSlot instanceof SlotItemHandler)) return tooltip;
        int handlerIndex = handlerIndexOf(hoveredSlot);
        if (!AbilityItemStackHandler.isAbilitySlot(handlerIndex)) return tooltip;

        Ability ability = AbilityRegistry.get(stack.getItem()).orElse(null);
        if (ability == null) return tooltip;

        int abilityIndex = handlerIndex - UpgradeTiers.ABILITY_SLOT_START;
        AbilitySlotResolver.ExpansionStats stats =
                AbilitySlotResolver.computeExpansionStats(menu.getSlotsHandler(), abilityIndex);

        int totalDamage = ability.applySpeedDamageBonus(
                (int) Math.round(ability.baseDamage() * stats.damageMultiplier()), stats.speedPercent());
        // The orbital laser's core draw is deliberately flat: power upgrades raise the NETWORK cost and
        // the beam's size, never the core's own consumption, so it must bypass this slot's
        // power-cost multiplier the same way the server's consumeEnergy call does.
        boolean isOrbitalLaser = ability instanceof OrbitalLaserAbility;
        long powerUse = isOrbitalLaser
                ? ability.baseActivationCost()
                : stats.computeCost(ability.baseActivationCost());

        if (totalDamage > 0) {
            tooltip.add(Component.literal("§7Damage: §f" + totalDamage));
        }
        boolean isWarp = ability instanceof FluxiteWarpAbility;
        if (!isWarp) {
            // Warp's base cost is always 0, so its own distance-based "Power use" line
            // (liveTooltipLines below) replaces this one.
            tooltip.add(Component.literal("§7Power use: §f" + FeFormat.format(powerUse) + " FE"));
        }
        if (stats.speedPercent() != 0) {
            tooltip.add(Component.literal("§7Speed bonus: §f+" + stats.speedPercent() + "%"));
        }
        if (stats.efficiencyPercent() != 0) {
            tooltip.add(Component.literal("§7Efficiency bonus: §f-" + stats.efficiencyPercent() + "%"));
        }
        if (ability instanceof FluxiteWarpAbility warpAbility && this.minecraft != null && this.minecraft.player != null) {
            // Needs the live bookmark + viewer position, which extraTooltipLines can't see.
            // The bookmark lives on the warp module item itself (the hovered stack here).
            tooltip.addAll(warpAbility.liveTooltipLines(stats, stack, this.minecraft.player));
        } else {
            tooltip.addAll(ability.extraTooltipLines(stats));
        }
        if (ability instanceof OrbitalLaserAbility && this.minecraft != null && this.minecraft.player != null) {
            tooltip.addAll(orbitalLaserCapacityLines(this.minecraft.player, stats));
        }
        return tooltip;
    }

    /** "Provided against needed" for the orbital laser, green when a shot would be allowed and
     *  red when it would not. The pool is computed with the same static the server validates
     *  against, over the client's own copy of the grid, so this can never claim the module can
     *  fire when the server would refuse. */
    private static List<Component> orbitalLaserCapacityLines(
            net.minecraft.world.entity.player.Player player,
            AbilitySlotResolver.ExpansionStats stats) {
        List<Component> lines = new ArrayList<>();
        long pool = DysonSphereSavedData.laserPoolFor(DysonSphereClientCache.grid(),
                DysonSphereClientCache.gridSize(), player.getUUID(),
                DysonConfig.sailsPerPixel(), Math.max(1, DysonConfig.framesPerPixel()),
                DysonConfig.capacityPerSail());
        // The pool is NETWORK capacity, so it is compared against the scaled network cost - the
        // same one the server checks - not the core's flat draw.
        long cost = OrbitalLaserAbility.laserCost(stats.powerItemCount());
        boolean enough = pool >= cost;
        String colour = enough ? "§a" : "§c";
        lines.add(Component.literal(colour + "Laser capacity: " + FeFormat.format(pool) + " FE"));
        lines.add(Component.literal(colour + "Network cost: " + FeFormat.format(cost) + " FE"));
        return lines;
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        renderAbilityKeyLabels(graphics);
    }
}
