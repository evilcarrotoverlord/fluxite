package com.fluxite.menu;

import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.client.DysonSphereClientCache;
import com.fluxite.data.RailgunMode;
import com.fluxite.data.SpherePixel;
import com.fluxite.energy.FeFormat;
import com.fluxite.network.ToggleRailgunModePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Railgun screen: capacitor, mode and status above three ammo feed slots. The sphere cube and
 *  colour picker live on the Collector and Dyson Terminal screens instead. */
public class RailgunScreen extends FluxiteScreen<RailgunMenu> {

	private static final int ENERGY_BAR_X = 8;
	private static final int ENERGY_BAR_Y = 22;
	private static final int ENERGY_BAR_W = 160;

	private static final int INFO_X = 8;
	private static final int INFO_Y = 40;
	private static final int INFO_W = 160;
	private static final int INFO_H = 100;

	private static final int MODE_BTN_X = 14;
	private static final int MODE_BTN_Y = 48;
	private static final int MODE_BTN_W = 70;
	private static final int MODE_BTN_H = 16;

	private static final int[][] FEED_ICONS = {{102, 27, 14, 14}, {112, 40, 16, 12}, {116, 25, 12, 15}};
	private static final ResourceLocation FEED_FRAME =
			ResourceLocation.fromNamespaceAndPath("fluxite", "textures/gui/frame.png");

	public RailgunScreen(RailgunMenu menu, Inventory playerInventory, Component title) {
		super(menu, playerInventory, title);
		this.imageWidth = 176;
		this.imageHeight = 256;
		this.titleLabelX = 8;
		this.titleLabelY = 9;
		this.inventoryLabelX = 8;
		this.inventoryLabelY = 160;
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		int x = leftPos;
		int y = topPos;
		AdvancedModularMachineScreen.drawNineSlice(graphics, x, y, imageWidth, imageHeight);
		AdvancedModularMachineScreen.drawTitleBar(graphics, x, y, imageWidth);

		RailgunBlockEntity be = menu.blockEntity;
		AdvancedModularMachineScreen.drawEnergyBar(graphics, x + ENERGY_BAR_X, y + ENERGY_BAR_Y,
				ENERGY_BAR_W, be.storedEnergy, be.capacity, 0xFF00E5FF);
		String charge = FeFormat.format(be.storedEnergy) + " / " + FeFormat.format(be.capacity) + " FE";
		graphics.drawCenteredString(font, charge, x + ENERGY_BAR_X + ENERGY_BAR_W / 2,
				y + ENERGY_BAR_Y - 1, 0xFFFFFF);

		AdvancedModularMachineScreen.drawInfoBackground(graphics, x + INFO_X, y + INFO_Y, INFO_W, INFO_H);
		boolean pressed = be.mode == RailgunMode.FRAME || be.mode == RailgunMode.LASER;
		AdvancedModularMachineScreen.drawButton(graphics, x + MODE_BTN_X, y + MODE_BTN_Y,
				MODE_BTN_W, MODE_BTN_H, pressed, mouseX, mouseY);
		String modeLabel = "MODE: " + be.mode.label();
		graphics.drawCenteredString(font, modeLabel, x + MODE_BTN_X + MODE_BTN_W / 2,
				y + MODE_BTN_Y + (MODE_BTN_H - 9) / 2, be.mode.colour());
		graphics.drawString(font, statusText(be), x + MODE_BTN_X + MODE_BTN_W + 6,
				y + MODE_BTN_Y + 3, statusColour(be), false);
		graphics.drawString(font, "Owner: " + ownerLabel(be.owner), x + MODE_BTN_X,
				y + 68, 0xFFFFFF, false);
		graphics.drawString(font, targetText("SAIL", be.sailTargetFace, be.sailTargetPixel),
				x + 38, y + 84, 0x88DDFF, false);
		graphics.drawString(font, targetText("FRAME", be.frameTargetFace, be.frameTargetPixel),
				x + 38, y + 102, 0xFF88FF, false);
		graphics.drawString(font, targetText("LASER", be.laserTargetFace, be.laserTargetPixel),
				x + 38, y + 120, 0xFFB347, false);

		for (Slot slot : menu.slots) {
			AdvancedModularMachineScreen.drawSlot(graphics, x + slot.x - 1, y + slot.y - 1);
		}
		for (int i = 0; i < 3; i++) {
			Slot feedSlot = menu.slots.get(i);
			int sx = x + feedSlot.x - 1;
			int sy = y + feedSlot.y - 1;
			if (!feedSlot.hasItem()) {
				int[] icon = FEED_ICONS[i];
				AdvancedModularMachineScreen.drawSlotIcon(graphics, sx, sy,
						icon[0], icon[1], icon[2], icon[3]);
			}
			graphics.blit(FEED_FRAME, sx, sy, 0, 0, 18, 18, 18, 18);
		}
	}

