package com.fluxite.compat.computercraft;

import com.fluxite.block.FluxiteLampBlock;
import com.fluxite.block.FluxiteLampBlockEntity;
import com.fluxite.block.LampGroups;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.core.BlockPos;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** CC:Tweaked peripheral for a fluxite lamp. The colour is a render-only override: it never
 *  changes the block, so breaking the lamp still drops the block it was placed as.
 *
 *  Grid writes go through one batch call that lands at most eight times a second. Coordinates
 *  are offsets from this lamp, so the grid does not shift when lamps are added or removed. */
public class LampPeripheral implements IPeripheral {

	private static final long BATCH_INTERVAL_NANOS = 125_000_000L;
	private static final long TICK_NANOS = 50_000_000L;
	private static final Map<FluxiteLampBlockEntity, BatchState> BATCHES = new WeakHashMap<>();

	private final FluxiteLampBlockEntity lamp;

	public LampPeripheral(FluxiteLampBlockEntity lamp) {
		this.lamp = lamp;
	}

	@Override
	public final String getType() {
		return "fluxite:lamp";
	}

	@Override
	public final Object getTarget() {
		return lamp;
	}

	@Override
	public final boolean equals(IPeripheral other) {
		return other instanceof LampPeripheral p && p.lamp == lamp;
	}

	@Override
	public final int hashCode() {
		return System.identityHashCode(lamp);
	}

	/** The colour currently being rendered, including any override. */
	@LuaFunction(mainThread = true)
	public final String getColor() {
		return lamp.getDisplayColor().getName();
	}

	/** The colour the block was placed as, ignoring any override. */
	@LuaFunction(mainThread = true)
	public final String getBaseColor() {
		return lamp.getBlockColor().getName();
	}

	@LuaFunction(mainThread = true)
	public final boolean hasOverride() {
		return lamp.getColorOverride() != null;
	}

	/** Sets the rendered colour by dye name, e.g. "cyan" or "light_blue". */
	@LuaFunction(mainThread = true)
	public final boolean setColor(String color) {
		DyeColor dye = dye(color);
		if (dye == null) return false;
		lamp.setColorOverride(dye);
		return true;
	}

	/** Drops the override and renders the block's own colour again. */
	@LuaFunction(mainThread = true)
	public final void clearColor() {
		lamp.setColorOverride(null);
	}

	/** The current layout, 1-6. This is the block's real CONFIG property, not a render override. */
	@LuaFunction(mainThread = true)
	public final int getState() {
		return lamp.getBlockState().getValue(FluxiteLampBlock.CONFIG) + 1;
	}

	/** Switches the lamp to layout 1-6. Returns false when the value is out of range or there is no level. */
	@LuaFunction(mainThread = true)
	public final boolean setState(int state) {
		if (state < 1 || state > 6) return false;
		if (lamp.getLevel() == null || lamp.getLevel().isClientSide()) return false;
		BlockState updated = lamp.getBlockState().setValue(FluxiteLampBlock.CONFIG, state - 1);
		lamp.getLevel().setBlock(lamp.getBlockPos(), updated, Block.UPDATE_ALL);
		return true;
	}

	/** Every lamp connected to this one through a shared face, in coordinates relative to this
	 *  lamp. `base` is this lamp's world position. */
	@LuaFunction(mainThread = true)
	public final Map<String, Object> getGrid() {
		Map<String, Object> result = new LinkedHashMap<>();
		BlockPos base = lamp.getBlockPos();
		List<Object> entries = new ArrayList<>();
		for (BlockPos pos : grid()) {
			entries.add(describe(pos.subtract(base)));
		}
		Map<String, Object> origin = new LinkedHashMap<>();
		origin.put("x", base.getX());
		origin.put("y", base.getY());
		origin.put("z", base.getZ());
		result.put("base", origin);
		result.put("count", entries.size());
		result.put("lamps", entries);
		return result;
	}

	/** One grid cell, or nil when no lamp sits at that offset. */
	@LuaFunction(mainThread = true)
	public final Map<String, Object> getLamp(int x, int y, int z) {
		BlockPos offset = new BlockPos(x, y, z);
		return grid().contains(lamp.getBlockPos().offset(offset)) ? describe(offset) : null;
	}

