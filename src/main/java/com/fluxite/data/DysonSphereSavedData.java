package com.fluxite.data;

import com.fluxite.config.DysonConfig;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DysonSphereSavedData extends SavedData {
    public static final String FILE_NAME = "fluxite_dyson_sphere";

    public final Map<UUID, PlayerNetworkData> players = new HashMap<>();

    /** In-flight sail relocations (a completed pixel being emptied into an empty one), persisted
     *  so a server restart resumes them. One move at a time; see {@link #startSailMove}. */
    public final List<SailMoveTask> sailMoves = new ArrayList<>();

    /** Six faces of {@code gridSize * gridSize} pixels. The grid owns its own size: it is seeded
     *  from DysonConfig for a newly created world and preserved from the save file on load, so a
     *  config change only affects worlds whose sphere save doesn't exist yet. */
    public SpherePixel[][] grid;
    public int gridSize;

    /** Separate from SavedData's own dirty flag (which controls disk saves): this tracks
     *  changes since the last SyncDysonSpherePacket broadcast, so RailgunServerEvents can
     *  debounce it to at most once a second instead of sending the whole grid per shot. */
    private boolean dirtySinceSync = false;

    public DysonSphereSavedData() {
        gridSize = DysonConfig.gridSize();
        grid = createGrid(gridSize);
    }

    private static SpherePixel[][] createGrid(int size) {
        SpherePixel[][] grid = new SpherePixel[6][size * size];
        for (int i = 0; i < 6; i++) {
            for (int j = 0; j < grid[i].length; j++) {
                grid[i][j] = new SpherePixel();
            }
        }
        return grid;
    }

    /** Call on any change clients should see (shot landing, target claimed, colour change). */
    public void markDirty() {
        dirtySinceSync = true;
    }

    /** Sun cube size multiplier applied to the base half-size on every client. */
    public float sunSizeMultiplier = DEFAULT_SUN_SIZE_MULTIPLIER;

    public static final float DEFAULT_SUN_SIZE_MULTIPLIER = 1.4f;
    public static final float MIN_SUN_SIZE_MULTIPLIER = 0.25f;
    public static final float MAX_SUN_SIZE_MULTIPLIER = 4.0f;

    public void setSunSizeMultiplier(float multiplier) {
        sunSizeMultiplier = Mth.clamp(multiplier, MIN_SUN_SIZE_MULTIPLIER, MAX_SUN_SIZE_MULTIPLIER);
        markDirty();
        setDirty();
    }

    /** Non-destructive peek at the flag {@link #consumeDirtySinceSync()} clears.
     *
     *  <p>Needed because two sync cadences share one flag. Reading it destructively at each in turn
     *  means whichever runs first swallows the change and the second can never fire. */
    public boolean isDirtySinceSync() {
        return dirtySinceSync;
    }

    /** Whether {@link #markDirty()} has been called since the last check, and resets the flag -
     *  consumed once per tick by RailgunServerEvents, after every consumer has read it. */
    public boolean consumeDirtySinceSync() {
        boolean was = dirtySinceSync;
        dirtySinceSync = false;
        return was;
    }

    /** This player's record, created on first use - the single way to touch a player's network
     *  (colour, sail total, target, main receiver) rather than the map directly. */
    public PlayerNetworkData playerData(UUID uuid) {
        return players.computeIfAbsent(uuid, k -> new PlayerNetworkData());
    }

    /** Sets a player's sphere colour (0xRRGGBB) and flags it for the next broadcast, so every
     *  client's sky cube picks it up. */
    public void setPlayerColor(UUID uuid, int rgb) {
        playerData(uuid).color = rgb;
        markDirty();
        setDirty();
    }

    /** Puts {@code sails} sails into one pixel (the /fluxite solar set path, vs. a railgun landing
     *  one at a time). A setter rather than letting callers poke grid[face][index] directly, so
     *  the per-player sail totals - which drive capacity, generation and the Receiver GUI's
     *  "Sails" line - can't drift from what the grid actually holds. */
    public void setPixelSails(int face, int index, UUID owner, int sails) {
        if (face < 0 || face >= 6 || index < 0 || index >= grid[face].length) return;
        if (owner == null) return;

        int clamped = Mth.clamp(sails, 0, DysonConfig.sailsPerPixel());
        SpherePixel pixel = grid[face][index];
        UUID previousOwner = pixel.owner;
        int previousSails = pixel.sailCount;

        // Filling someone else's pixel takes those sails off whoever had them.
        if (previousOwner != null && !previousOwner.equals(owner) && previousSails > 0) {
            PlayerNetworkData previous = players.get(previousOwner);
            if (previous != null) {
                previous.totalSails = (int) Math.max(0L, (long) previous.totalSails - previousSails);
            }
        }

        PlayerNetworkData ownerData = playerData(owner);
        long alreadyCredited = owner.equals(previousOwner) ? previousSails : 0L;
        long updated = (long) ownerData.totalSails - alreadyCredited + clamped;
        ownerData.totalSails = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, updated));

        pixel.owner = owner;
        pixel.sailCount = clamped;

        markDirty();
        setDirty();
    }

    /** Puts {@code frames} dysonframes into one pixel (debug/command path; the future frame
     *  machine will do this one at a time). Frames are only meaningful on an owned, sail-filled
     *  pixel, so if the pixel has no owner yet the player is recorded as its owner - but the sail
     *  totals are untouched, since frames don't add power themselves. */
    public void setPixelFrames(int face, int index, UUID owner, int frames) {
        if (face < 0 || face >= 6 || index < 0 || index >= grid[face].length) return;
        if (owner == null) return;

        int clamped = Mth.clamp(frames, 0, Math.max(1, DysonConfig.framesPerPixel()));
        SpherePixel pixel = grid[face][index];
        if (pixel.owner == null) {
            pixel.owner = owner;
        }
        pixel.frameCount = clamped;

        markDirty();
        setDirty();
    }

    private static double contributionFor(SpherePixel[] facePixels, int gridSize, int index,
            SpherePixel pixel, UUID owner, int sailsPerPixel, int framesPerPixel) {
        if (pixel.sailCount <= 0 || !owner.equals(pixel.owner)) return 0.0;
        if (pixel.frameCount >= framesPerPixel) {
            double connections = 0.0;
            if (pixel.sailCount >= sailsPerPixel) {
                connections = SpherePixel.connectionCount(
                        facePixels, gridSize, index, owner, sailsPerPixel, framesPerPixel);
            }
            return (double) pixel.sailCount * 2.0 * (1.0 + 0.10 * connections);
        }
        double frameFill = Math.min(1.0, (double) pixel.frameCount / framesPerPixel);
        return (double) pixel.sailCount * (1.0 + frameFill);
    }

    /** Sails credited to a player after dysonframe boosting: each owned pixel counts
     *  {@code sailCount * (1 + frameFill)} where {@code frameFill} is the pixel's frame count as a
     *  fraction of frames-per-pixel (0..1). A FULLY-built dyson frame counts double (2x) and then
     *  gains a further +10% per connected same-owner dyson frame (max +40%). Capacity and
     *  generation-per-tick are derived from this so a complete cell produces/stores up to ~2.8x. */
    public double effectiveSails(UUID owner) {
        if (owner == null) return 0.0;
        Map<UUID, Double> all = effectiveSailsAll();
        return all.getOrDefault(owner, 0.0);
    }

    /** How many of {@code owner}'s pixels carry at least one laser module. Zero means their Dyson
     *  Laser Control Module cannot fire at all. */
    public int laserPixelCount(UUID owner) {
        if (owner == null) return 0;
        int count = 0;
        for (SpherePixel[] face : grid) {
            for (SpherePixel pixel : face) {
                if (pixel.isLaserComplete() && owner.equals(pixel.owner)) count++;
            }
        }
        return count;
    }

    /** This owner's max laser energy pool: the sum, over every laser pixel they own, of that
     *  pixel's own attributable capacity (its effective sails x capacityPerSail).
     *
     *  <p>This is a CEILING on what their laser can draw, not a wallet. The energy actually spent
     *  comes out of the network pool ({@link PlayerNetworkData#totalStoredEnergy}), and both are
     *  checked before a shot fires - the pool to confirm the module can cover the cost at all,
     *  the network to confirm there is energy to pay it with. */
    public long laserPoolFor(UUID owner) {
        return laserPoolFor(grid, gridSize, owner, DysonConfig.sailsPerPixel(),
                Math.max(1, DysonConfig.framesPerPixel()), DysonConfig.capacityPerSail());
    }

    /** Grid-only overload so the client can compute the same number from its cached copy, without
     *  needing a SavedData or a level. Keeping one implementation is the point - the GUI's
     *  "can I fire yet" readout has to agree with what the server will actually allow. */
    public static long laserPoolFor(SpherePixel[][] grid, int gridSize, UUID owner,
                                    int sailsPerPixel, int framesPerPixel, long capacityPerSail) {
        if (owner == null || grid == null) return 0L;
        long pool = 0L;

        for (int face = 0; face < grid.length; face++) {
            SpherePixel[] facePixels = grid[face];
            if (facePixels == null) continue;
            for (int index = 0; index < facePixels.length; index++) {
                SpherePixel pixel = facePixels[index];
                if (!pixel.isLaserComplete() || pixel.owner == null || !owner.equals(pixel.owner)) continue;
                double contribution = contributionFor(facePixels, gridSize, index, pixel,
                        owner, sailsPerPixel, framesPerPixel);
                if (contribution <= 0) continue;
                long add = (long) (contribution * capacityPerSail);
                pool = add > Long.MAX_VALUE - pool ? Long.MAX_VALUE : pool + add;
            }
        }
        return pool;
    }

    /** Batched variant: one grid pass accumulating every owner's effective sails. Used by
     *  {@link #tick()} so P players cost one scan instead of P full scans. */
    public Map<UUID, Double> effectiveSailsAll() {
        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = Math.max(1, DysonConfig.framesPerPixel());
        Map<UUID, Double> totals = new HashMap<>();
        for (int face = 0; face < grid.length; face++) {
            SpherePixel[] facePixels = grid[face];
            for (int index = 0; index < facePixels.length; index++) {
                SpherePixel pixel = facePixels[index];
                if (pixel.sailCount <= 0 || pixel.owner == null) continue;
                double add = contributionFor(facePixels, gridSize, index, pixel,
                        pixel.owner, sailsPerPixel, framesPerPixel);
                if (add > 0) totals.merge(pixel.owner, add, Double::sum);
            }
        }
        return totals;
    }

    public void tick() {
        boolean changed = false;
        long capacityPerSail = DysonConfig.capacityPerSail();
        long generationPerSail = DysonConfig.generationPerSailPerTick();
        Map<UUID, Double> effective = effectiveSailsAll();
        for (Map.Entry<UUID, PlayerNetworkData> entry : players.entrySet()) {
            PlayerNetworkData data = entry.getValue();
            if (data.totalSails > 0) {
                double eff = effective.getOrDefault(entry.getKey(), 0.0);
                if (eff <= 0) continue;
                long cap = (long) (eff * capacityPerSail);
                long add = (long) (eff * generationPerSail);
                if (data.totalStoredEnergy < cap) {
                    data.totalStoredEnergy = Math.min(cap, data.totalStoredEnergy + add);
                    changed = true;
                }
            }
        }
        if (changed) {
            setDirty();
        }
    }

    /** Advances every in-flight sail move: when a wave's flight time elapses the sails it carried
     *  land on the destination, and either the next wave launches or (once the source is empty and
     *  the destination complete) the move finishes and the emptied source pixel is deleted. */
    public void tickMoves(ServerLevel level) {
        if (sailMoves.isEmpty()) return;
        long now = level.getGameTime();
        int capacity = DysonConfig.sailsPerPixel();
        long perDot = DysonConfig.moveSailsPerDot();
        boolean changed = false;

        Iterator<SailMoveTask> it = sailMoves.iterator();
        while (it.hasNext()) {
            SailMoveTask task = it.next();
            if (now < task.arrivalTick()) continue;
            if (!inGrid(task.srcFace, task.srcPixel) || !inGrid(task.dstFace, task.dstPixel)) {
                it.remove();
                changed = true;
                continue;
            }

            // A completed dyson frame moves as a whole: the click slides the cell across, so the
            // whole pixel (owner, sails and frames) transfers in one step on arrival - no sailing
            // waves. The "flight" is purely visual (the renderer shifts the cell on the sun).
            if (task.structure) {
                SpherePixel src = grid[task.srcFace][task.srcPixel];
                SpherePixel dst = grid[task.dstFace][task.dstPixel];
                dst.owner = src.owner;
                dst.sailCount = src.sailCount;
                dst.frameCount = src.frameCount;
                src.owner = null;
                src.sailCount = 0;
                src.frameCount = 0;
                it.remove();
                changed = true;
                continue;
            }

            SpherePixel src = grid[task.srcFace][task.srcPixel];
            SpherePixel dst = grid[task.dstFace][task.dstPixel];
            long waveSails = Math.min(task.dotCount * perDot,
                    Math.min(Math.max(0, src.sailCount), Math.max(0, capacity - (long) dst.sailCount)));
            if (waveSails > 0) {
                setPixelSails(task.srcFace, task.srcPixel, task.owner, src.sailCount - (int) waveSails);
                setPixelSails(task.dstFace, task.dstPixel, task.owner, dst.sailCount + (int) waveSails);
            }

            if (src.sailCount <= 0 || dst.sailCount >= capacity) {
                if (src.sailCount <= 0) {
                    src.owner = null; // delete the emptied old pixel
                }
                it.remove();
                changed = true;
                continue;
            }

            task.waveStartTick = now;
            task.dotCount = dotCountFor(src.sailCount);
            changed = true;
        }

        if (changed) {
            markDirty();
            setDirty();
        }
    }

    /** Instantly finishes every in-flight sail move: fills the destination pixel completely and
     *  deletes the source pixel (a /fluxite debug helper). Returns how many moves were completed. */
    public int completeAllMoves() {
        if (sailMoves.isEmpty()) return 0;
        int capacity = DysonConfig.sailsPerPixel();
        int completed = 0;

        Iterator<SailMoveTask> it = sailMoves.iterator();
        while (it.hasNext()) {
            SailMoveTask task = it.next();
            if (inGrid(task.srcFace, task.srcPixel) && inGrid(task.dstFace, task.dstPixel)) {
                if (task.structure) {
                    SpherePixel src = grid[task.srcFace][task.srcPixel];
                    SpherePixel dst = grid[task.dstFace][task.dstPixel];
                    dst.owner = src.owner;
                    dst.sailCount = src.sailCount;
                    dst.frameCount = src.frameCount;
                    src.owner = null;
                    src.sailCount = 0;
                    src.frameCount = 0;
                } else {
                    setPixelSails(task.dstFace, task.dstPixel, task.owner, capacity);
                    setPixelSails(task.srcFace, task.srcPixel, task.owner, 0);
                    grid[task.srcFace][task.srcPixel].owner = null; // delete the emptied source pixel
                }
            }
            it.remove();
            completed++;
        }

        markDirty();
        setDirty();
        return completed;
    }

    private boolean inGrid(int face, int pixel) {
        if (face < 0 || face >= 6 || pixel < 0) return false;
        SpherePixel[] facePixels = grid[face];
        return facePixels != null && pixel < facePixels.length;
    }

    /** Dots for a wave given how many sails remain on the source: as many dots as it takes to
     *  carry the rest at {@code sailsPerDot}, capped by the max-dots config. */
    public static int dotCountFor(long remaining) {
        if (remaining <= 0) return 0;
        long perDot = Math.max(1L, DysonConfig.moveSailsPerDot());
        long dots = (remaining + perDot - 1) / perDot;
        return (int) Mth.clamp(dots, 1, DysonConfig.moveMaxDots());
    }

    /** True when a sail-move is currently working this pixel (it is locked while the move runs). */
    public boolean isPixelLockedByMove(int face, int pixel) {
        for (SailMoveTask task : sailMoves) {
            if (task.touchesPixel(face, pixel)) return true;
        }
        return false;
    }

    /** Validates and registers a sail move from a completed, owned pixel to an empty one. One
     *  move at a time; the source and destination are locked for the whole duration. Returns the
     *  task, or null when any rule fails (other player's pixel, incomplete source, occupied
     *  destination, selected target elsewhere, or a move already running).
     *  <p>
     *  A pixel holding PARTIAL frames is frozen and can't move; a FULLY-built dyson frame can,
     *  but only into an empty neighbour on the same face (it slides without breaking the lattice). */
    public SailMoveTask startSailMove(int srcFace, int srcPixel, int dstFace, int dstPixel, UUID owner, long now) {
        if (!inGrid(srcFace, srcPixel) || !inGrid(dstFace, dstPixel)) return null;
        if (srcFace == dstFace && srcPixel == dstPixel) return null;
        if (!sailMoves.isEmpty()) return null; // one pixel at a time
        if (isPixelLockedByMove(srcFace, srcPixel) || isPixelLockedByMove(dstFace, dstPixel)) return null;

        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = DysonConfig.framesPerPixel();
        SpherePixel src = grid[srcFace][srcPixel];
        if (src.owner == null || !src.owner.equals(owner) || src.sailCount < sailsPerPixel) return null;
        if (src.frameCount > 0 && src.frameCount < framesPerPixel) return null; // mid-framed: frozen
        boolean structure = src.frameCount >= framesPerPixel;

        SpherePixel dst = grid[dstFace][dstPixel];
        if (dst.sailCount > 0 || dst.owner != null) return null; // only truly empty pixels
        int durationTicks = DysonConfig.moveDurationTicks();
        if (structure) {
            // A completed dyson frame slides as a whole cell along the cube surface: any cell is
            // reachable as long as a path of unoccupied pixels connects it to the source (it may
            // wrap across face edges). "Unoccupied" = no sails, no frames, no owner. The move's
            // duration is the route's pixel count at the per-pixel tick rate, so a frame crosses
            // any distance at the same speed.
            CubeGrid cube = CubeGrid.of(gridSize);
            int[] path = cube.path(srcFace, srcPixel, dstFace, dstPixel,
                    (f, i) -> grid[f][i].sailCount == 0
                            && grid[f][i].frameCount == 0
                            && grid[f][i].owner == null);
            if (path == null) return null;
            durationTicks = Math.max(1, (path.length - 1) * DysonConfig.moveTicksPerPixel());
        }

        // The destination must not be anyone's selected (in-progress) build target.
        for (PlayerNetworkData data : players.values()) {
            if (data.hasActiveTarget() && data.targetFace == dstFace && data.targetPixel == dstPixel) return null;
            if (data.hasFrameTarget() && data.frameTargetFace == dstFace && data.frameTargetPixel == dstPixel) return null;
        }

        SailMoveTask task = new SailMoveTask(srcFace, srcPixel, dstFace, dstPixel, owner,
                structure ? 1 : dotCountFor(src.sailCount), now, durationTicks, structure);
        sailMoves.add(task);
        markDirty();
        setDirty();
        return task;
    }

    /** Wipes every pixel this player owns off the sun (sails, frames and ownership), cancels their
     *  in-flight moves and drops their selected targets. Returns how many pixels were cleared. */
    public int clearPlayer(UUID owner) {
        if (owner == null) return 0;
        int cleared = 0;
        for (SpherePixel[] face : grid) {
            for (SpherePixel pixel : face) {
if (owner.equals(pixel.owner)) {
                pixel.owner = null;
                pixel.sailCount = 0;
                pixel.frameCount = 0;
                pixel.laserCount = 0;
                cleared++;
            }
            }
        }
        boolean removedAnyMove = sailMoves.removeIf(task -> owner.equals(task.owner));
        PlayerNetworkData pData = players.get(owner);
        if (pData != null) {
pData.totalSails = 0;
        pData.clearTarget();
        pData.clearFrameTarget();
        pData.clearLaserTarget();
        }
        if (cleared > 0 || removedAnyMove) {
            markDirty();
            setDirty();
        }
        return cleared;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag playersList = new ListTag();
        for (Map.Entry<UUID, PlayerNetworkData> entry : players.entrySet()) {
            CompoundTag playerTag = entry.getValue().save();
            playerTag.putUUID("UUID", entry.getKey());
            playersList.add(playerTag);
        }
        tag.put("Players", playersList);

        tag.putInt("GridSize", gridSize);

        ListTag gridList = new ListTag();
        for (int i = 0; i < 6; i++) {
            for (int j = 0; j < grid[i].length; j++) {
                SpherePixel pixel = grid[i][j];
                if (pixel.owner != null || pixel.sailCount > 0 || pixel.laserCount > 0) {
                    CompoundTag pixelTag = pixel.save();
                    pixelTag.putInt("Face", i);
                    pixelTag.putInt("Pixel", j);
                    gridList.add(pixelTag);
                }
            }
        }
        tag.put("Grid", gridList);

        ListTag moveList = new ListTag();
        for (SailMoveTask task : sailMoves) moveList.add(task.save());
        tag.put("SailMoves", moveList);

        tag.putFloat("SunSizeMultiplier", sunSizeMultiplier);

        return tag;
    }

    public static DysonSphereSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        DysonSphereSavedData data = new DysonSphereSavedData();
        data.sunSizeMultiplier = tag.contains("SunSizeMultiplier")
                ? Mth.clamp(tag.getFloat("SunSizeMultiplier"), MIN_SUN_SIZE_MULTIPLIER, MAX_SUN_SIZE_MULTIPLIER)
                : DEFAULT_SUN_SIZE_MULTIPLIER;

        // A saved world keeps whatever grid size it was created with; only fresh worlds
        // pick the config value.
        data.gridSize = tag.contains("GridSize") ? Math.max(1, tag.getInt("GridSize")) : 16;
        data.grid = createGrid(data.gridSize);

        ListTag playersList = tag.getList("Players", Tag.TAG_COMPOUND);
        for (int i = 0; i < playersList.size(); i++) {
            CompoundTag playerTag = playersList.getCompound(i);
            UUID uuid = playerTag.getUUID("UUID");
            data.players.put(uuid, PlayerNetworkData.load(playerTag));
        }

        ListTag gridList = tag.getList("Grid", Tag.TAG_COMPOUND);
        for (int i = 0; i < gridList.size(); i++) {
            CompoundTag pixelTag = gridList.getCompound(i);
            int face = pixelTag.getInt("Face");
            int pixelIdx = pixelTag.getInt("Pixel");
            if (face >= 0 && face < 6 && pixelIdx >= 0 && pixelIdx < data.grid[face].length) {
                data.grid[face][pixelIdx] = SpherePixel.load(pixelTag);
            }
        }

        ListTag moveList = tag.contains("SailMoves") ? tag.getList("SailMoves", Tag.TAG_COMPOUND) : new ListTag();
        for (int i = 0; i < moveList.size(); i++) {
            SailMoveTask task = SailMoveTask.load(moveList.getCompound(i));
            if (task != null && data.inGrid(task.srcFace, task.srcPixel) && data.inGrid(task.dstFace, task.dstPixel)) {
                data.sailMoves.add(task);
            }
        }

        return data;
    }

    public static SavedData.Factory<DysonSphereSavedData> factory() {
        return new SavedData.Factory<>(DysonSphereSavedData::new, DysonSphereSavedData::load, null);
    }

    public static DysonSphereSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(factory(), FILE_NAME);
    }
}