	private static String ownerLabel(UUID owner) {
		if (owner == null) return "none";
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player != null && owner.equals(minecraft.player.getUUID())) return "You";
		String name = DysonSphereClientCache.nameOf(owner);
		if (name == null && minecraft.getConnection() != null) {
			var info = minecraft.getConnection().getPlayerInfo(owner);
			if (info != null && info.getProfile().getName() != null) name = info.getProfile().getName();
		}
		return name != null ? name : owner.toString();
	}

	private static String targetText(String label, int face, int pixel) {
		if (face < 0 || pixel < 0) return label + ": none";
		int grid = Math.max(1, DysonSphereClientCache.gridSize());
		return label + ": f" + face + " (" + (pixel % grid) + "," + (pixel / grid) + ")";
	}

	private static String statusText(RailgunBlockEntity be) {
		RailgunMode effective = be.effectiveMode();
		boolean hasLoad = be.itemHandler.getStackInSlot(RailgunBlockEntity.slotFor(effective))
				.is(RailgunBlockEntity.expectedAmmo(effective));
		if (!be.isValidLocation()) return "Invalid";
		if (!be.hasTarget()) return "No target";
		if (!hasLoad) {
			return switch (effective) {
				case FRAME -> "No frames";
				case LASER -> "No lasers";
				default -> "No sails";
			};
		}
		if (!be.isLaserMode() && be.storedEnergy < be.costPerShot) return "No power";
		if (!be.hasLineOfSightToSun()) return "Obstructed";
		return "Firing";
	}

	private static int statusColour(RailgunBlockEntity be) {
		return switch (statusText(be)) {
			case "Firing" -> 0x55FF55;
			case "No power" -> 0xFFAA55;
			case "Invalid", "Obstructed" -> 0xFF7777;
			default -> 0x999999;
		};
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
		graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xA0A0A0, false);
	}

	private void renderTooltipLines(GuiGraphics graphics, int mouseX, int mouseY, Component... components) {
		List<FormattedCharSequence> lines = new ArrayList<>();
		for (Component component : components) lines.add(component.getVisualOrderText());
		graphics.renderTooltip(font, lines, mouseX, mouseY);
	}

	private static List<Component> laserCapacityLines(RailgunBlockEntity be) {
		Minecraft minecraft = Minecraft.getInstance();
		UUID owner = be.owner;
		long capacity = SpherePixel.focusCapacity(DysonSphereClientCache.grid(), owner);
		long banked = SpherePixel.focusStored(DysonSphereClientCache.grid(), owner);
		int upgrades = 0;
		boolean ownRailgun = owner != null && minecraft.player != null && owner.equals(minecraft.player.getUUID());
		if (ownRailgun) {
			upgrades = OrbitalLaserAbility.resolveSlotted(minecraft.player)
					.map(resolved -> resolved.context().powerItemCount()).orElse(0);
		}
		long cost = OrbitalLaserAbility.laserCost(upgrades);
		boolean enough = capacity >= cost && banked >= cost;
		int colour = enough ? 0x55FF55 : 0xFF5555;
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal("Laser capacity: " + FeFormat.format(banked) + " / " + FeFormat.format(capacity) + " FE")
				.withStyle(style -> style.withColor(colour)));
		lines.add(Component.literal("Network cost: " + FeFormat.format(cost) + " FE").withStyle(style -> style.withColor(colour)));
		if (capacity > 0 && banked < capacity) {
			long rate = (long) SpherePixel.focusCount(DysonSphereClientCache.grid(), owner) * SpherePixel.FOCUS_CHARGE_PER_TICK;
			long seconds = rate <= 0 ? 0 : (capacity - banked + rate - 1) / rate / 20;
			lines.add(Component.literal("Charging: " + FeFormat.format(rate) + " FE/t" + (seconds > 0 ? " - full in " + seconds + "s" : ""))
					.withStyle(style -> style.withColor(0xAAAAAA)));
		}
		if (!ownRailgun) {
			lines.add(Component.literal("Cost assumes no control-module upgrades").withStyle(style -> style.withColor(0x999999)));
		}
		return lines;
	}

	@Override
	protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
		super.renderTooltip(graphics, mouseX, mouseY);
		int x = leftPos;
		int y = topPos;
		if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
				x + MODE_BTN_X, y + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H)) {
			RailgunBlockEntity be = menu.blockEntity;
			RailgunMode mode = be.mode;
			String detail = switch (mode) {
				case AUTO -> "Auto: laser, then frame, then sail target (" + be.effectiveMode().label() + " now)";
				case SAIL -> "Fires solar sails to build pixels";
				case FRAME -> "Fires dyson frames into your sail-complete pixels";
				case LASER -> "Fires orbital lasers into your own pixels (network energy)";
			};
			List<Component> lines = new ArrayList<>();
			lines.add(Component.literal("Mode: " + mode.label()));
			lines.add(Component.literal(detail));
			if (be.effectiveMode() == RailgunMode.LASER) lines.addAll(laserCapacityLines(be));
			renderTooltipLines(graphics, mouseX, mouseY, lines.toArray(new Component[0]));
			return;
		}
		String[] feedNames = {"solar sails", "dyson frames", "fluxite lasers"};
		for (int i = 0; i < 3; i++) {
			Slot feedSlot = menu.slots.get(i);
			if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
					x + feedSlot.x - 1, y + feedSlot.y - 1, 18, 18) && !feedSlot.hasItem()) {
				renderTooltipLines(graphics, mouseX, mouseY,
						Component.literal("Load " + feedNames[i]),
						Component.literal("Each shot consumes one " + feedNames[i]));
				return;
			}
		}
		if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
				x + ENERGY_BAR_X, y + ENERGY_BAR_Y, ENERGY_BAR_W, 7)) {
			RailgunBlockEntity be = menu.blockEntity;
			renderTooltipLines(graphics, mouseX, mouseY,
					Component.literal(FeFormat.format(be.storedEnergy) + " / " + FeFormat.format(be.capacity) + " FE"),
					Component.literal(FeFormat.format(be.costPerShot) + " FE per shot"));
		}
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
				leftPos + MODE_BTN_X, topPos + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H)) {
			PacketDistributor.sendToServer(new ToggleRailgunModePacket(menu.blockEntity.getBlockPos()));
			return true;
		}
		if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
			beginTitleBarDrag(mouseX, mouseY);
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		endTitleBarDrag();
		return super.mouseReleased(mouseX, mouseY, button);
	}
}
