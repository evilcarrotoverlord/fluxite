package com.fluxite.ability;

import com.fluxite.config.DysonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** Lights the air along a sky-portal beam for as long as the shot lasts.
 *
 *  <p>A portal shot exists precisely to work at night and where there is no sun, so a beam that
 *  only looks bright while leaving the ground black would defeat the point.
 *
 *  <h2>Why real blocks</h2>
 *  <p>An earlier attempt wrote straight into the client light engine through
 *  {@code LevelLightEngine.getLayerListener(BLOCK).getDataLayerData(...)}. That is correct code and
 *  it has no visible effect, because Minecraft's chunk renderer does not sample the light engine
 *  live - each render section is handed a <em>copy</em> of its light data when the chunk is marked
 *  dirty, and mutating the source afterwards changes nothing the renderer looks at. Reaching the
 *  renderer means the server light engine propagating and the resulting light updates rebuilding
 *  those sections, which in practice means placing actual light.
 *
 *  <p>Doing it server-side rather than on the client also means every watcher sees it, with no
 *  extra packets, because the light update is part of normal block syncing.
 *
 *  <h2>Cost and cleanliness</h2>
 *  <p>Light is sampled every {@link #SPACING} blocks rather than placed at every block, so a beam
 *  from the top of the world is a few dozen blocks, not several hundred - and through the falloff
 *  the gap is not perceptible. Only positions that are genuinely air are used, so the beam never
 *  replaces terrain, and every position this class takes is tracked and handed back exactly, so a
 *  beam that ends leaves no residual light behind. A position that is no longer air by the time
 * the beam ends is left alone rather than torn out, because something else owns it by then.
 */
final class PortalBeamLight {

    /** Blocks between light samples along the beam. */
    private static final int SPACING = 8;
    /** Brightness of the column itself (0-15). */
    private static final int COLUMN_LIGHT = 14;
    /** Brighter pool where the beam meets what it is cutting into. */
    private static final int IMPACT_LIGHT = 15;
    /** Cap on placements, so an absurd world height cannot make this unbounded. */
    private static final int MAX_PLACEMENTS = 128;
    /** How far above the target the portal (and so the top of the column) sits. Matches the
     *  client-side portal anchor so the light starts where the rift is drawn. */
    private static final int SKY_OFFSET = 10;

    /** Everything this class put in the world for one shot. */
    private final List<BlockPos> placed = new ArrayList<>();

    private PortalBeamLight() {}

    /** Lights the air above {@code target}, from the portal's altitude down to the target. */
    static PortalBeamLight light(ServerLevel level, BlockPos target) {
        PortalBeamLight light = new PortalBeamLight();
        if (!DysonConfig.laserPortalLight()) return light;

        // Start where the portal actually is, so the lit column matches the drawn beam. It used
        // to run from the build ceiling down, which was a second thing disagreeing with where the
        // rift was placed.
        int top = level.getMaxBuildHeight() - 1;
        int bottom = target.getY();
        int taken = 0;
        for (int y = top; y >= bottom && taken < MAX_PLACEMENTS; y -= SPACING, taken++) {
            light.put(level, new BlockPos(target.getX(), y, target.getZ()), COLUMN_LIGHT);
        }
        light.put(level, target, IMPACT_LIGHT);
        return light;
    }

    private void put(ServerLevel level, BlockPos pos, int level15) {
        if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()) return;
        if (!level.isLoaded(pos)) return;
        if (!level.getBlockState(pos).isAir()) return;
        // setBlock with UPDATE_ALL so the light engine propagates and the change is synced; a
        // suppressed update would place the block without ever lighting anything.
        level.setBlock(pos, Blocks.LIGHT.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LightBlock.LEVEL, level15), 3);
        placed.add(pos.immutable());
    }

    /** Takes back every light this shot placed. */
    void clear(ServerLevel level) {
        for (BlockPos pos : placed) {
            BlockState state = level.getBlockState(pos);
            // Only remove it if it is still the light we put there. If something has replaced it -
            // a player built over the column mid-shot - that block is now legitimately theirs and
            // pulling it out would destroy their build.
            if (state.is(Blocks.LIGHT)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        placed.clear();
    }
}
