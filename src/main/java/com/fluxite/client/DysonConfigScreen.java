package com.fluxite.client;

import com.fluxite.config.DysonConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Editable Dyson-sphere options, opened from the mods list's Config button. */

public final class DysonConfigScreen extends Screen {

	private static final int LIST_WIDTH = 310;
	private static final int ITEM_HEIGHT = 52;

	private final Screen parent;
	private OptionsList list;

	public DysonConfigScreen(Screen parent) {
		super(Component.literal("Fluxite - Dyson Sphere Options"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.list = new OptionsList(this.minecraft, this.width, this.height - 64, 32, ITEM_HEIGHT);
		this.addRenderableWidget(this.list);

		for (int i = 0; i < LABELS.length; i++) {
			this.list.addEntry(new ConfigEntry(i));
		}

		int buttonX = (this.width - 200) / 2;
		int buttonY = this.height - 28;

		this.addRenderableWidget(Button.builder(Component.literal("Save and Close"), b -> save())
				.bounds(buttonX - 52, buttonY, 100, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose())
				.bounds(buttonX + 52, buttonY, 100, 20).build());
	}

	private String initialValue(int i) {
		switch (i) {
			case 0: return String.valueOf(DysonConfig.gridSize());
			case 1: return String.valueOf(DysonConfig.sailsPerPixel());
			case 2: return String.valueOf(DysonConfig.capacityPerSail());
			case 3: return String.valueOf(DysonConfig.generationPerSailPerTick());
			case 4: return String.valueOf(DysonConfig.moveMaxDots());
			case 5: return String.valueOf(DysonConfig.moveSailsPerDot());
			case 6: return String.valueOf(DysonConfig.moveDurationTicks());
			default: return String.valueOf(DysonConfig.framesPerPixel());
		}
	}

	private void save() {
		for (int i = 0; i < this.list.children().size(); i++) {
			ConfigEntry entry = this.list.children().get(i);
			entry.applyValue(i);
		}

		DysonConfig.GRID_SIZE.clearCache();
		DysonConfig.SAILS_PER_PIXEL.clearCache();
		DysonConfig.CAPACITY_PER_SAIL.clearCache();
		DysonConfig.GENERATION_PER_SAIL.clearCache();
		DysonConfig.FRAMES_PER_PIXEL.clearCache();
		DysonConfig.MOVE_DOTS_MAX.clearCache();
		DysonConfig.MOVE_SAILS_PER_DOT.clearCache();
		DysonConfig.MOVE_DURATION_TICKS.clearCache();
		DysonConfig.SPEC.save();
		onClose();
	}

	private int parseInt(String val, int fallback, int min, int max) {
		try {
			return Mth.clamp(Integer.parseInt(val.trim()), min, max);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private long parseLong(String val, long fallback, long min, long max) {
		try {
			return Mth.clamp(Long.parseLong(val.trim()), min, max);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, 0xFF10141C);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	private class OptionsList extends net.minecraft.client.gui.components.ContainerObjectSelectionList<ConfigEntry> {
		public OptionsList(net.minecraft.client.Minecraft mc, int width, int height, int y0, int itemHeight) {
			super(mc, width, height, y0, itemHeight);
		}

		@Override
		public int getRowWidth() {
			return LIST_WIDTH;
		}

		@Override
		protected int getScrollbarPosition() {
			return (this.width + LIST_WIDTH) / 2 + 10;
		}

		@Override
		public int addEntry(ConfigEntry entry) {
			return super.addEntry(entry);
		}
	}

	private class ConfigEntry extends net.minecraft.client.gui.components.ContainerObjectSelectionList.Entry<ConfigEntry> {
		private final int index;
		private final EditBox editBox;

		public ConfigEntry(int index) {
			this.index = index;
			this.editBox = new EditBox(DysonConfigScreen.this.font, 0, 0, 80, 16, Component.literal(LABELS[index]));
			this.editBox.setValue(initialValue(index));
			this.editBox.setMaxLength(24);
		}

		public void applyValue(int i) {
			String text = editBox.getValue();
			switch (i) {
				case 0: DysonConfig.GRID_SIZE.set(parseInt(text, DysonConfig.gridSize(), DysonConfig.MIN_GRID_SIZE, DysonConfig.MAX_GRID_SIZE)); break;
				case 1: DysonConfig.SAILS_PER_PIXEL.set(parseInt(text, DysonConfig.sailsPerPixel(), DysonConfig.MIN_SAILS_PER_PIXEL, DysonConfig.MAX_SAILS_PER_PIXEL)); break;
				case 2: DysonConfig.CAPACITY_PER_SAIL.set(parseLong(text, DysonConfig.capacityPerSail(), DysonConfig.MIN_CAPACITY_PER_SAIL, DysonConfig.MAX_CAPACITY_PER_SAIL)); break;
				case 3: DysonConfig.GENERATION_PER_SAIL.set(parseLong(text, DysonConfig.generationPerSailPerTick(), DysonConfig.MIN_GENERATION_PER_SAIL, DysonConfig.MAX_GENERATION_PER_SAIL)); break;
				case 4: DysonConfig.MOVE_DOTS_MAX.set(parseInt(text, DysonConfig.moveMaxDots(), DysonConfig.MIN_MOVE_DOTS, DysonConfig.MAX_MOVE_DOTS)); break;
				case 5: DysonConfig.MOVE_SAILS_PER_DOT.set(parseLong(text, DysonConfig.moveSailsPerDot(), DysonConfig.MIN_MOVE_SAILS_PER_DOT, DysonConfig.MAX_MOVE_SAILS_PER_DOT)); break;
				case 6: DysonConfig.MOVE_DURATION_TICKS.set(parseInt(text, DysonConfig.moveDurationTicks(), DysonConfig.MIN_MOVE_DURATION_TICKS, DysonConfig.MAX_MOVE_DURATION_TICKS)); break;
				case 7: DysonConfig.FRAMES_PER_PIXEL.set(parseInt(text, DysonConfig.framesPerPixel(), DysonConfig.MIN_FRAMES_PER_PIXEL, DysonConfig.MAX_FRAMES_PER_PIXEL)); break;
			}
		}

		@Override
		public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovering, float partialTick) {
			g.drawString(DysonConfigScreen.this.font, LABELS[this.index], left, top, 0xFFFFFF, false);
			
			editBox.setX(left + width - 85);
			editBox.setY(top);
			editBox.render(g, mouseX, mouseY, partialTick);

			int descWidth = width - 90;
			var splitDesc = DysonConfigScreen.this.font.split(Component.literal(DESCRIPTIONS[this.index]), descWidth);
			int descY = top + 14;
			for (var line : splitDesc) {
				g.drawString(DysonConfigScreen.this.font, line, left, descY, 0x808080, false);
				descY += 10;
			}
		}

		@Override
		public java.util.List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children() {
			return java.util.Collections.singletonList(editBox);
		}

		@Override
		public java.util.List<? extends net.minecraft.client.gui.narration.NarratableEntry> narratables() {
			return java.util.Collections.singletonList(editBox);
		}
	}

	private static final String[] DESCRIPTIONS = {
			"Sun cube resolution, 4-32. Larger = a bigger project to complete. Only affects new worlds.",
			"Railgun shots needed to complete one pixel, 1-1,000,000.",
			"Energy each sail adds to your network pool. Applies immediately.",
			"Energy the network gains each tick per sail. Applies immediately.",
			"Dots per sail-move wave, 1-512. Waves repeat until the pixel is fully moved.",
			"Sails carried by each dot during a sail move, 1-1,000,000.",
			"Game ticks one move wave takes to fly out, orbit and land.",
			"Dysonframes to finish-fill a pixel after its sails reach 100%, 1-1,000,000. Full frames tint the pixel with the dyson texture and double its power output/storage; partial fills boost by the fill fraction."
	};

	private static final String[] LABELS = {
			"Grid size",
			"Sails per pixel",
			"FE storage per sail",
			"FE per tick per sail",
			"Max move dots",
			"Sails per move dot",
			"Move wave duration",
			"Frames per pixel"
	};
}