	/** Applies every entry of one batch, at most eight times per second. Entries are tables with
	 *  `x`, `y`, `z` offsets and any of `state` (1-6), `color` (dye name) or `clearColor` (true).
	 *  The newest batch wins for a cell already waiting to be applied. */
	@LuaFunction(mainThread = true)
	public final MethodResult setBatch(Map<?, ?> batch) {
		if (batch == null || batch.isEmpty()) {
			return MethodResult.of(false, "empty batch");
		}
		if (!(lamp.getLevel() instanceof ServerLevel level)) {
			return MethodResult.of(false, "no level");
		}
		BlockPos base = lamp.getBlockPos();
		Set<BlockPos> grid = new HashSet<>();
		for (BlockPos pos : grid()) {
			grid.add(pos.subtract(base));
		}
		if (grid.isEmpty()) {
			return MethodResult.of(false, "not part of a lamp grid");
		}
		Map<BlockPos, Change> parsed = new LinkedHashMap<>();
		for (Object raw : batch.values()) {
			if (!(raw instanceof Map<?, ?> entry)) {
				return MethodResult.of(false, "each entry must be a table");
			}
			if (!(entry.get("x") instanceof Number x) || !(entry.get("y") instanceof Number y)
					|| !(entry.get("z") instanceof Number z)) {
				return MethodResult.of(false, "each entry needs x, y and z");
			}
			BlockPos offset = new BlockPos(x.intValue(), y.intValue(), z.intValue());
			if (!grid.contains(offset)) {
				return MethodResult.of(false, "no lamp at " + offset.getX() + ", " + offset.getY() + ", " + offset.getZ());
			}
			ParsedChange change = parseChange(entry);
			if (change.error() != null) {
				return MethodResult.of(false, change.error());
			}
			if (change.change() == null) {
				continue;
			}
			parsed.put(offset, change.change());
		}
		if (parsed.isEmpty()) {
			return MethodResult.of(false, "no changes");
		}
		return queue(level, parsed);
	}

	/** Applies one change to every lamp in this grid. Same fields as a batch entry, but no
	 *  coordinates. Useful for big panels where every lamp should become the same colour or
	 *  layout without building a per-cell table. Goes through the same 8 Hz throttle. */
	@LuaFunction(mainThread = true)
	public final MethodResult setGrid(Map<?, ?> change) {
		if (change == null || change.isEmpty()) {
			return MethodResult.of(false, "empty change");
		}
		if (!(lamp.getLevel() instanceof ServerLevel level)) {
			return MethodResult.of(false, "no level");
		}
		ParsedChange parsed = parseChange(change);
		if (parsed.error() != null) {
			return MethodResult.of(false, parsed.error());
		}
		if (parsed.change() == null) {
			return MethodResult.of(false, "no changes");
		}
		List<BlockPos> positions = grid();
		if (positions.isEmpty()) {
			return MethodResult.of(false, "not part of a lamp grid");
		}
		BlockPos base = lamp.getBlockPos();
		Map<BlockPos, Change> changes = new LinkedHashMap<>(positions.size());
		for (BlockPos pos : positions) {
			changes.put(pos.subtract(base), parsed.change());
		}
		return queue(level, changes);
	}

	/** Clears the render override from every lamp in this grid. */
	@LuaFunction(mainThread = true)
	public final MethodResult clearGrid() {
		return setGrid(Map.of("clearColor", Boolean.TRUE));
	}

	private MethodResult queue(ServerLevel level, Map<BlockPos, Change> changes) {
		BatchState state = state();
		state.pending.putAll(changes);
		long wait = BATCH_INTERVAL_NANOS - (System.nanoTime() - state.lastNanos);
		if (wait <= 0) {
			apply(level, state);
		} else if (!state.scheduled) {
			state.scheduled = true;
			int ticks = (int) Math.max(1, (wait + TICK_NANOS - 1) / TICK_NANOS);
			level.getServer().tell(new TickTask(ticks, this::flush));
		}
		return MethodResult.of(true, changes.size());
	}

