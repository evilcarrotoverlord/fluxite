package com.fluxite.compat.computercraft;

import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.PlayerNetworkData;
import com.fluxite.data.RailgunMode;
import com.fluxite.data.SpherePixel;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.ObjectLuaTable;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** CC:Tweaked peripheral for the railgun: mode, firing/readiness and obstruction state.
 *  (Dyson network/pixel/target APIs moved to the Dyson Terminal peripheral.) */
public class RailgunPeripheral implements IPeripheral {

    private final RailgunBlockEntity railgun;
    private final BlockPos pos;

    public RailgunPeripheral(RailgunBlockEntity railgun) {
        this.railgun = railgun;
        this.pos = railgun.getBlockPos();
    }

    @Override
    public final String getType() {
        return "fluxite:railgun";
    }

    @Override
    public final Object getTarget() {
        return railgun;
    }

    @Override
    public final boolean equals(IPeripheral other) {
        return other instanceof RailgunPeripheral p && p.railgun == railgun;
    }

    @Override
    public final int hashCode() {
        return System.identityHashCode(railgun);
    }

    private ServerLevel serverLevel() {
        return railgun.getLevel() instanceof ServerLevel sl ? sl : null;
    }

    private DysonSphereSavedData data() {
        ServerLevel level = serverLevel();
        return level == null ? null : DysonSphereSavedData.get(level);
    }

    // 笏笏笏 state 笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏

    /** Mode, targeting, obstruction and firing readiness. */
    @LuaFunction(mainThread = true)
    public final Object getState() {
        Map<String, Object> t = new LinkedHashMap<>();
        // "mode" is the raw selection (auto/sail/frame/laser); "effectiveMode" is what AUTO currently
        // resolves to from the ammunition slot, which is what the automation actually cares about.
        t.put("mode", railgun.mode.name().toLowerCase(java.util.Locale.ROOT));
        t.put("effectiveMode", railgun.effectiveMode().name().toLowerCase(java.util.Locale.ROOT));
        t.put("frameMode", railgun.isFrameMode());
        t.put("owner", ownerName());
        t.put("hasTarget", railgun.hasTarget());
        t.put("targetFace", railgun.hasTarget() ? railgun.targetFace : -1);
        t.put("targetPixel", railgun.targetPixel);
        t.put("obstructed", !railgun.hasLineOfSightToSun());
        t.put("canShoot", railgun.canShoot());
        t.put("loaded", railgun.canShoot());
        t.put("charged", railgun.storedEnergy >= railgun.costPerShot);
        t.put("energy", railgun.storedEnergy);
        t.put("capacity", railgun.capacity);
        t.put("costPerShot", railgun.costPerShot);
        t.put("validLocation", railgun.isValidLocation());
        t.put("gridSize", DysonConfig.gridSize());
        t.put("sailsPerPixel", DysonConfig.sailsPerPixel());
        t.put("framesPerPixel", DysonConfig.framesPerPixel());
        return new ObjectLuaTable(t);
    }


    private String ownerName() {
        if (railgun.owner == null) return null;
        ServerLevel level = serverLevel();
        if (level != null && level.getServer() != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(railgun.owner);
            if (player != null) return player.getGameProfile().getName();
        }
        return railgun.owner.toString();
    }
}
