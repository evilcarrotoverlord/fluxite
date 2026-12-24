package com.fluxite.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** What a Crystallized Residue carries: every item a crater dropped, folded into one entry per
 *  distinct item (plus components), with a count each.
 *
 *  <p>An entry's stack is a <em>prototype</em> (count 1); the real amount is {@link Entry#count()}.
 *  That lets a block of 98,000 cobblestone cost one entry rather than 1,500 stacks, and keeps items
 *  with components (enchanted gear, named items) distinct from their plain versions.
 *
 *  <p><b>Persistence is complete, the network is a summary.</b> Disk keeps every entry. The network
 *  codec sends only the total, the number of distinct entries and the largest few, because the
 *  client only ever needs a tooltip and an item stack's components are re-sent on every inventory
 *  change - a full manifest of thousands of entries would make a held crystal a packet flood. The
 *  consequence is that a client's copy of the payload is not the real one, which is why the server
 *  never trusts one that came from a client. */
public record ResiduePayload(List<Entry> entries, long totalCount, int distinctTypes) {

    /** How many entries the network summary carries (the largest by count). */
    public static final int SUMMARY_ENTRIES = 12;

    public static final ResiduePayload EMPTY = new ResiduePayload(List.of(), 0L, 0);

    /** One distinct item and how many of it. {@code stack} is a count-1 prototype. */
    public record Entry(ItemStack stack, int count) {

        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ItemStack.SINGLE_ITEM_CODEC.fieldOf("item").forGetter(Entry::stack),
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(Entry::count)
        ).apply(instance, Entry::new));

        // ItemStack has identity equality; a payload compared by value (component sync, stacking)
        // needs the item-and-components comparison instead.
        @Override
        public boolean equals(Object other) {
            return other instanceof Entry entry && entry.count == this.count
                    && ItemStack.isSameItemSameComponents(entry.stack, this.stack);
        }

        @Override
        public int hashCode() {
            return 31 * ItemStack.hashItemAndComponents(this.stack) + this.count;
        }
    }

    /** Builds a payload from a complete entry list, working out the cached figures. */
    public static ResiduePayload of(List<Entry> entries) {
        if (entries.isEmpty()) return EMPTY;
        long total = 0L;
        for (Entry entry : entries) total += entry.count();
        return new ResiduePayload(List.copyOf(entries), total, entries.size());
    }

    public static final Codec<ResiduePayload> CODEC = Entry.CODEC.listOf().xmap(ResiduePayload::of, ResiduePayload::entries);

    /** Summary only - see the class comment. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ResiduePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ResiduePayload decode(RegistryFriendlyByteBuf buffer) {
            long total = buffer.readVarLong();
            int distinct = buffer.readVarInt();
            int size = buffer.readVarInt();
            List<Entry> entries = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                ItemStack stack = ItemStack.STREAM_CODEC.decode(buffer);
                int count = buffer.readVarInt();
                if (!stack.isEmpty() && count > 0) entries.add(new Entry(stack, count));
            }
            return new ResiduePayload(List.copyOf(entries), total, distinct);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buffer, ResiduePayload payload) {
            List<Entry> top = payload.largest(SUMMARY_ENTRIES);
            buffer.writeVarLong(payload.totalCount);
            buffer.writeVarInt(payload.distinctTypes);
            buffer.writeVarInt(top.size());
            for (Entry entry : top) {
                ItemStack.STREAM_CODEC.encode(buffer, entry.stack());
                buffer.writeVarInt(entry.count());
            }
        }
    };

    public boolean isEmpty() {
        return this.totalCount <= 0L;
    }

    /** The {@code n} largest entries, biggest first. */
    public List<Entry> largest(int n) {
        if (this.entries.size() <= 1) return this.entries;
        List<Entry> sorted = new ArrayList<>(this.entries);
        sorted.sort(Comparator.comparingInt(Entry::count).reversed());
        return sorted.size() <= n ? sorted : List.copyOf(sorted.subList(0, n));
    }
}
