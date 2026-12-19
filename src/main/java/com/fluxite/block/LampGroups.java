package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Connectivity for the lamp peripheral.
 *
 *  A grid is every fluxite lamp reachable from the base lamp through a shared block face,
 *  capped so a pathological build cannot stall the server. Results are cached per base lamp
 *  and dropped whenever a lamp is placed or broken, because those are the only events that
 *  can change membership. Truncated or partially loaded results are never cached.
 *
 *  Coordinates exposed to Lua are offsets from the base lamp, so adding or removing a lamp
 *  never shifts the coordinates of the rest of the grid. */
public final class LampGroups {

	public static final int MAX_LAMPS = 256;

	private static final int MAX_CACHED = 32;
	private static final Map<ResourceKey<Level>, Integer> VERSIONS = new ConcurrentHashMap<>();
	private static final Map<Key, Cache> CACHES = new ConcurrentHashMap<>();

	private LampGroups() {
	}

	public static void invalidate(Level level) {
		VERSIONS.merge(level.dimension(), 1, Integer::sum);
	}

	public static List<BlockPos> of(Level level, BlockPos base) {
		int version = VERSIONS.getOrDefault(level.dimension(), 0);
		Key key = new Key(level.dimension(), base.immutable());
		Cache cache = CACHES.get(key);
		if (cache != null && cache.version == version) {
			return cache.positions;
		}
		Result result = collect(level, base);
		if (result.complete && !result.positions.isEmpty()) {
			if (CACHES.size() > MAX_CACHED) {
				CACHES.clear();
			}
			CACHES.put(key, new Cache(version, result.positions));
		}
		return result.positions;
	}

	private static Result collect(Level level, BlockPos base) {
		BlockState origin = level.getBlockState(base);
		if (!(origin.getBlock() instanceof FluxiteLampBlock)) {
			return new Result(List.of(), true);
		}
		List<BlockPos> found = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		seen.add(base);
		queue.add(base);
		boolean complete = true;
		while (!queue.isEmpty()) {
			if (found.size() >= MAX_LAMPS) {
				complete = false;
				break;
			}
			BlockPos pos = queue.poll();
			found.add(pos);
			for (Direction direction : Direction.values()) {
				BlockPos next = pos.relative(direction);
				if (!seen.add(next)) {
					continue;
				}
				if (!level.hasChunkAt(next)) {
					complete = false;
					continue;
				}
				if (level.getBlockState(next).getBlock() instanceof FluxiteLampBlock) {
					queue.add(next);
				}
			}
		}
		return new Result(List.copyOf(found), complete);
	}

	private record Key(ResourceKey<Level> dimension, BlockPos base) {
	}

	private record Cache(int version, List<BlockPos> positions) {
	}

	private record Result(List<BlockPos> positions, boolean complete) {
	}
}
