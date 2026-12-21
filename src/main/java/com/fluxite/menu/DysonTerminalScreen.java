package com.fluxite.menu;

import com.fluxite.block.DysonTerminalBlockEntity;
import com.fluxite.client.DysonSphereClientCache;
import com.fluxite.client.gui.SphereCubeWidget;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.SpherePixel;
import com.fluxite.network.StartSailMovePacket;
import com.fluxite.network.TargetTerminalPixelPacket;
import com.fluxite.network.ToggleTerminalAccessPacket;
import com.fluxite.network.ToggleTerminalHologramPacket;
import com.fluxite.network.UpdatePlayerColorPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

public class DysonTerminalScreen extends FluxiteScreen<DysonTerminalMenu> {

	private static final int CUBE_CENTER_X = 130;
	private static final int CUBE_CENTER_Y = 132;
	private static final int CUBE_RADIUS = 52;
	private static final int CUBE_BG_X = 20;
	private static final int CUBE_BG_Y = 46;
	private static final int CUBE_BG_W = 220;
	private static final int CUBE_BG_H = 164;

	// RGB sliders sit to the right of the pixel info panel.
	private static final int RGB_X = 148;
	private static final int RGB_Y = 216;
	private static final int RGB_TRACK_W = 56;
	private static final int SLIDER_H = 6;
	private static final int SLIDER_ROW = 8;
	private static final int SWATCH_SIZE = 8;

	private static final int BTN_X = 148;
	private static final int BTN_Y = 300;
	private static final int BTN_W = 92;
	private static final int BTN_H = 14;

	private static final int ACCESS_BTN_X = 20;
	private static final int ACCESS_BTN_Y = 300;
	private static final int ACCESS_BTN_W = 120;
	private static final int ACCESS_BTN_H = 14;

	private static final int TARGET_X = 20;
	private static final int TARGET_Y = 214;
	private static final int TARGET_W = 120;
	private static final int TARGET_H = 80;

	private final SphereCubeWidget cubeWidget = new SphereCubeWidget();
	private boolean rgbInit;
	private int pickerChannel = -1;
	private final int[] pickerRgb = new int[]{0xFF, 0xFF, 0xFF};
	private String notice = null;
	// Right-click a completed owned pixel to pick move source, left-click destination to move.
	private int[] moveSource = null;

	// Confirm popup when clicking a cube pixel.
	private int[] pendingPixel = null; // [face, index]
	private String pendingLabel = null;
	private int pendingKind = -1; // 0 sail, 1 frame, 2 laser
	private static final int CONF_X = 40;
	private static final int CONF_Y = 110;
	private static final int CONF_W = 180;
	private static final int CONF_H = 65;
	private static final int CONF_YES_X = 70;
	private static final int CONF_BTN_Y = 150;
	private static final int CONF_BTN_W = 50;
	private static final int CONF_BTN_H = 16;
	private static final int CONF_NO_X = 140;

	public DysonTerminalScreen(DysonTerminalMenu menu, Inventory playerInventory, Component title) {
		super(menu, playerInventory, title);
		this.imageWidth = 260;
		this.imageHeight = 322;
		this.titleLabelX = 8;
		this.titleLabelY = 9;
		this.inventoryLabelX = 49;
		this.inventoryLabelY = 0;
	}