	private void flush() {
		BatchState state = state();
		state.scheduled = false;
		if (lamp.isRemoved() || !(lamp.getLevel() instanceof ServerLevel level)) {
			state.pending.clear();
			return;
		}
		apply(level, state);
	}

	private void apply(ServerLevel level, BatchState state) {
		state.lastNanos = System.nanoTime();
		if (state.pending.isEmpty()) {
			return;
		}
		BlockPos base = lamp.getBlockPos();
		Set<BlockPos> grid = new HashSet<>(LampGroups.of(level, base));
		for (Map.Entry<BlockPos, Change> entry : state.pending.entrySet()) {
			BlockPos pos = base.offset(entry.getKey());
			if (!grid.contains(pos)) {
				continue;
			}
			Change change = entry.getValue();
			BlockState current = level.getBlockState(pos);
			if (!(current.getBlock() instanceof FluxiteLampBlock)) {
				continue;
			}
			if (change.layout() != null && current.getValue(FluxiteLampBlock.CONFIG) != change.layout() - 1) {
				level.setBlock(pos, current.setValue(FluxiteLampBlock.CONFIG, change.layout() - 1), Block.UPDATE_CLIENTS);
			}
			if (level.getBlockEntity(pos) instanceof FluxiteLampBlockEntity be) {
				if (change.clearColor()) {
					be.setColorOverride(null);
				} else if (change.color() != null) {
					be.setColorOverride(change.color());
				}
			}
		}
		state.pending.clear();
	}

	private BatchState state() {
		return BATCHES.computeIfAbsent(lamp, key -> new BatchState());
	}

	private List<BlockPos> grid() {
		if (!(lamp.getLevel() instanceof ServerLevel level)) {
			return List.of();
		}
		List<BlockPos> grid = new ArrayList<>(LampGroups.of(level, lamp.getBlockPos()));
		grid.sort(Comparator.comparingInt((BlockPos pos) -> pos.getX())
				.thenComparingInt(BlockPos::getY)
				.thenComparingInt(BlockPos::getZ));
		return grid;
	}

	private Map<String, Object> describe(BlockPos offset) {
		Map<String, Object> entry = new LinkedHashMap<>();
		entry.put("x", offset.getX());
		entry.put("y", offset.getY());
		entry.put("z", offset.getZ());
		BlockPos pos = lamp.getBlockPos().offset(offset);
		BlockState state = lamp.getLevel() == null ? null : lamp.getLevel().getBlockState(pos);
		if (state != null && state.getBlock() instanceof FluxiteLampBlock) {
			entry.put("state", state.getValue(FluxiteLampBlock.CONFIG) + 1);
		}
		if (lamp.getLevel() != null && lamp.getLevel().getBlockEntity(pos) instanceof FluxiteLampBlockEntity be) {
			entry.put("color", be.getDisplayColor().getName());
			entry.put("base", be.getBlockColor().getName());
			entry.put("override", be.getColorOverride() != null);
		}
		return entry;
	}

	private static ParsedChange parseChange(Map<?, ?> entry) {
		Integer layout = null;
		if (entry.get("state") instanceof Number state) {
			int value = state.intValue();
			if (value < 1 || value > 6) {
				return new ParsedChange(null, "state must be 1-6");
			}
			layout = value;
		}
		DyeColor color = null;
		if (entry.get("color") instanceof String name) {
			color = dye(name);
			if (color == null) {
				return new ParsedChange(null, "unknown colour " + name);
			}
		}
		boolean clear = Boolean.TRUE.equals(entry.get("clearColor"));
		if (layout == null && color == null && !clear) {
			return new ParsedChange(null, null);
		}
		return new ParsedChange(new Change(layout, color, clear), null);
	}

	private record Change(@Nullable Integer layout, @Nullable DyeColor color, boolean clearColor) {
	}

	private record ParsedChange(@Nullable Change change, @Nullable String error) {
	}

	private static final class BatchState {
		private final Map<BlockPos, Change> pending = new LinkedHashMap<>();
		private long lastNanos;
		private boolean scheduled;
	}

	private static DyeColor dye(String name) {
		if (name == null) return null;
		return DyeColor.byName(name.toLowerCase(Locale.ROOT), null);
	}
}
