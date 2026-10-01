package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** VertexConsumer passthrough that shifts every U/V texture coordinate by a fixed pixel amount
 *  (0..64 texture space). Used by the battery to slide the charge-bar sprite 16 -> 32 (u shift)
 *  and by the radiator/fin glow passes to sample the glow artwork that sits 16px below the base
 *  art on fluxiteblock.png (v shift). */
public final class UVShiftVertexConsumer implements VertexConsumer {

    private final VertexConsumer wrapped;
    private final float uShift;
    private final float vShift;

    public UVShiftVertexConsumer(VertexConsumer wrapped, float uShift, float vShift) {
        this.wrapped = wrapped;
        this.uShift = uShift;
        this.vShift = vShift;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        wrapped.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        wrapped.setColor(red, green, blue, alpha);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        wrapped.setUv(u + uShift, v + vShift);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        wrapped.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        wrapped.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        wrapped.setNormal(x, y, z);
        return this;
    }
}