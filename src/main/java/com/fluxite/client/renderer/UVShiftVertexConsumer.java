package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** VertexConsumer passthrough that shifts every U/V texture coordinate by a fixed amount
 *  (0..1 texture space). Optionally only shifts vertices whose original V falls in [vMin, vMax]. */
public final class UVShiftVertexConsumer implements VertexConsumer {

    private final VertexConsumer wrapped;
    private final float uShift;
    private final float vShift;
    private final float vMin;
    private final float vMax;

    public UVShiftVertexConsumer(VertexConsumer wrapped, float uShift, float vShift) {
        this(wrapped, uShift, vShift, 0f, 1f);
    }

    public UVShiftVertexConsumer(VertexConsumer wrapped, float uShift, float vShift, float vMin, float vMax) {
        this.wrapped = wrapped;
        this.uShift = uShift;
        this.vShift = vShift;
        this.vMin = vMin;
        this.vMax = vMax;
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
        if (v >= vMin && v <= vMax) {
            wrapped.setUv(u + uShift, v + vShift);
        } else {
            wrapped.setUv(u, v);
        }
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