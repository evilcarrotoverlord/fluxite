package com.fluxite.inventory;

import com.fluxite.block.FluxiteContainerBlock;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The Fluxite Container's slots: each holds {@link #STACK_MULTIPLIER} times the item's normal stack.
 *  Extraction stays capped at one normal stack (ItemStackHandler does that), so oversized stacks
 *  only ever exist inside the container. */
public class ContainerItemHandler extends FixedSizeStackHandler {

    public static final int STACK_MULTIPLIER = 8;

    private final Runnable changed;

    public ContainerItemHandler(int slots, Runnable changed) {
        super(slots);
        this.changed = changed;
    }

    @Override
    protected void onContentsChanged(int slot) {
        this.changed.run();
    }

    /** A filled container cannot go inside a container: the saved data would nest without limit. */
    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return !(stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FluxiteContainerBlock
                && stack.has(DataComponents.BLOCK_ENTITY_DATA));
    }

    @Override
    public int getSlotLimit(int slot) {
        return Item.ABSOLUTE_MAX_STACK_SIZE * STACK_MULTIPLIER;
    }

    @Override
    protected int getStackLimit(int slot, ItemStack stack) {
        return stack.getMaxStackSize() * STACK_MULTIPLIER;
    }

    /** Vanilla refuses to save a stack count above 99, so the count is stored beside the item. */
    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (int slot = 0; slot < getSlots(); slot++) {
            ItemStack stack = getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", slot);
            entry.putInt("Count", stack.getCount());
            entry.put("Item", stack.copyWithCount(1).save(provider));
            list.add(entry);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("Stacks", list);
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        if (!nbt.contains("Stacks")) {
            super.deserializeNBT(provider, nbt); // containers saved before stacks were enlarged
            return;
        }
        for (int slot = 0; slot < getSlots(); slot++) this.stacks.set(slot, ItemStack.EMPTY);
        ListTag list = nbt.getList("Stacks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = entry.getInt("Slot");
            if (slot < 0 || slot >= getSlots()) continue;
            ItemStack.parse(provider, entry.getCompound("Item")).ifPresent(stack ->
                    this.stacks.set(slot, stack.copyWithCount(entry.getInt("Count"))));
        }
    }
}
