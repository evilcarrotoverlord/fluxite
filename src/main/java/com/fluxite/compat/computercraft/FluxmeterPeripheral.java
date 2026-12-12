package com.fluxite.compat.computercraft;

import com.fluxite.block.FluxmeterBlockEntity;
import com.fluxite.block.FluxmeterFaceMode;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.ObjectLuaTable;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.core.Direction;

import java.util.LinkedHashMap;
import java.util.Map;

/** CC:Tweaked peripheral for the fluxmeter. Reads the measured throughput and lets a computer
 *  drive the same controls as the GUI: per-face roles plus the optional per-tick cap. */
public class FluxmeterPeripheral implements IPeripheral {

	private final FluxmeterBlockEntity meter;

	public FluxmeterPeripheral(FluxmeterBlockEntity meter) {
		this.meter = meter;
	}

	@Override
	public final String getType() {
		return "fluxite:fluxmeter";
	}

	@Override
	public final Object getTarget() {
		return meter;
	}

	@Override
	public final boolean equals(IPeripheral other) {
		return other instanceof FluxmeterPeripheral p && p.meter == meter;
	}

	@Override
	public final int hashCode() {
		return System.identityHashCode(meter);
	}

	/** Energy that crossed the output faces during the last tick, plus the two monitor lines. */
	@LuaFunction(mainThread = true)
	public final Object getThroughput() {
		long throughput = meter.getThroughput();
		String[] lines = FluxmeterBlockEntity.throughputLines(throughput);
		Map<String, Object> t = new LinkedHashMap<>();
		t.put("throughput", throughput);
		t.put("value", lines[0]);
		t.put("unit", lines[1]);
		return new ObjectLuaTable(t);
	}

	/** Current cap and whether it is enforced. */
	@LuaFunction(mainThread = true)
	public final Object getLimit() {
		Map<String, Object> t = new LinkedHashMap<>();
		t.put("limit", meter.getLimit());
		t.put("enabled", meter.isLimitEnabled());
		return new ObjectLuaTable(t);
	}

	/** Sets the per-tick cap (clamped to the block's maximum). Does not enable it by itself. */
	@LuaFunction(mainThread = true)
	public final void setLimit(double limit) {
		meter.setLimitValue((long) Math.max(0.0, Math.min(FluxmeterBlockEntity.MAX_LIMIT, limit)));
	}

	/** Custom monitor caption under the readout; empty when unset. */
	@LuaFunction(mainThread = true)
	public final String getLabel() {
		return meter.getLabel();
	}

	/** Sets the monitor caption, trimmed and capped at the monitor's limit. */
	@LuaFunction(mainThread = true)
	public final void setLabel(String label) {
		meter.setLabel(label);
	}

	@LuaFunction(mainThread = true)
	public final void setLimitEnabled(boolean enabled) {
		meter.setLimitEnabled(enabled);
	}

	/** Flips the cap on/off; returns the new state. */
	@LuaFunction(mainThread = true)
	public final boolean toggleLimit() {
		meter.toggleLimit();
		return meter.isLimitEnabled();
	}

	/** Every face and its role; the monitor (front) face is reported read-only. */
	@LuaFunction(mainThread = true)
	public final Object getSides() {
		Map<String, Object> t = new LinkedHashMap<>();
		for (Direction direction : Direction.values()) {
			t.put(name(direction), meter.getFaceMode(direction).name().toLowerCase(java.util.Locale.ROOT));
		}
		t.put("front", name(meter.getFront()));
		Map<String, Boolean> cfg = new LinkedHashMap<>();
		for (Direction direction : Direction.values()) {
			cfg.put(name(direction), meter.isConfigurable(direction));
		}
		t.put("configurable", new ObjectLuaTable(cfg));
		return new ObjectLuaTable(t);
	}

	/** Sets one face to "input", "output" or "disabled". Returns false for a bad name or the
	 *  monitor face. */
	@LuaFunction(mainThread = true)
	public final boolean setSide(String side, String mode) {
		Direction direction = direction(side);
		FluxmeterFaceMode faceMode = faceMode(mode);
		if (direction == null || faceMode == null) return false;
		return meter.setFaceMode(direction, faceMode);
	}

	private static String name(Direction direction) {
		return direction.getName();
	}

	private static Direction direction(String name) {
		if (name == null) return null;
		for (Direction direction : Direction.values()) {
			if (direction.getName().equalsIgnoreCase(name)) return direction;
		}
		return null;
	}

	private static FluxmeterFaceMode faceMode(String name) {
		if (name == null) return null;
		for (FluxmeterFaceMode mode : FluxmeterFaceMode.values()) {
			if (mode.name().equalsIgnoreCase(name)) return mode;
		}
		return null;
	}
}
