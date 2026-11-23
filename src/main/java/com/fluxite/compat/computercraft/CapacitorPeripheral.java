package com.fluxite.compat.computercraft;

import com.fluxite.block.BaseCapacitorBlockEntity;
import com.fluxite.block.ReceiverBlockEntity;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.ObjectLuaTable;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;

/** CC:Tweaked peripheral for any capacitor (base/infused/synaptic). Exposes the same
 *  structure and Dyson-network info as the receiver it is chained to, so a computer
 *  attached to a capacitor can read the collector it belongs to. Read-only. */
public class CapacitorPeripheral implements IPeripheral {

    private final BaseCapacitorBlockEntity capacitor;

    public CapacitorPeripheral(BaseCapacitorBlockEntity capacitor) {
        this.capacitor = capacitor;
    }

    @Override
    public final String getType() {
        return "fluxite:capacitor";
    }

    @Override
    public final Object getTarget() {
        return capacitor;
    }

    @Override
    public final boolean equals(IPeripheral other) {
        return other instanceof CapacitorPeripheral p && p.capacitor == capacitor;
    }

    @Override
    public final int hashCode() {
        return System.identityHashCode(capacitor);
    }

    private ReceiverBlockEntity receiver() {
        return capacitor.getConnectedReceiver();
    }

    private ServerLevel serverLevel() {
        return capacitor.getLevel() instanceof ServerLevel sl ? sl : null;
    }

    /** True when this capacitor is chained to a receiver structure. */
    @LuaFunction(mainThread = true)
    public final boolean isConnected() {
        return receiver() != null;
    }

    /** The owner's network: stored, capacity, generation, full frames and loose sails. */
    @LuaFunction(mainThread = true)
    public final Object getNetworkInfo() {
        ReceiverBlockEntity r = receiver();
        if (r == null) return null;
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("owner", ownerName(r));
        t.put("stored", r.networkStoredEnergy);
        t.put("capacity", r.networkCapacity);
        t.put("generation", r.networkGenerationPerTick);
        t.put("sails", r.networkTotalSails);
        t.put("completedFrames", r.networkCompletedFrames);
        t.put("looseSails", r.networkSailsWithoutFrames);
        return new ObjectLuaTable(t);
    }

    /** This collector structure: banked energy, capacity, transfer rate and its build. */
    @LuaFunction(mainThread = true)
    public final Object getStructure() {
        ReceiverBlockEntity r = receiver();
        if (r == null) return null;
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("storedEnergy", r.storedEnergy);
        t.put("capacity", r.structureCapacity);
        t.put("transferRate", r.transferRatePerTick);
        t.put("output", r.lastOutputPerTick);
        t.put("chargedPerTick", r.lastChargedPerTick);
        t.put("completedRings", r.completedRingCount);
        t.put("capacitors", r.linkedCapacitorCount);
        t.put("infusedCapacitors", r.linkedInfusedCapacitorCount);
        t.put("synapticCapacitors", r.linkedSynapticCapacitorCount);
        t.put("transformers", r.transformerCount);
        return new ObjectLuaTable(t);
    }

    /** Ownership, main-receiver flag, charging state and the charging window. */
    @LuaFunction(mainThread = true)
    public final Object getState() {
        ReceiverBlockEntity r = receiver();
        if (r == null) {
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("connected", false);
            return new ObjectLuaTable(t);
        }
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("connected", true);
        t.put("owner", ownerName(r));
        t.put("isMainReceiver", r.isMainReceiver);
        t.put("charging", r.charging);
        t.put("validLocation", r.isValidLocation());
        t.put("beamColor", r.beamColor);
        t.put("usePlayerColour", r.usePlayerColour);
        ServerLevel level = serverLevel();
        if (level != null) {
            long dayTime = level.getDayTime();
            t.put("ticksUntilWindow", r.ticksUntilChargingWindow(dayTime));
            t.put("windowRemaining", r.chargingWindowRemaining(dayTime));
        }
        return new ObjectLuaTable(t);
    }

    private String ownerName(ReceiverBlockEntity r) {
        if (r.owner == null) return null;
        ServerLevel level = serverLevel();
        if (level == null) return r.owner.toString();
        var profile = level.getServer().getProfileCache().get(r.owner).orElse(null);
        return profile == null ? r.owner.toString() : profile.getName();
    }
}