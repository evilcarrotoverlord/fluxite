package com.fluxite.client.renderer;

import com.fluxite.block.DysonTerminalBlockEntity;
import com.fluxite.client.DysonSphereRenderer;
import com.fluxite.client.model.DysonTerminalModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public class DysonTerminalBlockEntityRenderer extends GeoBlockRenderer<DysonTerminalBlockEntity> {
	private static final String MATRIX_BONE = "matrix";
	// Side LED strips are 4 stacked sections at V bases 20,23,26,29 (3px each).
	// Each section loops independently through 20,23,26,29,32 starting at its own base.
	private static final float[] LOOP = {20f, 23f, 26f, 29f, 32f};
	private static final int TICKS_PER_FRAME = 6;

	public DysonTerminalBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		super(new DysonTerminalModel());
	}

	@Override
	public void render(DysonTerminalBlockEntity animatable, float partialTick, PoseStack poseStack,
					   MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
		if (!animatable.hologram) return;
		if (!(bufferSource instanceof MultiBufferSource.BufferSource bufferSrc)) return;
		Level level = animatable.getLevel();
		float gameTimeT = (level == null ? 0L : level.getGameTime()) + partialTick;
		poseStack.pushPose();
		poseStack.translate(0.5, 1.65 - 7.0 / 16.0, 0.5);
		DysonSphereRenderer.renderHologram(poseStack, bufferSrc, gameTimeT, level == null ? 0L : level.getDayTime());
		poseStack.popPose();
	}

	@Override
	public void renderRecursively(PoseStack poseStack, DysonTerminalBlockEntity animatable, GeoBone bone,
								  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
								  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
								  int renderColor) {
		if (MATRIX_BONE.equals(bone.getName()) && !isReRender) {
			MatrixUvConsumer shifted = new MatrixUvConsumer(bufferSource.getBuffer(renderType), step(animatable));
			super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, shifted,
					isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, renderColor);
			shifted.flush();
			return;
		}
		super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
				isReRender, partialTick, packedLight, packedOverlay, renderColor);
	}

	private static int step(DysonTerminalBlockEntity animatable) {
		Level level = animatable.getLevel();
		long time = level == null ? 0L : level.getGameTime();
		return (int) ((time / TICKS_PER_FRAME) % LOOP.length);
	}

	/** Buffers one quad so all 4 vertices share the same section shift (prevents UV warping). */
	private static final class MatrixUvConsumer implements VertexConsumer {
		private final VertexConsumer w;
		private final int step;
		private final float[] x = new float[4], y = new float[4], z = new float[4];
		private final int[] r = new int[4], g = new int[4], b = new int[4], a = new int[4];
		private final float[] u = new float[4], v = new float[4];
		private final int[] ou = new int[4], ov = new int[4], lu = new int[4], lv = new int[4];
		private final float[] nx = new float[4], ny = new float[4], nz = new float[4];
		private final boolean[] hc = new boolean[4], ho = new boolean[4], hl = new boolean[4], hn = new boolean[4];
		private int n = 0;

		private MatrixUvConsumer(VertexConsumer wrapped, int step) {
			this.w = wrapped;
			this.step = step;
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

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			int i = Math.max(0, n - 1);
			r[i] = red; g[i] = green; b[i] = blue; a[i] = alpha; hc[i] = true;
			return this;
		}

		@Override
		public VertexConsumer setUv(float uu, float vv) {
			int i = Math.max(0, n - 1);
			u[i] = uu; v[i] = vv;
			return this;
		}

		@Override
		public VertexConsumer setUv1(int uu, int vv) {
			int i = Math.max(0, n - 1);
			ou[i] = uu; ov[i] = vv; ho[i] = true;
			return this;
		}

		@Override
		public VertexConsumer setUv2(int uu, int vv) {
			int i = Math.max(0, n - 1);
			lu[i] = uu; lv[i] = vv; hl[i] = true;
			return this;
		}

		@Override
		public VertexConsumer setNormal(float pnx, float pny, float pnz) {
			int i = Math.max(0, n - 1);
			nx[i] = pnx; ny[i] = pny; nz[i] = pnz; hn[i] = true;
			return this;
		}

		void flush() {
			if (n > 0) emit();
		}

		private void emit() {
			float minV = v[0], maxV = v[0];
			for (int j = 1; j < n; j++) {
				if (v[j] < minV) minV = v[j];
				if (v[j] > maxV) maxV = v[j];
			}
			float shift = 0f;
			float minVpx = minV * 64f;
			float maxVpx = maxV * 64f;
			// Only side LED strips (V 20..32). Top/bottom faces use tiny UVs near 0.
			if (minVpx >= 19f && maxVpx <= 33f) {
				int section = Math.max(0, Math.min(3, Math.round((minVpx - 20f) / 3f)));
				float base = 20f + section * 3f;
				float frame = LOOP[(section + step) % LOOP.length];
				shift = (frame - base) / 64f;
			}
			for (int j = 0; j < n; j++) {
				w.addVertex(x[j], y[j], z[j]);
				w.setColor(r[j], g[j], b[j], a[j]);
				w.setUv(u[j], v[j] + shift);
				if (ho[j]) w.setUv1(ou[j], ov[j]);
				if (hl[j]) w.setUv2(lu[j], lv[j]);
				if (hn[j]) w.setNormal(nx[j], ny[j], nz[j]);
			}
			n = 0;
		}
	}
}
