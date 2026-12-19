package com.fluxite.compat.computercraft;

import com.fluxite.block.DysonTerminalBlockEntity;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.PlayerNetworkData;
import com.fluxite.data.SpherePixel;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.ObjectLuaTable;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** CC:Tweaked peripheral for the Dyson terminal: reads Dyson-sphere networks/pixels and controls targeting. */
public class TerminalPeripheral implements IPeripheral {

	private static final int MAX_PIXEL_ROWS = 512;
	private final DysonTerminalBlockEntity terminal;

	public TerminalPeripheral(DysonTerminalBlockEntity terminal) {
		this.terminal = terminal;
	}

	@Override public final String getType() { return "fluxite:dyson_terminal"; }
	@Override public final Object getTarget() { return terminal; }
	@Override public final boolean equals(IPeripheral other) { return other instanceof TerminalPeripheral p && p.terminal == terminal; }
	@Override public final int hashCode() { return System.identityHashCode(terminal); }

	private ServerLevel serverLevel() { return terminal.getLevel() instanceof ServerLevel sl ? sl : null; }
	private DysonSphereSavedData data() { ServerLevel l = serverLevel(); return l == null ? null : DysonSphereSavedData.get(l); }

	@LuaFunction(mainThread = true)
	public final Object getState() {
		Map<String, Object> t = new LinkedHashMap<>();
		t.put("owner", ownerName());
		t.put("publicAccess", terminal.publicAccess);
		t.put("hasSailTarget", terminal.hasSailTarget());
		t.put("sailTargetFace", terminal.sailTargetFace);
		t.put("sailTargetPixel", terminal.sailTargetPixel);
		t.put("hasFrameTarget", terminal.hasFrameTarget());
		t.put("frameTargetFace", terminal.frameTargetFace);
		t.put("frameTargetPixel", terminal.frameTargetPixel);
		t.put("hasLaserTarget", terminal.hasLaserTarget());
		t.put("laserTargetFace", terminal.laserTargetFace);
		t.put("laserTargetPixel", terminal.laserTargetPixel);
		t.put("gridSize", DysonConfig.gridSize());
		t.put("sailsPerPixel", DysonConfig.sailsPerPixel());
		t.put("framesPerPixel", DysonConfig.framesPerPixel());
		return new ObjectLuaTable(t);
	}

	@LuaFunction(mainThread = true)
	public final Object getNetworkInfo() {
		DysonSphereSavedData dyson = data();
		if (dyson == null || terminal.owner == null) return new ObjectLuaTable(new LinkedHashMap<>());
		return new ObjectLuaTable(networkTable(dyson, terminal.owner));
	}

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

	@LuaFunction(mainThread = true)
	public final Object getPixels(int face, int limit) throws LuaException {
		if (face < -1 || face > 5) throw new LuaException("face must be 0-5, or -1 for every face");
		return pixelRows(face, null, limit);
	}

	@LuaFunction(mainThread = true)
	public final Object getPixelsOf(int face, String ownerName, int limit) throws LuaException {
		if (face < -1 || face > 5) throw new LuaException("face must be 0-5, or -1 for every face");
		UUID filter = resolvePlayer(ownerName);
		if (filter == null && ownerName != null && !ownerName.isEmpty()) return new ObjectLuaTable(new LinkedHashMap<>());
		return pixelRows(face, filter, limit);
	}

	@LuaFunction(mainThread = true)
	public final Object getPixel(int face, int index) {
		DysonSphereSavedData dyson = data();
		if (dyson == null || face < 0 || face > 5) return null;
		if (index < 0 || index >= dyson.grid[face].length) return null;
		SpherePixel pixel = dyson.grid[face][index];
		if (pixel == null || (pixel.sailCount <= 0 && pixel.frameCount <= 0)) return null;
		return new ObjectLuaTable(pixelTable(face, index, pixel, dyson.gridSize, dyson));
	}

	@LuaFunction(mainThread = true)
	public final boolean targetPixel(int face, int index) throws LuaException {
		ServerLevel level = serverLevel();
		if (level == null) throw new LuaException("terminal is not loaded on the server");
		if (terminal.owner == null) throw new LuaException("terminal has no owner");
		DysonSphereSavedData data = DysonSphereSavedData.get(level);
		if (face < 0 || face >= 6 || index < 0 || index >= data.grid[face].length) throw new LuaException("Pixel out of range");
		SpherePixel pixel = data.grid[face][index];
		PlayerNetworkData pData = data.playerData(terminal.owner);
		if (pData.targetFace != -1) {
			SpherePixel current = data.grid[pData.targetFace][pData.targetPixel];
			if (current.sailCount >= DysonConfig.sailsPerPixel()
					&& current.frameCount > 0 && current.frameCount < DysonConfig.framesPerPixel()) {
				throw new LuaException("Target locked - current pixel is receiving frames");
			} else if (pData.targetFace != face || pData.targetPixel != index) {
				pData.clearTarget();
			}
		}
		if (pixel.owner != null && !pixel.owner.equals(terminal.owner) && pixel.sailCount > 0) {
			throw new LuaException("Cannot target a pixel owned by another player");
		}
		boolean changed = pData.targetFace != face || pData.targetPixel != index || pixel.owner == null;
		if (changed) {
			pData.targetFace = face;
			pData.targetPixel = index;
			if (pixel.owner == null) pixel.owner = terminal.owner;
			data.setDirty();
			data.markDirty();
		}
		terminal.sailTargetFace = face;
		terminal.sailTargetPixel = index;
		terminal.setChanged();
		return true;
	}

