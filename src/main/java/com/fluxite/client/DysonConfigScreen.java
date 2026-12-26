package com.fluxite.client;

import com.fluxite.config.DysonConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Editable Dyson-sphere options, opened from the mods list's Config button.
 *
 *  <p>Deliberately terse. One short line per option, truncated to a single line rather than wrapped,
 *  because a settings screen that scrolls paragraphs is one nobody reads. The full explanation of any
 *  option belongs in the config file, which is where someone who wants it will look. */

public final class DysonConfigScreen extends Screen {

	private static final int LIST_WIDTH = 320;
	/** Tall enough for a heading row on a section's first entry, otherwise label + one line. */
	private static final int ITEM_HEIGHT = 40;
	private static final int SECTION_HEIGHT = 40;
	/** Wide enough for the largest realistic value. The old 80 clipped long numbers and the text
	 *  scrolled sideways inside the box, which reads as broken rather than as a value. */
	private static final int VALUE_WIDTH = 118;
	private static final int VALUE_HEIGHT = 18;

	private final Screen parent;
	private OptionsList list;

	public DysonConfigScreen(Screen parent) {
		super(Component.literal("Fluxite"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		// Save/Cancel are built FIRST, before any option row. A failure partway through the rows
		// used to abort init() with the screen left having no way out of it but ESC - which silently
		// discards every change. Putting the buttons up front means a broken row can never take them
		// with it, and the rows are individually guarded below for the same reason.
		int buttonX = (this.width - 200) / 2;
		int buttonY = this.height - 28;
		this.addRenderableWidget(Button.builder(Component.literal("Save"), b -> save())
				.bounds(buttonX - 52, buttonY, 100, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose())
				.bounds(buttonX + 52, buttonY, 100, 20).build());

		this.list = new OptionsList(this.minecraft, this.width, this.height - 64, 28, ITEM_HEIGHT);
		this.addRenderableWidget(this.list);

		for (int i = 0; i < LABELS.length; i++) {
			try {
				this.list.addEntry(new ConfigEntry(i));
			} catch (RuntimeException e) {
				// One malformed option must not cost the player the whole screen, and with it every
				// other option they came here to change.
				com.mojang.logging.LogUtils.getLogger().warn(
						"Fluxite: Dyson option '{}' failed to build, skipping it", LABELS[i], e);
			}
		}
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
			case 7: return String.valueOf(DysonConfig.framesPerPixel());
			case 8: return String.valueOf(DysonConfig.laserDamage());
			case 9: return String.valueOf(DysonConfig.laserDestruction());
			case 10: return String.valueOf(DysonConfig.laserBreaksBlockEntities());
			case 11: return String.valueOf(DysonConfig.laserBreakRadiusBonus());
			case 12: return String.valueOf(DysonConfig.laserBreakBlocksPerTick());
			case 13: return String.valueOf(DysonConfig.laserBreakMaxDepth());
			case 14: return String.valueOf(DysonConfig.laserBreakTicksPerHardness());
			case 15: return String.valueOf(DysonConfig.laserMaxHardness());
			case 17: return String.valueOf(DysonConfig.constructHealth());
			default: return String.valueOf(DysonConfig.useCrystallizedResidue());
		}
	}

	private boolean initialToggle(int i) {
		switch (i) {
			case 8: return DysonConfig.laserDamage();
			case 9: return DysonConfig.laserDestruction();
			case 10: return DysonConfig.laserBreaksBlockEntities();
			default: return DysonConfig.useCrystallizedResidue();
		}
	}

	/** Writes every control back to its config key, then persists.
	 *
	 *  <p>Caches are dropped <em>before</em> the values are written. The spec caches each key's
	 *  current value, and clearing them afterwards risks discarding what was just set if the cache
	 *  is what a later read consults - which presents as "I pressed Save and nothing changed".
	 *  Clearing first means the only thing that can be read afterwards is what this method wrote. */
	private void save() {
		DysonConfig.GRID_SIZE.clearCache();
		DysonConfig.SAILS_PER_PIXEL.clearCache();
		DysonConfig.CAPACITY_PER_SAIL.clearCache();
		DysonConfig.GENERATION_PER_SAIL.clearCache();
		DysonConfig.FRAMES_PER_PIXEL.clearCache();
		DysonConfig.MOVE_DOTS_MAX.clearCache();
		DysonConfig.MOVE_SAILS_PER_DOT.clearCache();
		DysonConfig.MOVE_DURATION_TICKS.clearCache();
		DysonConfig.LASER_DAMAGE.clearCache();
		DysonConfig.LASER_DESTRUCTION.clearCache();
		DysonConfig.LASER_BREAKS_BLOCK_ENTITIES.clearCache();
		DysonConfig.LASER_BREAK_RADIUS_BONUS.clearCache();
		DysonConfig.LASER_BREAK_BLOCKS_PER_TICK.clearCache();
		DysonConfig.LASER_BREAK_MAX_DEPTH.clearCache();
		DysonConfig.LASER_BREAK_TICKS_PER_HARDNESS.clearCache();
		DysonConfig.LASER_MAX_HARDNESS.clearCache();
		DysonConfig.USE_CRYSTALLIZED_RESIDUE.clearCache();
		DysonConfig.CONSTRUCT_HEALTH.clearCache();

		for (int i = 0; i < this.list.children().size(); i++) {
			this.list.children().get(i).applyValue();
		}

		// Every option is read back and compared against what the screen is showing, so a save that
		// did not take is reported by name instead of being indistinguishable from a control that
		// does not work. Without this the only way to find out was to open the toml by hand.
		DysonConfig.SPEC.save();
		java.util.List<String> drifted = new java.util.ArrayList<>();
		for (int i = 0; i < this.list.children().size(); i++) {
			ConfigEntry entry = this.list.children().get(i);
			if (!entry.matchesConfig()) drifted.add(LABELS[i]);
		}
		if (!drifted.isEmpty()) {
			com.mojang.logging.LogUtils.getLogger().warn(
					"Fluxite: these Dyson options did not persist: {}", String.join(", ", drifted));
		}
		onClose();
	}

	private int parseInt(String val, int fallback, int min, int max) {
		try {
			return Mth.clamp(Integer.parseInt(val.trim()), min, max);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private double parseDouble(String val, double fallback, double min, double max) {
		try {
			return Mth.clamp(Double.parseDouble(val.trim()), min, max);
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
		super.render(graphics, mouseX, mouseY, partialTick);
		drawPlainCentered(graphics, this.title, this.width / 2, 10, 0xFFFFFF);
		drawPlainCentered(graphics, Component.literal("Boss music: \"Blood Ascendant\" by DavidJBarrios (Pixabay)"),
				this.width / 2, 19, 0x808080);
		// ESC closes without saving, same as Cancel. Said plainly so nobody closes the screen with it
		// expecting their changes to stick and then wonders why nothing took effect.
		drawPlainCentered(graphics, Component.literal("Esc cancels"),
				this.width / 2, this.height - 40, 0x606060);
	}

	/** Centres text without a drop shadow.
	 *
	 *  <p>{@code GuiGraphics#drawCenteredString} routes to the five-argument {@code drawString},
	 *  which turns the shadow on. Every row on this screen draws its text with the shadow explicitly
	 *  off, so the title was the one string with a blurred-looking 1px ghost behind it - which read as
	 *  a background-blur artefact rather than as a drop shadow. Centres by hand to match the rows. */
	private void drawPlainCentered(GuiGraphics graphics, Component text, int centreX, int y, int color) {
		graphics.drawString(this.font, text, centreX - this.font.width(text) / 2, y, color, false);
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
		/** Only built for entries marked in {@link #TOGGLES}; null otherwise, so numeric rows keep
		 *  exactly the control and layout they always had. */
		private final CycleButton<Boolean> toggle;
		/** True for the first entry of a section, which gets a heading and drops its label lower. */
		private final boolean startsSection;

		public ConfigEntry(int index) {
			this.index = index;
			this.startsSection = SECTIONS[index] != null
					&& (index == 0 || !SECTIONS[index].equals(SECTIONS[index - 1]));
			if (TOGGLES[index]) {
				// No onChange consumer: onOffBuilder flips its own value, and the result is read back
				// on Save rather than pushed on every click. The empty message is a prefix, so the
				// button still renders its own ON/OFF label.
				this.toggle = CycleButton.onOffBuilder(initialToggle(index))
						.create(0, 0, 54, VALUE_HEIGHT, Component.empty());
				this.editBox = null;
			} else {
				this.editBox = new EditBox(DysonConfigScreen.this.font, 0, 0, VALUE_WIDTH, VALUE_HEIGHT,
						Component.literal(LABELS[index]));
				this.editBox.setValue(initialValue(index));
				this.editBox.setMaxLength(13);
				this.toggle = null;
			}
		}

		/** Writes this entry's control back to its own config key.
		 *
		 *  <p>Uses the entry's own index rather than one handed down by a loop. The list's children
		 *  are not a contract to iterate in insertion order, and if that ever differs each option
		 *  silently writes to its neighbour's key - which reads as "the toggles are stuck on" rather
		 *  than as the indexing fault it is. */
		public void applyValue() {
			int i = this.index;
			if (TOGGLES[i]) {
				boolean on = toggle.getValue();
				switch (i) {
					case 8: DysonConfig.LASER_DAMAGE.set(on); break;
					case 9: DysonConfig.LASER_DESTRUCTION.set(on); break;
					case 16: DysonConfig.USE_CRYSTALLIZED_RESIDUE.set(on); break;
					default: DysonConfig.LASER_BREAKS_BLOCK_ENTITIES.set(on); break;
				}
				return;
			}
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
				case 11: DysonConfig.LASER_BREAK_RADIUS_BONUS.set(parseDouble(text, DysonConfig.laserBreakRadiusBonus(), 0.0D, 16.0D)); break;
				case 12: DysonConfig.LASER_BREAK_BLOCKS_PER_TICK.set(parseInt(text, DysonConfig.laserBreakBlocksPerTick(), 16, 65536)); break;
				case 13: DysonConfig.LASER_BREAK_MAX_DEPTH.set(parseInt(text, DysonConfig.laserBreakMaxDepth(), 0, 320)); break;
				case 14: DysonConfig.LASER_BREAK_TICKS_PER_HARDNESS.set(parseDouble(text, DysonConfig.laserBreakTicksPerHardness(), 0.1D, 100.0D)); break;
				case 17: DysonConfig.CONSTRUCT_HEALTH.set(parseInt(text, DysonConfig.constructHealth(), 16, 1024)); break;
				default: DysonConfig.LASER_MAX_HARDNESS.set(parseDouble(text, DysonConfig.laserMaxHardness(), 0.0D, 100000.0D)); break;
			}
		}

		/** Whether what this control shows equals what its config key now holds. Used after a save
		 *  to report the ones that did not stick, by name. */
		public boolean matchesConfig() {
			int i = this.index;
			if (TOGGLES[i]) {
				boolean on = toggle != null && toggle.getValue();
				switch (i) {
					case 8: return on == DysonConfig.laserDamage();
					case 9: return on == DysonConfig.laserDestruction();
					case 16: return on == DysonConfig.useCrystallizedResidue();
					default: return on == DysonConfig.laserBreaksBlockEntities();
				}
			}
			return editBox.getValue().equals(initialValue(i));
		}

		@Override
		public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovering, float partialTick) {
			var font = DysonConfigScreen.this.font;
			int labelY = top;

			if (startsSection) {
				g.drawString(font, SECTIONS[this.index].toUpperCase(java.util.Locale.ROOT), left, top, 0xFF5FA8D3, false);
				labelY = top + 12;
			}

			g.drawString(font, LABELS[this.index], left, labelY, 0xFFFFFF, false);

			// Truncated, not wrapped. Wrapping turned a couple of options into a paragraph and pushed
			// everything else off the screen; cutting keeps every row exactly one line tall so the
			// list stays scannable.
			int descWidth = width - VALUE_WIDTH - 16;
			g.drawString(font, font.plainSubstrByWidth(DESCRIPTIONS[this.index], descWidth),
					left, labelY + 12, 0x808080, false);

			if (toggle != null) {
				toggle.setX(left + width - VALUE_WIDTH);
				toggle.setY(labelY - 1);
				toggle.render(g, mouseX, mouseY, partialTick);
			} else {
				editBox.setX(left + width - VALUE_WIDTH);
				editBox.setY(labelY - 1);
				editBox.render(g, mouseX, mouseY, partialTick);
			}
		}

		@Override
		public java.util.List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children() {
			return toggle != null ? java.util.Collections.singletonList(toggle)
					: java.util.Collections.singletonList(editBox);
		}

		@Override
		public java.util.List<? extends net.minecraft.client.gui.narration.NarratableEntry> narratables() {
			return toggle != null ? java.util.Collections.singletonList(toggle)
					: java.util.Collections.singletonList(editBox);
		}
	}

	/** Section headings. null where the entry continues the previous section. */
	private static final String[] SECTIONS = {
			"Sphere", null, null, null, null, null, null, null,
			"Orbital laser", null, null, null, null, null, null, null, null,
			"Fluxite Construct"
	};

	/** Which entries are on/off rather than a number, mirroring the index order of {@link #LABELS}. */
	private static final boolean[] TOGGLES = {
			false, false, false, false, false, false, false, false,
			true, true, true,
			false, false, false, false, false, true,
			false
	};

	private static final String[] LABELS = {
			"Grid size",
			"Sails per pixel",
			"FE per sail",
			"FE per tick per sail",
			"Move dots",
			"Sails per dot",
			"Move duration",
			"Frames per pixel",
			"Beam damage",
			"Beam destruction",
			"Break chests",
			"Crater width",
			"Blocks per tick",
			"Max depth",
			"Ticks per hardness",
			"Max hardness",
			"Crystal drops",
			"Max health"
	};

	private static final String[] DESCRIPTIONS = {
			"Sun cube resolution, 4-32",
			"Shots to finish a pixel",
			"Network energy each sail adds",
			"Network energy per tick",
			"Dots per move wave, 1-512",
			"Sails one dot carries",
			"Ticks a move wave takes",
			"Frames to finish-fill a pixel",
			"Server-wide. Hurts entities",
			"Server-wide. Breaks blocks",
			"Allows breaking chests",
			"Extra width past the beam",
			"Carving budget. Lower = less lag",
			"0 = as deep as time allows",
			"4 = 0.2s per hardness",
			"Harder blocks never break",
			"ON = crystal, OFF = item drops",
			"New spawns only, 16-1024"
	};
}