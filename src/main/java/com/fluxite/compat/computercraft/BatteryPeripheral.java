package com.fluxite.compat.computercraft;

import com.fluxite.block.FluxiteBatteryBlockEntity;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.ObjectLuaTable;
import dan200.computercraft.api.peripheral.IPeripheral;

import java.util.LinkedHashMap;
import java.util.Map;

/** CC:Tweaked peripheral for the fluxite battery. Read-only: the battery's own stored/capacity
 *  plus the totals of the NEUTRAL-face battery cluster it belongs to. Cluster values come from the
 *  block entity's shared cache (refreshed every 10 ticks), so reading them never forces a scan. */
public class BatteryPeripheral implements IPeripheral {

	private final FluxiteBatteryBlockEntity battery;

	public BatteryPeripheral(FluxiteBatteryBlockEntity battery) {
		this.battery = battery;
	}

	@Override
	public final String getType() {
		return "fluxite:battery";
	}

	@Override
	public final Object getTarget() {
		return battery;
	}

	@Override
	public final boolean equals(IPeripheral other) {
		return other instanceof BatteryPeripheral p && p.battery == battery;
	}

	@Override
	public final int hashCode() {
		return System.identityHashCode(battery);
	}

	/** This block only: stored, capacity, fill fraction, face transfer rate and last tick's flow. */
	@LuaFunction(mainThread = true)
	public final Object getEnergy() {
		long stored = battery.getEnergyStoredLong();
		long capacity = battery.getMaxEnergyStoredLong();
		Map<String, Object> t = new LinkedHashMap<>();
		t.put("stored", stored);
		t.put("capacity", capacity);
		t.put("fill", fraction(stored, capacity));
		t.put("transferRate", battery.getTransferRatePerTick());
		t.put("flow", battery.getLastTickFlow());
		return new ObjectLuaTable(t);
	}

	/** Every battery linked through NEUTRAL faces: combined stored/capacity and the member count. */
	@LuaFunction(mainThread = true)
	public final Object getNetwork() {
		long[] cluster = battery.getClusterEnergyStats();
		Map<String, Object> t = new LinkedHashMap<>();
		t.put("stored", cluster[0]);
		t.put("capacity", cluster[1]);
		t.put("fill", fraction(cluster[0], cluster[1]));
		t.put("batteries", battery.getClusterSize());
		return new ObjectLuaTable(t);
	}

	private static double fraction(long stored, long capacity) {
		return capacity <= 0 ? 0.0 : (double) stored / (double) capacity;
	}
}
