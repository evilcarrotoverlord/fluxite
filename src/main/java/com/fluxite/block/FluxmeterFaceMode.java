package com.fluxite.block;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/** Per-face role of the fluxmeter: no connection, energy in, or energy out. The north face is the
 *  monitor and is never configurable. */
public enum FluxmeterFaceMode {
	DISABLED("disabled"),
	INPUT("input"),
	OUTPUT("output");

	private final String key;

	FluxmeterFaceMode(String key) {
		this.key = key;
	}

	public FluxmeterFaceMode next() {
		return values()[(ordinal() + 1) % values().length];
	}

	public FluxmeterFaceMode previous() {
		return values()[(ordinal() + values().length - 1) % values().length];
	}

	public Component label() {
		return Component.translatable("fluxite.fluxmeter.mode." + key);
	}

	/** True when energy may cross this face in either direction. */
	public boolean isActive() {
		return this != DISABLED;
	}

	/** The monitor face can never carry energy. The actual front is block-state dependent; callers
	 *  that know the block should use {@code FluxmeterBlockEntity#isConfigurable(Direction)}. */
	public static boolean isConfigurable(Direction side) {
		return side != Direction.NORTH;
	}
}
