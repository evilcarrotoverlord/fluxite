package com.fluxite.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Stored inventory + energy carried on a machine's block item, so breaking and re-placing the
 *  assembler, ore assembler or solar generator keeps its contents instead of spilling them. */
public record MachineContentsData(long energy, List<ItemStack> items) {

    public static final Codec<MachineContentsData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.LONG.fieldOf("energy").forGetter(MachineContentsData::energy),
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(MachineContentsData::items)
    ).apply(inst, MachineContentsData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, MachineContentsData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, MachineContentsData::energy,
            ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()), MachineContentsData::items,
            MachineContentsData::new
    );
}
