package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Lights each face of a light-blocking block's geo model from the cell that face looks into, like
 *  a regular block, so undersides do not glow with the sky light from above the block. */
final class CellLightVertexConsumer implements VertexConsumer {

    private final VertexConsumer wrapped;
    private final int[] lights;

    CellLightVertexConsumer(VertexConsumer wrapped, int[] lights) {
        this.wrapped = wrapped;
        this.lights = lights;
    }

    /** Packed light per {@link Direction#ordinal()}. A face looking into a light-blocking
     *  neighbour (always dark inside) borrows from below if that is open, otherwise from above. */
    static int[] faceLights(BlockEntity be, int fallback) {
        int[] lights = new int[Direction.values().length];
        Level level = be.getLevel();
        BlockPos pos = be.getBlockPos();
        for (Direction dir : Direction.values()) {
            if (level == null) {
                lights[dir.ordinal()] = fallback;
                continue;
            }
            BlockPos cell = pos.relative(dir);
            if (blocksLight(level, cell)) cell = blocksLight(level, pos.below()) ? pos.above() : pos.below();
            lights[dir.ordinal()] = LevelRenderer.getLightColor(level, cell);
        }
        return lights;
    }

    private static boolean blocksLight(Level level, BlockPos pos) {
        return level.getBlockState(pos).getLightBlock(level, pos) >= level.getMaxLightLevel();
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                          float nx, float ny, float nz) {
        // The normal is already in world space: block entity poses are only translated to the camera.
        this.wrapped.addVertex(x, y, z, color, u, v, overlay,
                this.lights[Direction.getNearest(nx, ny, nz).ordinal()], nx, ny, nz);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        this.wrapped.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        this.wrapped.setColor(red, green, blue, alpha);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        this.wrapped.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        this.wrapped.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        this.wrapped.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        this.wrapped.setNormal(x, y, z);
        return this;
    }
}
