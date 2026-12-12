package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Quad-aware pass-through for the battery charge bar. GeckoLib bakes UVs as 0..1 fractions
 * (authored pixels / 64), so the strip is rebuilt in the same space. The four vertices of a quad
 * are buffered together, then mapped from their transformed positions across a 16px-wide window on
 * the authored u 16..48 artwork: the window starts at u 16 (empty) and slides to u 32 (full) at
 * v 16..19. Ignoring the authored UV winding means negative uv_size and the cube's
 * [180, 0, -90] rotation cannot clip, mirror or misalign one side of the bar.
 */
final class ChargeBarUvConsumer implements VertexConsumer {

	private static final float TEXTURE_SIZE = 64.0f;
	/** UVs are 0..1; these are the authored pixel bounds converted to that space. */
	private static final float STRIP_U = 16.0f / TEXTURE_SIZE;
	private static final float STRIP_V = 16.0f / TEXTURE_SIZE;
	private static final float STRIP_WIDTH = 16.0f / TEXTURE_SIZE;
	private static final float STRIP_HEIGHT = 3.0f / TEXTURE_SIZE;
	private static final float STRIP_V_MIN = (16.0f - 0.5f) / TEXTURE_SIZE;
	private static final float STRIP_V_MAX = (19.0f + 0.5f) / TEXTURE_SIZE;
	private static final float STRIP_MIN_U_SPAN = 8.0f / TEXTURE_SIZE;

	private final VertexConsumer wrapped;
	private final float fill;

	private final float[] x = new float[4];
	private final float[] y = new float[4];
	private final float[] z = new float[4];
	private final int[] red = new int[4];
	private final int[] green = new int[4];
	private final int[] blue = new int[4];
	private final int[] alpha = new int[4];
	private final float[] u = new float[4];
	private final float[] v = new float[4];
	private final int[] uv1U = new int[4];
	private final int[] uv1V = new int[4];
	private final int[] uv2U = new int[4];
	private final int[] uv2V = new int[4];
	private final float[] normalX = new float[4];
	private final float[] normalY = new float[4];
	private final float[] normalZ = new float[4];

	private int count;
	private int current;

	ChargeBarUvConsumer(VertexConsumer wrapped, float fill) {
		this.wrapped = wrapped;
		this.fill = Math.max(0.0f, Math.min(1.0f, fill));
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		if (count == 4) flush();
		current = count++;
		this.x[current] = x;
		this.y[current] = y;
		this.z[current] = z;
		return this;
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		this.red[current] = red;
		this.green[current] = green;
		this.blue[current] = blue;
		this.alpha[current] = alpha;
		return this;
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		this.u[current] = u;
		this.v[current] = v;
		return this;
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		uv1U[current] = u;
		uv1V[current] = v;
		return this;
	}

	@Override
	public VertexConsumer setUv2(int u, int v) {
		uv2U[current] = u;
		uv2V[current] = v;
		return this;
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		normalX[current] = x;
		normalY[current] = y;
		normalZ[current] = z;
		return this;
	}

	void finish() {
		if (count == 4) flush();
	}

	private void flush() {
		if (count < 4) {
			count = 0;
			return;
		}

		if (isStrip()) rebuildStrip();

		for (int i = 0; i < 4; i++) {
			wrapped.addVertex(x[i], y[i], z[i]);
			wrapped.setColor(red[i], green[i], blue[i], alpha[i]);
			wrapped.setUv(u[i], v[i]);
			wrapped.setUv1(uv1U[i], uv1V[i]);
			wrapped.setUv2(uv2U[i], uv2V[i]);
			wrapped.setNormal(normalX[i], normalY[i], normalZ[i]);
		}
		count = 0;
	}

	private boolean isStrip() {
		float minV = min(v);
		float maxV = max(v);
		return minV >= STRIP_V_MIN && maxV <= STRIP_V_MAX && max(u) - min(u) >= STRIP_MIN_U_SPAN;
	}

	/**
	 * Rebuilds the strip in place from the transformed vertices. Side faces scroll along world -Y
	 * so all four sides fill from the bottom upwards; the horizontal end caps scroll along X.
	 */
	private void rebuildStrip() {
		float nx = (y[1] - y[0]) * (z[2] - z[0]) - (z[1] - z[0]) * (y[2] - y[0]);
		float ny = (z[1] - z[0]) * (x[2] - x[0]) - (x[1] - x[0]) * (z[2] - z[0]);
		float nz = (x[1] - x[0]) * (y[2] - y[0]) - (y[1] - y[0]) * (x[2] - x[0]);
		float ax = Math.abs(nx);
		float ay = Math.abs(ny);
		float az = Math.abs(nz);

		int axis;
		if (ay >= ax && ay >= az) {
			axis = 0;
		} else if (ax >= az) {
			axis = 1;
		} else {
			axis = 2;
		}

		float minUCoord = Float.POSITIVE_INFINITY;
		float maxUCoord = Float.NEGATIVE_INFINITY;
		float minVCoord = Float.POSITIVE_INFINITY;
		float maxVCoord = Float.NEGATIVE_INFINITY;
		for (int i = 0; i < 4; i++) {
			float uCoord = uCoord(axis, i);
			float vCoord = vCoord(axis, i);
			minUCoord = Math.min(minUCoord, uCoord);
			maxUCoord = Math.max(maxUCoord, uCoord);
			minVCoord = Math.min(minVCoord, vCoord);
			maxVCoord = Math.max(maxVCoord, vCoord);
		}

		float uRange = maxUCoord - minUCoord;
		float vRange = maxVCoord - minVCoord;
		float startU = STRIP_U + fill * STRIP_WIDTH;
		for (int i = 0; i < 4; i++) {
			float tu = uRange > 0.0001f ? (uCoord(axis, i) - minUCoord) / uRange : 0.0f;
			float tv = vRange > 0.0001f ? (vCoord(axis, i) - minVCoord) / vRange : 0.0f;
			u[i] = startU + tu * STRIP_WIDTH;
			v[i] = STRIP_V + tv * STRIP_HEIGHT;
		}
	}

	private float uCoord(int axis, int index) {
		return axis == 0 ? x[index] : -y[index];
	}

	private float vCoord(int axis, int index) {
		return axis == 2 ? x[index] : z[index];
	}

	private static float min(float[] values) {
		float result = values[0];
		for (int i = 1; i < values.length; i++) result = Math.min(result, values[i]);
		return result;
	}

	private static float max(float[] values) {
		float result = values[0];
		for (int i = 1; i < values.length; i++) result = Math.max(result, values[i]);
		return result;
	}
}
