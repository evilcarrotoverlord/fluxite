package com.fluxite.compat.computercraft;

import com.fluxite.block.ReceiverBlockEntity;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.ObjectLuaTable;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;

/** CC:Tweaked peripheral for the receiver/collector: its own structure stats plus the owner's
 *  Dyson-sphere network totals (capacity, generation, completed frames, loose sails).
 *
 *  <p>Read-only. Values come straight from the block entity, which already refreshes them every
 *  20 ticks (see ReceiverBlockEntity#refreshNetworkStats), so this never triggers a grid scan
 *  outside that cadence. */
public class ReceiverPeripheral implements IPeripheral {

    private final ReceiverBlockEntity receiver;

    public ReceiverPeripheral(ReceiverBlockEntity receiver) {
        this.receiver = receiver;
    }

    @Override
    public final String getType() {
        return "fluxite:collector";
    }

    @Override
    public final Object getTarget() {
        return receiver;
    }

    @Override
    public final boolean equals(IPeripheral other) {
        return other instanceof ReceiverPeripheral p && p.receiver == receiver;
    }

    @Override
    public final int hashCode() {
        return System.identityHashCode(receiver);
    }

    private ServerLevel serverLevel() {
        return receiver.getLevel() instanceof ServerLevel sl ? sl : null;
    }

    /** The owner's network: stored, capacity, generation, full frames and loose sails. */
    @LuaFunction(mainThread = true)
    public final Object getNetworkInfo() {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("owner", ownerName());
        t.put("stored", receiver.networkStoredEnergy);
        t.put("capacity", receiver.networkCapacity);
        t.put("generation", receiver.networkGenerationPerTick);
        t.put("sails", receiver.networkTotalSails);
        t.put("completedFrames", receiver.networkCompletedFrames);
        t.put("looseSails", receiver.networkSailsWithoutFrames);
        return new ObjectLuaTable(t);
    }

    /** This collector structure: banked energy, capacity, transfer rate and its build. */
    @LuaFunction(mainThread = true)
    public final Object getStructure() {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("storedEnergy", receiver.storedEnergy);
        t.put("capacity", receiver.structureCapacity);
        t.put("transferRate", receiver.transferRatePerTick);
        t.put("output", receiver.lastOutputPerTick);
        t.put("chargedPerTick", receiver.lastChargedPerTick);
        t.put("completedRings", receiver.completedRingCount);
        t.put("capacitors", receiver.linkedCapacitorCount);
        t.put("infusedCapacitors", receiver.linkedInfusedCapacitorCount);
        t.put("synapticCapacitors", receiver.linkedSynapticCapacitorCount);
        t.put("transformers", receiver.transformerCount);
        return new ObjectLuaTable(t);
    }

    /** Ownership, main-receiver flag, charging state and the charging window. */
    @LuaFunction(mainThread = true)
    public final Object getState() {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("owner", ownerName());
        t.put("isMainReceiver", receiver.isMainReceiver);
        t.put("charging", receiver.charging);
        t.put("validLocation", receiver.isValidLocation());
        t.put("beamColor", receiver.beamColor);
        t.put("usePlayerColour", receiver.usePlayerColour);
        ServerLevel level = serverLevel();
        if (level != null) {
            long dayTime = level.getDayTime();
            t.put("ticksUntilWindow", receiver.ticksUntilChargingWindow(dayTime));
            t.put("windowRemaining", receiver.chargingWindowRemaining(dayTime));
        }
        return new ObjectLuaTable(t);
    }

    private String ownerName() {
        if (receiver.owner == null) return null;
        ServerLevel level = serverLevel();
        if (level == null) return receiver.owner.toString();
        var profile = level.getServer().getProfileCache().get(receiver.owner).orElse(null);
        return profile == null ? receiver.owner.toString() : profile.getName();
    }
}