	private void confirmSelection(boolean yes) {
		if (yes && pendingPixel != null && pendingKind >= 0) {
			PacketDistributor.sendToServer(new TargetTerminalPixelPacket(
					menu.blockEntity.getBlockPos(), pendingPixel[0], pendingPixel[1], pendingKind));
		}
		pendingPixel = null;
		pendingLabel = null;
		pendingKind = -1;
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		int x = leftPos;
		int y = topPos;
		long gameTime = menu.blockEntity.getLevel() != null ? menu.blockEntity.getLevel().getGameTime() : 0L;
		float gameTimeT = gameTime + partialTick;
		DysonTerminalBlockEntity be = menu.blockEntity;

		AdvancedModularMachineScreen.drawNineSlice(graphics, x, y, imageWidth, imageHeight);
		AdvancedModularMachineScreen.drawTitleBar(graphics, x, y, imageWidth);
		String accessLabel = be.publicAccess ? "PUBLIC" : "OWNER";
		drawButton(graphics, x + ACCESS_BTN_X, y + ACCESS_BTN_Y, ACCESS_BTN_W, ACCESS_BTN_H, accessLabel,
				AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + ACCESS_BTN_X, y + ACCESS_BTN_Y, ACCESS_BTN_W, ACCESS_BTN_H),
				be.publicAccess);
		graphics.fill(x + CUBE_BG_X, y + CUBE_BG_Y, x + CUBE_BG_X + CUBE_BG_W, y + CUBE_BG_Y + CUBE_BG_H, 0xFF101010);
		graphics.fill(x + CUBE_BG_X + 1, y + CUBE_BG_Y + 1, x + CUBE_BG_X + CUBE_BG_W - 1, y + CUBE_BG_Y + CUBE_BG_H - 1, 0xFF1A1A1A);
		graphics.enableScissor(x + CUBE_BG_X + 1, y + CUBE_BG_Y + 1, x + CUBE_BG_X + CUBE_BG_W - 1, y + CUBE_BG_Y + CUBE_BG_H - 1);
		int highlightFace = be.hasLaserTarget() ? be.laserTargetFace
				: be.hasFrameTarget() ? be.frameTargetFace
				: be.sailTargetFace;
		int highlightPixel = be.hasLaserTarget() ? be.laserTargetPixel
				: be.hasFrameTarget() ? be.frameTargetPixel
				: be.sailTargetPixel;
		cubeWidget.render(graphics, x + CUBE_CENTER_X, y + CUBE_CENTER_Y, CUBE_RADIUS, mouseX, mouseY,
				highlightFace, highlightPixel, moveSource, gameTimeT);
		graphics.disableScissor();

