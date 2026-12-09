package com.fluxite.block;

import net.minecraft.core.Direction;

import java.util.Arrays;

/**
 * Orientation maths for the fluxite lamp. A lamp can sit in any of the 24 ways a cube can be turned,
 * which a lone FACING (6 values) can't describe, so the block state is FACING + SPIN:
 *
 *   FACING = the world direction the model's front (model-north, -Z) points at
 *   SPIN   = extra roll about that front axis, in quarter turns (0..3)
 *
 * The model is placed in the world by   R = Ry(yaw) * Rx(pitch) * Rz(spin)   (exactly the order the
 * renderer multiplies them onto the PoseStack). Clicking a face turns the whole block as a rigid body
 * by 90 degrees about that face's axis, clockwise as seen from outside the face:   R' = G * R.
 * Then (FACING', SPIN') is read back out of R'. Everything is exact integer maths - no floats, no drift.
 *
 * Matrices are row-major int[9], acting on column vectors (x, y, z), right-handed, with the same sign
 * convention as Mojang's Axis.XP / YP / ZP (what the renderer uses).
 */
public final class LampOrientation {

	private LampOrientation() {
	}

	/** One of the 24 orientations. */
	public record State(Direction facing, int spin) {
	}

	/** Right-handed rotation by quarterTurns * 90 degrees about the given axis. */
	public static int[] rot(Direction.Axis axis, int quarterTurns) {
		int q = Math.floorMod(quarterTurns, 4);
		int c = q == 0 ? 1 : q == 2 ? -1 : 0;
		int s = q == 1 ? 1 : q == 3 ? -1 : 0;
		return switch (axis) {
			case X -> new int[]{1, 0, 0, 0, c, -s, 0, s, c};
			case Y -> new int[]{c, 0, s, 0, 1, 0, -s, 0, c};
			case Z -> new int[]{c, -s, 0, s, c, 0, 0, 0, 1};
		};
	}

	/** Yaw (about Y) in quarter turns that takes model-north onto a horizontal facing; 0 for UP/DOWN. */
	public static int yawQuarters(Direction facing) {
		return switch (facing) {
			case SOUTH -> 2;
			case WEST -> 1;
			case EAST -> 3;
			default -> 0;
		};
	}

	/** Pitch (about X) in quarter turns that takes model-north onto UP/DOWN; 0 for horizontal facings. */
	public static int pitchQuarters(Direction facing) {
		return switch (facing) {
			case UP -> 1;
			case DOWN -> 3;
			default -> 0;
		};
	}

	/** Model -> world matrix for a state. */
	public static int[] matrix(Direction facing, int spin) {
		int[] yawPitch = mul(rot(Direction.Axis.Y, yawQuarters(facing)), rot(Direction.Axis.X, pitchQuarters(facing)));
		return mul(yawPitch, rot(Direction.Axis.Z, spin));
	}

	/**
	 * Turn the lamp 90 degrees about the clicked face, clockwise as seen from outside that face
	 * (or anticlockwise when reverse is set).
	 */
	public static State rotateAroundFace(Direction facing, int spin, Direction clickedFace, boolean reverse) {
		// Clockwise seen from outside = -90 degrees about the outward normal (right-hand rule).
		// For a negative-side face (NORTH, WEST, DOWN) that is +90 about the positive axis.
		int quarter = clickedFace.getAxisDirection() == Direction.AxisDirection.POSITIVE ? -1 : 1;
		if (reverse) quarter = -quarter;
		return transform(facing, spin, rot(clickedFace.getAxis(), quarter));
	}

	/** Apply a world-space quarter-turn rotation matrix to a state. */
	public static State transform(Direction facing, int spin, int[] world) {
		int[] m = mul(world, matrix(facing, spin));
		Direction newFacing = apply(m, Direction.NORTH);
		for (int k = 0; k < 4; k++) {
			if (Arrays.equals(matrix(newFacing, k), m)) {
				return new State(newFacing, k);
			}
		}
		throw new IllegalStateException("Not a cube orientation: " + Arrays.toString(m));
	}

	private static Direction apply(int[] m, Direction d) {
		int x = d.getStepX(), y = d.getStepY(), z = d.getStepZ();
		return Direction.fromDelta(
				m[0] * x + m[1] * y + m[2] * z,
				m[3] * x + m[4] * y + m[5] * z,
				m[6] * x + m[7] * y + m[8] * z);
	}

	private static int[] mul(int[] a, int[] b) {
		int[] r = new int[9];
		for (int i = 0; i < 3; i++) {
			for (int j = 0; j < 3; j++) {
				int s = 0;
				for (int k = 0; k < 3; k++) s += a[i * 3 + k] * b[k * 3 + j];
				r[i * 3 + j] = s;
			}
		}
		return r;
	}
}
