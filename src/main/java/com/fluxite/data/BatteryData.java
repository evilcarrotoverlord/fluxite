package com.fluxite.data;

import com.fluxite.block.BatteryFaceMode;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Persisted Fluxite Battery state (stored energy + its 2 slots + per-face mode, one int per
 *  direction indexed by Direction#get3DDataValue) held as a data component on the item, so a
 *  picked-up battery keeps its charge, storage upgrades and charge-slot contents. Note the face
 *  array still exists (for hand-held editing + placement), but block drops build it all-NEUTRAL
 *  (see FluxiteBatteryBlockEntity#toData) so side config no longer survives breaking. */
public record BatteryData(long energy, List<ItemStack> items, int[] faces) {

    public static BatteryData empty() {
        NonNullList<ItemStack> list = NonNullList.withSize(2, ItemStack.EMPTY);
        int[] modes = new int[6];
        for (Direction direction : Direction.values()) {
            modes[direction.get3DDataValue()] = BatteryFaceMode.NEUTRAL.ordinal();
        }
        return new BatteryData(0L, list, modes);
    }

    public static final Codec<BatteryData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.LONG.fieldOf("energy").forGetter(BatteryData::energy),
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(BatteryData::items),
            Codec.INT.listOf().xmap(l -> l.stream().mapToInt(Integer::intValue).toArray(),
                    a -> java.util.Arrays.stream(a).boxed().toList()).fieldOf("faces").forGetter(BatteryData::faces)
    ).apply(inst, BatteryData::new));

    /** One varint per face, indexed by Direction#get3DDataValue. */
    private static final StreamCodec<RegistryFriendlyByteBuf, int[]> FACE_STREAM_CODEC = new StreamCodec<>() {
        @Override
        public int[] decode(RegistryFriendlyByteBuf buf) {
            int[] modes = new int[6];
            for (int i = 0; i < modes.length; i++) {
                modes[i] = buf.readVarInt();
            }
            return modes;
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, int[] modes) {
            for (int mode : modes) {
                buf.writeVarInt(mode);
            }
        }
    };

    public static final StreamCodec<RegistryFriendlyByteBuf, BatteryData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, BatteryData::energy,
            ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()), BatteryData::items,
            FACE_STREAM_CODEC, BatteryData::faces,
            BatteryData::new
    );

    public BatteryData withEnergy(long newEnergy) {
        return new BatteryData(newEnergy, items, faces);
    }

    public BatteryData withItems(List<ItemStack> newItems) {
        return new BatteryData(energy, newItems, faces);
    }

    public BatteryData withFaces(int[] newFaces) {
        return new BatteryData(energy, items, newFaces);
    }
}