		drawButton(graphics, x + BTN_X, y + BTN_Y, BTN_W, BTN_H,
				"3D HOLOGRAM: " + (be.hologram ? "ON" : "OFF"),
				AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + BTN_X, y + BTN_Y, BTN_W, BTN_H), be.hologram);
		renderRgbSliders(graphics, x, y);
		renderTargetList(graphics, x, y, be);
	}

	private String ownerLabel(UUID owner) {
		if (owner == null) return "unclaimed";
		if (minecraft != null && minecraft.player != null && owner.equals(minecraft.player.getUUID())) return "You";
		String name = DysonSphereClientCache.nameOf(owner);
		if (name == null && minecraft != null && minecraft.getConnection() != null) {
			var info = minecraft.getConnection().getPlayerInfo(owner);
			if (info != null && info.getProfile().getName() != null) name = info.getProfile().getName();
		}
		return name != null ? name : owner.toString();
	}

	public void showBlockedTarget(int kind) {
		pendingPixel = null;
		pendingLabel = null;
		pendingKind = -1;
		String label = kind == 0 ? "SAILS" : kind == 1 ? "FRAMES" : "LASER";
		showNotice("Finish your old " + label + " pixel first");
	}

	private static String targetText(String label, int face, int pixel) {
		if (face < 0 || pixel < 0) return label + ": none";
		int grid = Math.max(1, DysonSphereClientCache.gridSize());
		return label + ": f" + face + " (" + (pixel % grid) + "," + (pixel / grid) + ")";
	}

	private void renderTargetList(GuiGraphics graphics, int x, int y, DysonTerminalBlockEntity be) {
		graphics.fill(x + TARGET_X, y + TARGET_Y, x + TARGET_X + TARGET_W, y + TARGET_Y + TARGET_H, 0xFF101010);
		graphics.fill(x + TARGET_X + 1, y + TARGET_Y + 1, x + TARGET_X + TARGET_W - 1, y + TARGET_Y + TARGET_H - 1, 0xFF1A1A1A);
		graphics.drawString(font, "Owner: " + ownerLabel(be.owner),
				x + TARGET_X + 6, y + TARGET_Y + 5, 0xFFFFFF, false);
		graphics.drawString(font, targetText("SAIL", be.sailTargetFace, be.sailTargetPixel),
				x + TARGET_X + 6, y + TARGET_Y + 21, 0x88DDFF, false);
		graphics.drawString(font, targetText("FRAME", be.frameTargetFace, be.frameTargetPixel),
				x + TARGET_X + 6, y + TARGET_Y + 35, 0xFF88FF, false);
		graphics.drawString(font, targetText("LASER", be.laserTargetFace, be.laserTargetPixel),
				x + TARGET_X + 6, y + TARGET_Y + 49, 0xFFB347, false);
	}

	private void ensureRgb() {
		if (rgbInit || minecraft == null || minecraft.player == null) return;
		int c = DysonSphereClientCache.colorOf(minecraft.player.getUUID());
		pickerRgb[0] = (c >> 16) & 0xFF;
		pickerRgb[1] = (c >> 8) & 0xFF;
		pickerRgb[2] = c & 0xFF;
		rgbInit = true;
	}

	private void renderRgbSliders(GuiGraphics graphics, int x, int y) {
		ensureRgb();
		int rx = x + RGB_X;
		int ry = y + RGB_Y;
		int shown = (pickerRgb[0] << 16) | (pickerRgb[1] << 8) | pickerRgb[2];
		String hex = "#" + String.format("%06X", shown);
		graphics.drawString(font, "RGB", rx, ry, 0xA0A0A0, false);
		int hexX = rx + font.width("RGB") + 4;
		graphics.drawString(font, hex, hexX, ry, 0xFFFFFF, false);
		int swX = hexX + font.width(hex) + 2;
		graphics.fill(swX, ry, swX + SWATCH_SIZE, ry + SWATCH_SIZE, 0xFF000000 | shown);
		for (int i = 0; i < 3; i++) {
			int sy = ry + 18 + i * SLIDER_ROW;
			graphics.fill(rx, sy, rx + RGB_TRACK_W, sy + SLIDER_H, 0xFF000000);
			int knobX = rx + pickerRgb[i] * RGB_TRACK_W / 255;
			graphics.fill(knobX, sy, knobX + 2, sy + SLIDER_H, 0xFFFFFFFF);
			int labelColor = i == 0 ? 0xFF7777 : i == 1 ? 0x77FF77 : 0x7777FF;
			graphics.drawString(font, ((char) ('R' + i)) + " " + pickerRgb[i], rx + RGB_TRACK_W + 10, sy, labelColor, false);
		}
	}

	private void drawButton(GuiGraphics graphics, int bx, int by, int w, int h, String label, boolean hovered, boolean active) {
		AdvancedModularMachineScreen.drawButton(graphics, bx, by, w, h, active, hovered ? bx + 1 : Integer.MIN_VALUE, hovered ? by + 1 : Integer.MIN_VALUE);
		int color = active ? 0x55FF55 : 0xD6D6D6;
		graphics.drawString(font, label, bx + (w - font.width(label)) / 2, by + (h - 9) / 2, color, false);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		renderConfirmPopup(graphics, mouseX, mouseY);
		renderNotice(graphics, mouseX, mouseY);
	}

	private void showNotice(String text) {
		notice = text;
	}

	private void renderNotice(GuiGraphics graphics, int mouseX, int mouseY) {
		if (notice == null) return;
		int x = leftPos;
		int y = topPos;
		graphics.pose().pushPose();
		graphics.pose().translate(0, 0, 400);
		graphics.fill(x + CONF_X, y + CONF_Y, x + CONF_X + CONF_W, y + CONF_Y + CONF_H, 0xF0101010);
		graphics.fill(x + CONF_X + 1, y + CONF_Y + 1, x + CONF_X + CONF_W - 1, y + CONF_Y + CONF_H - 1, 0xFF1E1E1E);
		graphics.drawCenteredString(font, notice, x + CONF_X + CONF_W / 2, y + CONF_Y + 12, 0xFFFFFF);
		graphics.drawCenteredString(font, "The old pixel must finish first", x + CONF_X + CONF_W / 2, y + CONF_Y + 26, 0xA0A0A0);
		drawConfirmButton(graphics, x + CONF_YES_X + (CONF_NO_X - CONF_YES_X) / 2,
				y + CONF_BTN_Y, CONF_BTN_W, CONF_BTN_H, "OK", mouseX, mouseY);
		graphics.pose().popPose();
	}

	private void renderConfirmPopup(GuiGraphics graphics, int mouseX, int mouseY) {
		if (pendingPixel == null) return;
		int x = leftPos;
		int y = topPos;
		graphics.pose().pushPose();
		graphics.pose().translate(0, 0, 400); // draw in front of the 3D cube
		graphics.fill(x + CONF_X, y + CONF_Y, x + CONF_X + CONF_W, y + CONF_Y + CONF_H, 0xF0101010);
		graphics.fill(x + CONF_X + 1, y + CONF_Y + 1, x + CONF_X + CONF_W - 1, y + CONF_Y + CONF_H - 1, 0xFF1E1E1E);
		graphics.drawCenteredString(font, "Select for " + pendingLabel + "?", x + CONF_X + CONF_W / 2, y + CONF_Y + 10, 0xFFFFFF);
		graphics.drawCenteredString(font, "Face " + pendingPixel[0] + " pixel " + pendingPixel[1], x + CONF_X + CONF_W / 2, y + CONF_Y + 22, 0xA0A0A0);
		drawConfirmButton(graphics, x + CONF_YES_X, y + CONF_BTN_Y, CONF_BTN_W, CONF_BTN_H, "Yes", mouseX, mouseY);
		drawConfirmButton(graphics, x + CONF_NO_X, y + CONF_BTN_Y, CONF_BTN_W, CONF_BTN_H, "No", mouseX, mouseY);
		graphics.pose().popPose();
	}

	private void drawConfirmButton(GuiGraphics graphics, int bx, int by, int w, int h, String label, int mouseX, int mouseY) {
		boolean hovered = AdvancedModularMachineScreen.inRect(mouseX, mouseY, bx, by, w, h);
		AdvancedModularMachineScreen.drawButton(graphics, bx, by, w, h, false, hovered ? bx + 1 : Integer.MIN_VALUE, hovered ? by + 1 : Integer.MIN_VALUE);
		int color = hovered ? 0xFFFFFF : 0xD6D6D6;
		graphics.drawString(font, label, bx + (w - font.width(label)) / 2, by + (h - 9) / 2, color, false);
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
	}

	@Override
	protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
		if (pendingPixel != null || notice != null) return;
		super.renderTooltip(graphics, mouseX, mouseY);
		int x = leftPos;
		int y = topPos;
		if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + BTN_X, y + BTN_Y, BTN_W, BTN_H)) {
			graphics.renderTooltip(font, Component.literal("Show the 3D sun with frames/sails above the terminal"), mouseX, mouseY);
		}
		if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
				x + ACCESS_BTN_X, y + ACCESS_BTN_Y, ACCESS_BTN_W, ACCESS_BTN_H)) {
			graphics.renderTooltip(font, Component.literal("Owner only / public access (owner can toggle)"), mouseX, mouseY);
		}
		int[] hover = cubeWidget.hoveredCell(mouseX, mouseY, x + CUBE_CENTER_X, y + CUBE_CENTER_Y, CUBE_RADIUS);
		if (hover != null) {
			int face = hover[0], pixelIndex = hover[1];
			SpherePixel pixel = DysonSphereClientCache.pixel(face, pixelIndex);
			int gridSize = DysonSphereClientCache.gridSize();
			String ownerName = DysonSphereClientCache.nameOf(pixel.owner);
			java.util.List<Component> lines = new java.util.ArrayList<>();
			lines.add(Component.literal("Face " + face + " (" + (pixelIndex % gridSize) + "," + (pixelIndex / gridSize) + ")"));
			lines.add(Component.literal(pixel.sailCount + " / " + DysonConfig.sailsPerPixel() + " sails").withStyle(s -> s.withColor(0x88DDFF)));
			lines.add(Component.literal(pixel.frameCount + " / " + DysonConfig.framesPerPixel() + " frames").withStyle(s -> s.withColor(0x55FFFF)));
			lines.add(Component.literal(pixel.laserCount + " / " + SpherePixel.LASERS_PER_PIXEL + " lasers").withStyle(s -> s.withColor(0xFFB347)));
			lines.add(Component.literal(pixel.owner == null ? "Unowned" : ("Owner: " + (ownerName != null ? ownerName : "unknown"))));
			if (moveSource == null) lines.add(Component.literal("Right-click completed pixel to move"));
			else lines.add(Component.literal("Left-click reachable empty pixel to place"));
			graphics.renderTooltip(font, lines.stream().map(Component::getVisualOrderText).toList(), mouseX, mouseY);
		}
	}

	private int pickerValueAt(double mouseX, int trackLeft, int trackW) {
		float frac = (float) (mouseX - trackLeft) / trackW;
		return Mth.clamp(Math.round(frac * 255f), 0, 255);
	}

	private void applyPickerPreview() {
		if (minecraft == null || minecraft.player == null) return;
		DysonSphereClientCache.setColor(minecraft.player.getUUID(), (pickerRgb[0] << 16) | (pickerRgb[1] << 8) | pickerRgb[2]);
	}

	private void commitPicker() {
		int c = (pickerRgb[0] << 16) | (pickerRgb[1] << 8) | pickerRgb[2];
		if (minecraft != null && minecraft.player != null) DysonSphereClientCache.setColor(minecraft.player.getUUID(), c);
		PacketDistributor.sendToServer(new UpdatePlayerColorPacket(c));
	}

	private void trySetMoveSource(int face, int pixelIndex) {
		SpherePixel pixel = DysonSphereClientCache.pixel(face, pixelIndex);
		if (minecraft == null || minecraft.player == null) { moveSource = null; return; }
		boolean mine = minecraft.player.getUUID().equals(pixel.owner);
		int sailsPerPixel = DysonConfig.sailsPerPixel();
		int framesPerPixel = DysonConfig.framesPerPixel();
		boolean sailsFull = pixel.sailCount >= sailsPerPixel;
		boolean framesComplete = pixel.isComplete(sailsPerPixel, framesPerPixel);
		boolean framesEmpty = pixel.frameCount <= 0 && !pixel.dysonComplete;
		boolean lasersFull = pixel.isLaserComplete();
		boolean lasersEmpty = pixel.laserCount <= 0;
		boolean frameInProgress = pixel.frameCount > 0 && !framesComplete;
		boolean laserInProgress = pixel.laserCount > 0 && !lasersFull;
		boolean sailState = sailsFull && framesEmpty && lasersEmpty;
		boolean frameState = sailsFull && framesComplete && (lasersEmpty || lasersFull);
		if (DysonSphereClientCache.isBeingMoved(face, pixelIndex)) {
			showNotice("Pixel already in motion");
			moveSource = null;
			return;
		}
		if (mine && !frameInProgress && !laserInProgress && (sailState || frameState)) {
			moveSource = new int[]{face, pixelIndex};
		} else {
			moveSource = null;
		}
	}

	private void tryMoveTo(int face, int pixelIndex) {
		if (moveSource == null) return;
		int[] src = moveSource;
		moveSource = null;
		if (src[0] == face && src[1] == pixelIndex) return;
		if (!DysonSphereClientCache.moves().isEmpty()
				|| DysonSphereClientCache.isBeingMoved(src[0], src[1])
				|| DysonSphereClientCache.isBeingMoved(face, pixelIndex)) {
			showNotice("Pixel already in motion");
			return;
		}
		java.util.Set<Integer> reachable = DysonSphereClientCache.reachableMoveTargets(src[0], src[1]);
		int grid = DysonSphereClientCache.gridSize();
		int id = face * grid * grid + pixelIndex;
		if (reachable.contains(id)) {
			PacketDistributor.sendToServer(new StartSailMovePacket(menu.blockEntity.getBlockPos(),
					src[0], src[1], face, pixelIndex));
		}
	}

	/** Decide which target kind a clicked pixel is eligible for. */
	private void askSelect(int face, int pixelIndex) {
		if (DysonSphereClientCache.isBeingMoved(face, pixelIndex)) {
			showNotice("Pixel already in motion");
			return;
		}
		SpherePixel pixel = DysonSphereClientCache.pixel(face, pixelIndex);
		int sailsMax = DysonConfig.sailsPerPixel();
		int framesMax = DysonConfig.framesPerPixel();
		boolean mine = minecraft != null && minecraft.player != null
				&& minecraft.player.getUUID().equals(pixel.owner);
		boolean empty = pixel.owner == null || pixel.sailCount <= 0;

		int kind;
		String label;
		if (empty || (mine && pixel.sailCount < sailsMax)) {
			kind = 0;
			label = "SAILS";
		} else if (mine && pixel.sailCount >= sailsMax && pixel.frameCount < framesMax) {
			kind = 1;
			label = "FRAMES";
		} else if (mine && pixel.sailCount >= sailsMax && pixel.frameCount >= framesMax) {
			kind = 2;
			label = "LASER";
		} else {
			return; // someone else's pixel / not eligible
		}

		if (hasUnfinishedTarget(kind)) {
			showNotice("Finish your old " + label + " pixel first");
			return;
		}
		pendingPixel = new int[]{face, pixelIndex};
		pendingLabel = label;
		pendingKind = kind;
	}

	/** One target per kind: an unfinished one blocks a new selection until it is completed. */
	private boolean hasUnfinishedTarget(int kind) {
		DysonTerminalBlockEntity be = menu.blockEntity;
		int tf;
		int tp;
		if (kind == 0) { tf = be.sailTargetFace; tp = be.sailTargetPixel; }
		else if (kind == 1) { tf = be.frameTargetFace; tp = be.frameTargetPixel; }
		else { tf = be.laserTargetFace; tp = be.laserTargetPixel; }
		if (tf < 0 || tp < 0) return false;
		SpherePixel current = DysonSphereClientCache.pixel(tf, tp);
		if (current == null) return false;
		return switch (kind) {
			case 0 -> current.sailCount < DysonConfig.sailsPerPixel();
			case 1 -> current.frameCount < DysonConfig.framesPerPixel();
			default -> !current.isLaserComplete();
		};
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (notice != null) {
			if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
					leftPos + CONF_YES_X + (CONF_NO_X - CONF_YES_X) / 2, topPos + CONF_BTN_Y,
					CONF_BTN_W, CONF_BTN_H)) {
				notice = null;
			}
			return true;
		}
		if (pendingPixel != null) {
			if (button == 0) {
				int x = leftPos;
				int y = topPos;
				if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + CONF_YES_X, y + CONF_BTN_Y, CONF_BTN_W, CONF_BTN_H)) {
					confirmSelection(true);
					return true;
				}
				if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + CONF_NO_X, y + CONF_BTN_Y, CONF_BTN_W, CONF_BTN_H)) {
					confirmSelection(false);
					return true;
				}
			}
			confirmSelection(false);
			return true;
		}
		int x = leftPos;
		int y = topPos;
		if (button == 0) {
			ensureRgb();
			int trackLeft = x + RGB_X;
			for (int i = 0; i < 3; i++) {
				int sy = y + RGB_Y + 18 + i * SLIDER_ROW;
				if (mouseY >= sy && mouseY < sy + SLIDER_H && mouseX >= trackLeft && mouseX < trackLeft + RGB_TRACK_W) {
					pickerChannel = i;
					pickerRgb[i] = pickerValueAt(mouseX, trackLeft, RGB_TRACK_W);
					applyPickerPreview();
					return true;
				}
			}
			if (AdvancedModularMachineScreen.inRect(mouseX, mouseY, x + BTN_X, y + BTN_Y, BTN_W, BTN_H)) {
				PacketDistributor.sendToServer(new ToggleTerminalHologramPacket(menu.blockEntity.getBlockPos()));
				return true;
			}
			if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
					x + ACCESS_BTN_X, y + ACCESS_BTN_Y, ACCESS_BTN_W, ACCESS_BTN_H)) {
				PacketDistributor.sendToServer(new ToggleTerminalAccessPacket(menu.blockEntity.getBlockPos()));
				return true;
			}
		}
		int cx = leftPos + CUBE_CENTER_X;
		int cy = topPos + CUBE_CENTER_Y;
		if (button == 1) {
			int[] hit = cubeWidget.hoveredCell(mouseX, mouseY, cx, cy, CUBE_RADIUS);
			if (hit != null) {
				if (moveSource != null && moveSource[0] == hit[0] && moveSource[1] == hit[1]) moveSource = null;
				else trySetMoveSource(hit[0], hit[1]);
				return true;
			}
			moveSource = null;
		}
		if (cubeWidget.mouseClicked(mouseX, mouseY, button, cx, cy, CUBE_RADIUS)) return true;
		if (button == 0 && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
			beginTitleBarDrag(mouseX, mouseY);
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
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
		if (pendingPixel != null || notice != null) {
			endTitleBarDrag();
			return super.mouseReleased(mouseX, mouseY, button);
		}
		boolean handled = cubeWidget.mouseReleased(mouseX, mouseY, leftPos + CUBE_CENTER_X, topPos + CUBE_CENTER_Y, CUBE_RADIUS,
				(face, pixel) -> {
					if (moveSource != null) tryMoveTo(face, pixel);
					else askSelect(face, pixel);
				});
		endTitleBarDrag();
		return handled || super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
		if (pickerChannel >= 0) {
			ensureRgb();
			pickerRgb[pickerChannel] = pickerValueAt(mouseX, leftPos + RGB_X, RGB_TRACK_W);
			applyPickerPreview();
			return true;
		}
		if (pendingPixel == null && notice == null && cubeWidget.mouseDragged(dx, dy, leftPos + CUBE_CENTER_X, topPos + CUBE_CENTER_Y, CUBE_RADIUS)) return true;
		return super.mouseDragged(mouseX, mouseY, button, dx, dy);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (notice == null && pendingPixel == null && cubeWidget.isOver(mouseX, mouseY, leftPos + CUBE_CENTER_X, topPos + CUBE_CENTER_Y, CUBE_RADIUS)) {
			if (cubeWidget.mouseScrolled(verticalAmount)) return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}
}
