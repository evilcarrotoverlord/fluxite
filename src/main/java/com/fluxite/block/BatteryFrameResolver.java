package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Resolves which frame bones a battery block shows. A bone is visible only while all of the faces
 * meeting at that edge or corner are exposed, so a solid run of batteries (1x1x1, 1x1x2, 2x2x2,
 * 3x3x2, 1x3x3, or any larger cuboid) keeps its outer cage and hides every shared internal seam.
 */
public final class BatteryFrameResolver {

	public record Frame(int edges, int corners) {
		public boolean edgeVisible(int index) {
			return (edges & (1 << index)) != 0;
		}

		public boolean cornerVisible(int index) {
			return (corners & (1 << index)) != 0;
		}
	}

	public static final int ALL_EDGES = (1 << 12) - 1;
	public static final int ALL_CORNERS = (1 << 8) - 1;

	public static final String[] EDGE_BONES = {
			"edge_north_bottom",
			"edge_south_bottom",
			"edge_north_top",
			"edge_west_top",
			"edge_west_bottom",
			"edge_south_top",
			"edge_east_top",
			"edge_east_bottom",
			"edge_north_east",
			"edge_south_east",
			"edge_north_west",
			"edge_south_west"
	};

	public static final Direction[][] EDGE_FACES = {
			{Direction.NORTH, Direction.DOWN},
			{Direction.SOUTH, Direction.DOWN},
			{Direction.NORTH, Direction.UP},
			{Direction.WEST, Direction.UP},
			{Direction.WEST, Direction.DOWN},
			{Direction.SOUTH, Direction.UP},
			{Direction.EAST, Direction.UP},
			{Direction.EAST, Direction.DOWN},
			{Direction.NORTH, Direction.EAST},
			{Direction.SOUTH, Direction.EAST},
			{Direction.NORTH, Direction.WEST},
			{Direction.SOUTH, Direction.WEST}
	};

	public static final String[] CORNER_BONES = {
			"corner_top_north_east",
			"corner_bottom_north_east",
			"corner_top_north_west",
			"corner_bottom_north_west",
			"corner_top_south_east",
			"corner_bottom_south_east",
			"corner_top_south_west",
			"corner_bottom_south_west"
	};

	public static final Direction[][] CORNER_FACES = {
			{Direction.UP, Direction.NORTH, Direction.EAST},
			{Direction.DOWN, Direction.NORTH, Direction.EAST},
			{Direction.UP, Direction.NORTH, Direction.WEST},
			{Direction.DOWN, Direction.NORTH, Direction.WEST},
			{Direction.UP, Direction.SOUTH, Direction.EAST},
			{Direction.DOWN, Direction.SOUTH, Direction.EAST},
			{Direction.UP, Direction.SOUTH, Direction.WEST},
			{Direction.DOWN, Direction.SOUTH, Direction.WEST}
	};

	private BatteryFrameResolver() {
	}

	public static Frame resolve(BlockGetter level, BlockPos pos) {
		int edges = 0;
		int corners = 0;
		for (int i = 0; i < EDGE_FACES.length; i++) {
			if (isExposed(level, pos, EDGE_FACES[i])) edges |= 1 << i;
		}
		for (int i = 0; i < CORNER_FACES.length; i++) {
			if (isExposed(level, pos, CORNER_FACES[i])) corners |= 1 << i;
		}
		return new Frame(edges, corners);
	}

	public static void refreshSelfAndNeighbors(Level level, BlockPos pos) {
		if (level == null || level.isClientSide) return;
		if (level.getBlockEntity(pos) instanceof FluxiteBatteryBlockEntity battery) {
			battery.refreshFrame();
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			cursor.setWithOffset(pos, direction);
			if (level.getBlockEntity(cursor) instanceof FluxiteBatteryBlockEntity battery) {
				battery.refreshFrame();
			}
		}
	}

	private static boolean isExposed(BlockGetter level, BlockPos pos, Direction[] faces) {
		for (Direction face : faces) {
			if (isBattery(level, pos.relative(face))) return false;
		}
		return true;
	}

	private static boolean isBattery(BlockGetter level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getBlock() instanceof FluxiteBatteryBlock;
	}
}
