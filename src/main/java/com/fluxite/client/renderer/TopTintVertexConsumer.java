package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Buffers one quad and tints only the model's top-facing quads (normal aligns with local +Y). */
final class TopTintVertexConsumer implements VertexConsumer {
	private final VertexConsumer w;
	private final int tr, tg, tb, ta;
	private final float upX, upY, upZ;
	private final float[] x = new float[4], y = new float[4], z = new float[4];
	private final int[] r = new int[4], g = new int[4], b = new int[4], a = new int[4];
	private final float[] u = new float[4], v = new float[4];
	private final int[] ou = new int[4], ov = new int[4], lu = new int[4], lv = new int[4];
	private final float[] nx = new float[4], ny = new float[4], nz = new float[4];
	private final boolean[] hc = new boolean[4], ho = new boolean[4], hl = new boolean[4], hn = new boolean[4];
	private int n = 0;

	TopTintVertexConsumer(VertexConsumer wrapped, int tintArgb, Matrix3f normalMatrix) {
		this.w = wrapped;
		this.ta = (tintArgb >>> 24) & 0xFF;
		this.tr = (tintArgb >>> 16) & 0xFF;
		this.tg = (tintArgb >>> 8) & 0xFF;
		this.tb = tintArgb & 0xFF;
		Vector3f up = normalMatrix.transform(new Vector3f(0f, 1f, 0f));
		this.upX = up.x; this.upY = up.y; this.upZ = up.z;
	}

	@Override
	public VertexConsumer addVertex(float px, float py, float pz) {
		if (n == 4) emit();
		int i = n++;
		x[i] = px; y[i] = py; z[i] = pz;
		r[i] = g[i] = b[i] = a[i] = 255;
		u[i] = v[i] = 0f;
		ou[i] = ov[i] = lu[i] = lv[i] = 0;
		nx[i] = 0f; ny[i] = 1f; nz[i] = 0f;
		hc[i] = ho[i] = hl[i] = hn[i] = false;
		return this;
	}

	@Override public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		int i = Math.max(0, n - 1); r[i] = red; g[i] = green; b[i] = blue; a[i] = alpha; hc[i] = true; return this;
	}
	@Override public VertexConsumer setUv(float uu, float vv) { int i = Math.max(0, n - 1); u[i] = uu; v[i] = vv; return this; }
	@Override public VertexConsumer setUv1(int u1, int v1) { int i = Math.max(0, n - 1); ou[i] = u1; ov[i] = v1; ho[i] = true; return this; }
	@Override public VertexConsumer setUv2(int u2, int v2) { int i = Math.max(0, n - 1); lu[i] = u2; lv[i] = v2; hl[i] = true; return this; }
	@Override public VertexConsumer setNormal(float nnx, float nny, float nnz) {
		int i = Math.max(0, n - 1); nx[i] = nnx; ny[i] = nny; nz[i] = nnz; hn[i] = true; return this;
	}

	private static int mul(int c, int t) { return (c * t) / 255; }

	private void emit() {
		if (n == 0) return;
		float ax = 0f, ay = 0f, az = 0f;
		for (int i = 0; i < n; i++) { ax += nx[i]; ay += ny[i]; az += nz[i]; }
		float len = (float) Math.sqrt(ax * ax + ay * ay + az * az);
		boolean top = false;
		if (len > 1.0e-4f) {
			float dot = (ax / len) * upX + (ay / len) * upY + (az / len) * upZ;
			top = dot > 0.8f;
		}
		for (int i = 0; i < n; i++) {
			w.addVertex(x[i], y[i], z[i]);
			if (hc[i]) {
				int cr = r[i], cg = g[i], cb = b[i], ca = a[i];
				if (top) { cr = mul(cr, tr); cg = mul(cg, tg); cb = mul(cb, tb); ca = mul(ca, ta); }
				w.setColor(cr, cg, cb, ca);
			}
			w.setUv(u[i], v[i]);
			if (ho[i]) w.setUv1(ou[i], ov[i]);
			if (hl[i]) w.setUv2(lu[i], lv[i]);
			if (hn[i]) w.setNormal(nx[i], ny[i], nz[i]);
		}
		n = 0;
	}

	@Override
	public void addVertex(float px, float py, float pz, int color, float uu, float vv, int overlay, int light, float nnx, float nny, float nnz) {
		addVertex(px, py, pz).setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, (color >>> 24) & 0xFF)
				.setUv(uu, vv).setUv1(overlay & 0xFFFF, (overlay >>> 16) & 0xFFFF)
				.setUv2(light & 0xFFFF, (light >>> 16) & 0xFFFF).setNormal(nnx, nny, nnz);
		emit();
	}
}
