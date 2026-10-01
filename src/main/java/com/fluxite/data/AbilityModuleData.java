package com.fluxite.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Stored on an ability module item (Drone/Warp/Blink Strike): the module's 3
 *  expansion-slot upgrades, so taking a module out of a core keeps its upgrades and
 *  placing it back restores them to the core's expansion slots. While the module is
 *  slotted, {@link com.fluxite.inventory.AbilityItemStackHandler} keeps this in sync with
 *  the core's expansion slots and the core data stays the in-core authority. */
public record AbilityModuleData(List<ItemStack> items) {

    public static AbilityModuleData empty() {
        NonNullList<ItemStack> list = NonNullList.withSize(UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY, ItemStack.EMPTY);
        return new AbilityModuleData(list);
    }

    public static final Codec<AbilityModuleData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(AbilityModuleData::items)
    ).apply(inst, AbilityModuleData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AbilityModuleData> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()), AbilityModuleData::items,
            AbilityModuleData::new
    );

    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }
}