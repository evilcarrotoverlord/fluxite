package com.fluxite.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Persisted Ability Core state (energy + all 18 slots) held as a data component on the stack. */
public record AbilityCoreData(long energy, List<ItemStack> items) {

    public static AbilityCoreData empty() {
        NonNullList<ItemStack> list = NonNullList.withSize(UpgradeTiers.TOTAL_SLOT_COUNT, ItemStack.EMPTY);
        return new AbilityCoreData(0L, list);
    }

    public static final Codec<AbilityCoreData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.LONG.fieldOf("energy").forGetter(AbilityCoreData::energy),
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(AbilityCoreData::items)
    ).apply(inst, AbilityCoreData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AbilityCoreData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, AbilityCoreData::energy,
            ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()), AbilityCoreData::items,
            AbilityCoreData::new
    );

    public AbilityCoreData withEnergy(long newEnergy) {
        return new AbilityCoreData(newEnergy, items);
    }

    public AbilityCoreData withItems(List<ItemStack> newItems) {
        return new AbilityCoreData(energy, newItems);
    }
}
