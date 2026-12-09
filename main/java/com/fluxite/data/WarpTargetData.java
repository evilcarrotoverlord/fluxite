package com.fluxite.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Last Fluxite Warp bookmark, synced on the core stack so the GUI tooltip can price a warp
 *  to it right now. The bookmark that actually gates warping is the server-only
 *  WarpPlayerState; this is just a synced copy of the same two values. */
public record WarpTargetData(BlockPos pos, ResourceKey<Level> dimension) {

    public static final Codec<WarpTargetData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(WarpTargetData::pos),
            ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(WarpTargetData::dimension)
    ).apply(inst, WarpTargetData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, WarpTargetData> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, WarpTargetData::pos,
            ResourceKey.streamCodec(Registries.DIMENSION), WarpTargetData::dimension,
            WarpTargetData::new
    );
}
