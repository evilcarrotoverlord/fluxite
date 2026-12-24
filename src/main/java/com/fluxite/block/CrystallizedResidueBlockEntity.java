package com.fluxite.block;

import com.fluxite.data.ResiduePayload;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;

/** The contents of a Crystallized Residue: a crater's worth of items as one count per distinct
 *  item, readable from outside only through an <b>export-only</b> item handler.
 *
 *  <p>Insertion is always refused. That is the point of the block: a storage bus or external
 *  storage pointed at it would otherwise turn it into free, channel-less bulk storage. It can be
 *  drained but never refilled.
 *
 *  <p>The block deliberately has no GUI and syncs nothing to clients - the renderer needs no data,
 *  and a manifest of thousands of entries is exactly the kind of thing that must not be streamed.
 *  Players inspect it with a right click (an action-bar summary built on the server).
 *
 *  <p>Slots in the handler are stable while the block exists: an emptied entry stays as an empty
 *  slot until the whole block is empty, so a pipe or storage bus iterating by index never has the
 *  list shift under it. When the last item leaves, the block removes itself. */
public class CrystallizedResidueBlockEntity extends BlockEntity implements GeoBlockEntity {

    private static final String TAG = "Residue";

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** Mutable working copy of the payload: one count per distinct prototype. */
    private final List<ItemStack> prototypes = new ArrayList<>();
    private int[] counts = new int[0];
    private long total;

    private final IItemHandler exportHandler = new ExportOnlyHandler();

    public CrystallizedResidueBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRYSTALLIZED_RESIDUE_BE.get(), pos, state);
    }

    // ── Contents ─────────────────────────────────────────────────────────────

    public void setPayload(ResiduePayload payload) {
        this.prototypes.clear();
        this.counts = new int[payload.entries().size()];
        this.total = 0L;
        int i = 0;
        for (ResiduePayload.Entry entry : payload.entries()) {
            this.prototypes.add(entry.stack().copyWithCount(1));
            this.counts[i++] = entry.count();
            this.total += entry.count();
        }
        this.setChanged();
    }

    /** The live contents as a payload (empty entries left out). */
    public ResiduePayload toPayload() {
        List<ResiduePayload.Entry> entries = new ArrayList<>(this.prototypes.size());
        for (int i = 0; i < this.prototypes.size(); i++) {
            if (this.counts[i] > 0) entries.add(new ResiduePayload.Entry(this.prototypes.get(i).copyWithCount(1), this.counts[i]));
        }
        return ResiduePayload.of(entries);
    }

    public long totalCount() {
        return this.total;
    }

    public IItemHandler exportHandler() {
        return this.exportHandler;
    }

    // ── Persistence and item components ──────────────────────────────────────

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ResiduePayload.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), this.toPayload())
                .result().ifPresent(encoded -> tag.put(TAG, encoded));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (!tag.contains(TAG)) return;
        Tag stored = tag.get(TAG);
        ResiduePayload.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), stored)
                .result().ifPresent(this::setPayload);
    }

    /** What the loot table's copy_components function copies onto the dropped item. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(ModDataComponents.RESIDUE_PAYLOAD.get(), this.toPayload());
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        ResiduePayload payload = input.get(ModDataComponents.RESIDUE_PAYLOAD.get());
        if (payload != null) this.setPayload(payload);
    }

    /** The payload travels as a component, so it must not also be stored in the tag form. */
    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(TAG);
    }

    // ── Export-only item handler ─────────────────────────────────────────────

    private final class ExportOnlyHandler implements IItemHandler {

        @Override
        public int getSlots() {
            return prototypes.size();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot < 0 || slot >= prototypes.size() || counts[slot] <= 0) return ItemStack.EMPTY;
            ItemStack proto = prototypes.get(slot);
            // Shown as one ordinary stack: callers see what a single extract can return, never the
            // whole (possibly enormous) count.
            return proto.copyWithCount(Math.min(counts[slot], proto.getMaxStackSize()));
        }

        /** Never accepts anything: returning the stack untouched is "no room". */
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || slot < 0 || slot >= prototypes.size() || counts[slot] <= 0) return ItemStack.EMPTY;
            ItemStack proto = prototypes.get(slot);
            int taken = Math.min(Math.min(amount, proto.getMaxStackSize()), counts[slot]);
            if (taken <= 0) return ItemStack.EMPTY;
            if (!simulate) {
                counts[slot] -= taken;
                total -= taken;
                setChanged();
                if (total <= 0L) vanish();
            }
            return proto.copyWithCount(taken);
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot >= 0 && slot < prototypes.size() ? prototypes.get(slot).getMaxStackSize() : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    }

    /** Removes the emptied crystal with a small cue. */
    private void vanish() {
        if (!(this.level instanceof ServerLevel server)) return;
        BlockPos pos = this.worldPosition;
        server.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                12, 0.3, 0.3, 0.3, 0.02);
        server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 1.0F, 0.8F);
        server.removeBlock(pos, false);
    }

    // ── GeckoLib (static model, no animations) ───────────────────────────────

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
