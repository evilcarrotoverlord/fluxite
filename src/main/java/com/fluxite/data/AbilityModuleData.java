package com.fluxite.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Stored on an ability module item (Drone/Warp/Blink Strike/Dyson Laser Control): the module's
 *  expansion-slot upgrades, so taking a module out of a core keeps its upgrades and placing it back
 *  restores them to the core's expansion slots. While the module is slotted,
 *  {@link com.fluxite.inventory.AbilityItemStackHandler} keeps this in sync with the core's expansion
 *  slots and the core data stays the in-core authority.
 *
 *  <p>Also carries {@code destructionMode}, the Dyson Laser Control Module's per-module fire mode.
 *  It lives here rather than in a separate component because it is per-module state like the
 *  upgrades, and a module carries it out of the core and drops it back with itself.
 *
 *  <p>Both fields are optional in the codec. Modules saved before either existed - the upgrades in
 *  particular, since {@code destructionMode} is new - must keep loading rather than throwing away a
 *  player's chips, so a missing field falls back to the old behaviour instead of erroring. */
public record AbilityModuleData(List<ItemStack> items, boolean destructionMode) {

    /** Backwards-compatible shape: upgrades only, destruction off. */
    public AbilityModuleData(List<ItemStack> items) {
        this(items, false);
    }

    public static AbilityModuleData empty() {
        NonNullList<ItemStack> list = NonNullList.withSize(UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY, ItemStack.EMPTY);
        return new AbilityModuleData(list, false);
    }

    public static final Codec<AbilityModuleData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(AbilityModuleData::items),
            Codec.BOOL.optionalFieldOf("destructionMode", false).forGetter(AbilityModuleData::destructionMode)
    ).apply(inst, AbilityModuleData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AbilityModuleData> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()), AbilityModuleData::items,
            ByteBufCodecs.BOOL, AbilityModuleData::destructionMode,
            AbilityModuleData::new
    );

    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    /** A copy with the fire mode set - the data component holder wants a fresh instance. */
    public AbilityModuleData withDestructionMode(boolean mode) {
        return new AbilityModuleData(items, mode);
    }
}
