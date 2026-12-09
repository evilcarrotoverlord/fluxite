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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** CC:Tweaked peripheral for the railgun: reads the Dyson-sphere grid and every player's network,
 *  and drives mode + pixel targeting.
 *
 *  <p>Acts strictly as the railgun's own owner ({@code RailgunBlockEntity.owner}, bound at
 *  placement or on first menu open) - a computer has no player identity, so it never claims or
 *  redirects anything on another player's behalf. Targeting goes through
 *  {@link RailgunBlockEntity#tryTargetPixel}, the same routine the GUI's pixel click uses.
 *
 *  <p>Pixel tables only include non-empty pixels: a full grid is 6 x 32^2 = 6144 cells, so
 *  returning every cell would be unusable in Lua, and in practice a pixel costs 32768 sails. */
public class RailgunPeripheral implements IPeripheral {

    /** Cap on rows from one getPixels call so a huge grid can't stall a computer. */
    private static final int MAX_PIXEL_ROWS = 512;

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

    // ─── state ────────────────────────────────────────────────────────────────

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

    /** This railgun's owner's own network totals. */
    @LuaFunction(mainThread = true)
    public final Object getNetworkInfo() {
        DysonSphereSavedData dyson = data();
        if (dyson == null || railgun.owner == null) {
            return new ObjectLuaTable(new LinkedHashMap<>());
        }
        return new ObjectLuaTable(networkTable(dyson, railgun.owner));
    }

    /** Every player's network, keyed by player name. */
    @LuaFunction(mainThread = true)
    public final Object getNetworks() {
        Map<String, Object> out = new LinkedHashMap<>();
        DysonSphereSavedData dyson = data();
        if (dyson == null) return new ObjectLuaTable(out);
        for (Map.Entry<UUID, PlayerNetworkData> e : dyson.players.entrySet()) {
            out.put(playerName(e.getKey()), new ObjectLuaTable(networkTable(dyson, e.getKey())));
        }
        return new ObjectLuaTable(out);
    }

    // ─── pixels ───────────────────────────────────────────────────────────────

    /** Non-empty pixels on one face (0-5), or on every face when face is -1.
     *  Rows are capped at {@link #MAX_PIXEL_ROWS}.
     *
     *  <p>Faces and pixel indices are 0-based, matching the GUI readout
     *  ("Target: face 0") and {@code ShootSailPacket}, so a value read from
     *  {@link #getState} can be handed straight back to {@link #targetPixel}.
     *
     *  <p>Both parameters are plain numbers on purpose. CC type-checks every declared parameter,
     *  so an optional String here meant a Lua caller had to pass a real string (or the empty
     *  string) for "no filter", and an optional-argument form proved unreliable. Numbers cannot
     *  trip that check. Use {@link #getPixelsOf} when you need a player filter. */
    @LuaFunction(mainThread = true)
    public final Object getPixels(int face, int limit) throws LuaException {
        if (face < -1 || face > 5) throw new LuaException("face must be 0-5, or -1 for every face");
        return pixelRows(face, null, limit);
    }

    /** As {@link #getPixels}, but only pixels belonging to one player. */
    @LuaFunction(mainThread = true)
    public final Object getPixelsOf(int face, String ownerName, int limit) throws LuaException {
        if (face < -1 || face > 5) throw new LuaException("face must be 0-5, or -1 for every face");
        UUID filter = (ownerName == null || ownerName.isEmpty()) ? null : uuidFor(ownerName);
        return pixelRows(face, filter, limit);
    }

    private Object pixelRows(int face, UUID ownerFilter, int limit) {
        Map<Object, Object> rows = new LinkedHashMap<>();
        DysonSphereSavedData dyson = data();
        if (dyson == null) return new ObjectLuaTable(rows);

        int gridSize = DysonConfig.gridSize();
        int max = limit <= 0 ? MAX_PIXEL_ROWS : Math.min(limit, MAX_PIXEL_ROWS);
        int added = 0;

        for (int f = 0; f < 6 && added < max; f++) {
            if (face >= 0 && f != face) continue;
            for (int i = 0; i < dyson.grid[f].length && added < max; i++) {
                SpherePixel pixel = dyson.grid[f][i];
                if (pixel.sailCount <= 0 && pixel.frameCount <= 0) continue;
                if (ownerFilter != null && !ownerFilter.equals(pixel.owner)) continue;
                rows.put(added + 1, new ObjectLuaTable(
                        pixelTable(f, i, gridSize, pixel, dyson)));
                added++;
            }
        }
        return new ObjectLuaTable(rows);
    }

    /** One pixel's detail, or nil when the coordinates are out of range. */
    @LuaFunction(mainThread = true)
    public final Object getPixel(int face, int index) {
        DysonSphereSavedData dyson = data();
        if (dyson == null || face < 0 || face > 5) return null;
        if (index < 0 || index >= dyson.grid[face].length) return null;
        return new ObjectLuaTable(
                pixelTable(face, index, DysonConfig.gridSize(), dyson.grid[face][index], dyson));
    }

    // ─── mutations ────────────────────────────────────────────────────────────

    /** Switches launch mode, like the GUI's mode button. Now covers all four modes, since laser
     *  work has to be reachable from automation too. */
    @LuaFunction(mainThread = true)
    public final boolean setMode(String mode) throws LuaException {
        RailgunMode chosen;
        if (mode == null || mode.equalsIgnoreCase("auto")) {
            chosen = RailgunMode.AUTO;
        } else if (mode.equalsIgnoreCase("sail")) {
            chosen = RailgunMode.SAIL;
        } else if (mode.equalsIgnoreCase("frame")) {
            chosen = RailgunMode.FRAME;
        } else if (mode.equalsIgnoreCase("laser")) {
            chosen = RailgunMode.LASER;
        } else {
            throw new LuaException("mode must be \"auto\", \"sail\", \"frame\" or \"laser\"");
        }
        if (railgun.mode != chosen) {
            railgun.mode = chosen;
            railgun.setChanged();
            railgun.syncToClients();
        }
        return true;
    }

    /** Aims at a pixel under the same rules as the GUI's click - including refusing to
     *  redirect while the owner already has an unfinished pixel targeted. */
    @LuaFunction(mainThread = true)
    public final boolean targetPixel(int face, int index) throws LuaException {
        ServerLevel level = serverLevel();
        if (level == null) throw new LuaException("railgun is not loaded");
        if (railgun.owner == null) throw new LuaException("this railgun has no owner yet");
        String error = RailgunBlockEntity.tryTargetPixel(
                level, railgun, railgun.owner, face, index);
        if (error != null) throw new LuaException(error);
        return true;
    }

    /** Drops the current target. */
    @LuaFunction(mainThread = true)
    public final boolean clearTarget() {
        railgun.targetFace = -1;
        railgun.targetPixel = -1;
        railgun.setChanged();
        railgun.syncToClients();
        return true;
    }

    // ─── helpers ──────────────────────────────────────────────────────────────

    private Map<String, Object> pixelTable(int face, int index, int gridSize, SpherePixel pixel,
                                           DysonSphereSavedData dyson) {
        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = Math.max(1, DysonConfig.framesPerPixel());
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("face", face);
        t.put("index", index);
        t.put("col", index % gridSize);
        t.put("row", index / gridSize);
        t.put("owner", pixel.owner == null ? null : playerName(pixel.owner));
        t.put("sails", pixel.sailCount);
        t.put("frames", pixel.frameCount);
        t.put("sailsMax", sailsPerPixel);
        t.put("framesMax", framesPerPixel);
        t.put("sailProgress", pixel.sailCount / (double) sailsPerPixel);
        t.put("frameProgress", pixel.frameCount / (double) framesPerPixel);
        t.put("complete", pixel.sailCount >= sailsPerPixel && pixel.frameCount >= framesPerPixel);
        t.put("moving", dyson.isPixelLockedByMove(face, index));
        return t;
    }

    private Map<String, Object> networkTable(DysonSphereSavedData dyson, UUID uuid) {
        PlayerNetworkData p = dyson.players.get(uuid);
        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = Math.max(1, DysonConfig.framesPerPixel());
        int frames = 0, loose = 0, pixels = 0;
        for (int f = 0; f < 6; f++) {
            for (SpherePixel pixel : dyson.grid[f]) {
                if (pixel.owner == null || !pixel.owner.equals(uuid)) continue;
                if (pixel.sailCount <= 0 && pixel.frameCount <= 0) continue;
                pixels++;
                if (pixel.sailCount >= sailsPerPixel && pixel.frameCount >= framesPerPixel) {
                    frames++;
                } else {
                    loose += pixel.sailCount;
                }
            }
        }
        double effective = dyson.effectiveSails(uuid);
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("owner", playerName(uuid));
        t.put("color", p == null ? 0xFFF299 : p.color);
        t.put("sails", p == null ? 0 : p.totalSails);
        t.put("stored", p == null ? 0L : p.totalStoredEnergy);
        t.put("capacity", (long) (effective * DysonConfig.capacityPerSail()));
        t.put("generation", (long) (effective * DysonConfig.generationPerSailPerTick()));
        t.put("effectiveSails", effective);
        t.put("completedFrames", frames);
        t.put("looseSails", loose);
        t.put("pixels", pixels);
        return t;
    }

    private String ownerName() {
        return railgun.owner == null ? null : playerName(railgun.owner);
    }

    private String playerName(UUID uuid) {
        ServerLevel level = serverLevel();
        if (level != null) {
            var profile = level.getServer().getProfileCache().get(uuid).orElse(null);
            if (profile != null) return profile.getName();
        }
        return uuid.toString();
    }

    private UUID uuidFor(String name) {
        ServerLevel level = serverLevel();
        if (level != null) {
            var profile = level.getServer().getProfileCache().get(name).orElse(null);
            if (profile != null) return profile.getId();
        }
        try {
            return UUID.fromString(name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
