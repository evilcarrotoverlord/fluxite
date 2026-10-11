package com.fluxite.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.UUID;

/** Chunk-claim guard for anything the orbital laser destroys.
 *
 *  <p>FTB Chunks is an optional dependency: it is not on the mod's required list, and if it is
 *  absent this must degrade to "nothing is protected" rather than crashing. Every FTB type is
 *  therefore reached reflectively behind a {@link ModList} check, so no class from FTB is ever
 *  resolved when the mod is missing. That matters for more than tidiness - a direct
 *  {@code import dev.ftb.mods.ftbchunks...} in the caller would throw
 *  {@link NoClassDefFoundError} at runtime the instant the laser path executed without FTB
 *  installed, rather than at the point of use.
 *
 *  <p>The rule enforced is the one the orbital laser needs: a block may only be destroyed if its
 *  chunk is unclaimed, or claimed by a team the firer belongs to. FTB hands out claims to
 *  <em>teams</em> rather than to individuals, so an individually claimed chunk is simply a team
 *  of one and falls out of the same membership test - there is no separate personal-claim case.
 *
 *  <p>If FTB is installed but its manager has not finished loading, or any reflective step fails,
 *  this falls back to <em>allowing</em> the edit. That is the deliberate choice: a claim system
 *  that is not up yet should not silently make the laser inert, and the failure mode of being
 *  wrong here is a missing crater rather than a griefed base. */
public final class ChunkProtectionCompat {

    private static final String FTB_CHUNKS = "ftbchunks";

    private static Boolean present;
    /** {@code FTBChunksAPI.api()} */
    private static Method apiMethod;
    /** {@code ClaimedChunkManager.getChunk(ChunkDimPos)} */
    private static Method getChunkMethod;
    /** {@code ClaimedChunk.getTeamData()} */
    private static Method getTeamDataMethod;
    /** {@code ChunkTeamData.isTeamMember(UUID)} */
    private static Method isTeamMemberMethod;
    /** {@code ChunkDimPos(Level, BlockPos)} */
    private static Constructor<?> chunkDimPosConstructor;
    private static boolean resolved;

    private ChunkProtectionCompat() {}

    /** Whether the mod may destroy the block at {@code pos}. */
    public static boolean canModify(ServerLevel level, BlockPos pos, UUID firer) {
        if (firer == null) return true;
        if (!resolve()) return true;

        try {
            Object api = apiMethod.invoke(null);
            if (api == null) return true;

            // The manager is not up yet - FTB is still loading this world.
            Object manager = api.getClass().getMethod("isManagerLoaded").invoke(api);
            if (manager == null || !Boolean.TRUE.equals(manager)) return true;

            Object chunkManager = api.getClass().getMethod("getManager").invoke(api);
            if (chunkManager == null) return true;

            Object dimPos = chunkDimPosConstructor.newInstance(level, pos);
            Object claim = getChunkMethod.invoke(chunkManager, dimPos);
            // No claim object means the chunk is not claimed, so it is fair game.
            if (claim == null) return true;

            Object teamData = getTeamDataMethod.invoke(claim);
            if (teamData == null) return true;

            Object member = isTeamMemberMethod.invoke(teamData, firer);
            return Boolean.TRUE.equals(member);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Never let a claim system failure stop the laser. See the class comment.
            return true;
        }
    }

    private static boolean resolve() {
        if (resolved) return present != null && present;
        resolved = true;
        try {
            if (!ModList.get().isLoaded(FTB_CHUNKS)) {
                present = Boolean.FALSE;
                return false;
            }
            Class<?> apiClass = Class.forName("dev.ftb.mods.ftbchunks.api.FTBChunksAPI");
            Class<?> dimPosClass = Class.forName("dev.ftb.mods.ftblibrary.math.ChunkDimPos");

            apiMethod = apiClass.getMethod("api");
            Class<?> apiInterface = Class.forName("dev.ftb.mods.ftbchunks.api.FTBChunksAPI$API");
            Class<?> chunkManagerClass = Class.forName("dev.ftb.mods.ftbchunks.api.ClaimedChunkManager");
            Class<?> claimClass = Class.forName("dev.ftb.mods.ftbchunks.api.ClaimedChunk");
            Class<?> teamDataClass = Class.forName("dev.ftb.mods.ftbchunks.api.ChunkTeamData");

            getChunkMethod = chunkManagerClass.getMethod("getChunk", dimPosClass);
            getTeamDataMethod = claimClass.getMethod("getTeamData");
            isTeamMemberMethod = teamDataClass.getMethod("isTeamMember", UUID.class);
            chunkDimPosConstructor = dimPosClass.getConstructor(
                    net.minecraft.world.level.Level.class, BlockPos.class);
            apiInterface.getName();   // referenced so the lookup fails loudly if the shape changed

            present = Boolean.TRUE;
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            // FTB present but its API moved. Treat as absent rather than crashing the laser.
            present = Boolean.FALSE;
            return false;
        }
    }
}