	@LuaFunction(mainThread = true)
	public final boolean clearTarget() {
		terminal.sailTargetFace = -1;
		terminal.sailTargetPixel = -1;
		terminal.setChanged();
		DysonSphereSavedData dyson = data();
		if (dyson != null && terminal.owner != null) {
			PlayerNetworkData p = dyson.playerData(terminal.owner);
			p.clearTarget();
			dyson.setDirty();
			dyson.markDirty();
		}
		return true;
	}

	private ObjectLuaTable pixelRows(int face, UUID ownerFilter, int limit) {
		Map<Object, Object> rows = new LinkedHashMap<>();
		DysonSphereSavedData dyson = data();
		if (dyson == null) return new ObjectLuaTable(rows);
		int gridSize = dyson.gridSize;
		int max = limit <= 0 ? MAX_PIXEL_ROWS : Math.min(limit, MAX_PIXEL_ROWS);
		int added = 0;
		for (int f = 0; f < 6 && added < max; f++) {
			if (face >= 0 && f != face) continue;
			for (int i = 0; i < dyson.grid[f].length && added < max; i++) {
				SpherePixel pixel = dyson.grid[f][i];
				if (pixel == null || (pixel.sailCount <= 0 && pixel.frameCount <= 0)) continue;
				if (ownerFilter != null && !ownerFilter.equals(pixel.owner)) continue;
				rows.put(added + 1, new ObjectLuaTable(pixelTable(f, i, pixel, gridSize, dyson)));
				added++;
			}
		}
		return new ObjectLuaTable(rows);
	}

	private Map<String, Object> pixelTable(int face, int index, SpherePixel pixel, int gridSize, DysonSphereSavedData dyson) {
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
		t.put("complete", pixel.isComplete(sailsPerPixel, framesPerPixel));
		t.put("moving", dyson.isPixelLockedByMove(face, index));
		return t;
	}

	private Map<String, Object> networkTable(DysonSphereSavedData dyson, UUID uuid) {
		PlayerNetworkData p = dyson.playerData(uuid);
		int sailsPerPixel = DysonConfig.sailsPerPixel();
		int framesPerPixel = Math.max(1, DysonConfig.framesPerPixel());
		int frames = 0, loose = 0, pixels = 0;
		for (int f = 0; f < 6; f++) {
			for (SpherePixel pixel : dyson.grid[f]) {
				if (pixel.owner == null || !pixel.owner.equals(uuid)) continue;
				if (pixel.sailCount > 0 || pixel.frameCount > 0) pixels++;
				if (pixel.isComplete(sailsPerPixel, framesPerPixel)) frames++;
				loose += Math.max(0, pixel.sailCount - pixel.frameCount * sailsPerPixel);
			}
		}
		Map<String, Object> t = new LinkedHashMap<>();
		t.put("owner", playerName(uuid));
		t.put("color", p.color);
		t.put("sails", p.totalSails);
		t.put("stored", p.totalStoredEnergy);
		t.put("capacity", DysonConfig.capacityPerSail());
		t.put("effectiveSails", dyson.effectiveSails(uuid));
		t.put("completedFrames", frames);
		t.put("looseSails", loose);
		t.put("pixels", pixels);
		return t;
	}

	private UUID resolvePlayer(String nameOrUuid) {
		if (nameOrUuid == null || nameOrUuid.isEmpty()) return null;
		try { return UUID.fromString(nameOrUuid); } catch (IllegalArgumentException ignored) {}
		ServerLevel level = serverLevel();
		if (level == null || level.getServer() == null) return null;
		var player = level.getServer().getPlayerList().getPlayerByName(nameOrUuid);
		return player == null ? null : player.getUUID();
	}

	private String ownerName() {
		if (terminal.owner == null) return null;
		return playerName(terminal.owner);
	}

	private String playerName(UUID uuid) {
		ServerLevel level = serverLevel();
		if (level != null && level.getServer() != null) {
			var player = level.getServer().getPlayerList().getPlayer(uuid);
			if (player != null) return player.getGameProfile().getName();
		}
		return uuid.toString();
	}
}
