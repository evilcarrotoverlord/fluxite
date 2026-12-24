package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
import com.fluxite.menu.FluxiteContainerMenu;
import net.minecraft.core.component.DataComponents;
import com.fluxite.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.fluxite.inventory.ContainerItemHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** 128 slots; every slot holds eight times that item's vanilla stack limit (512, 128, 8).
 *
 *  <p>The doors are driven by the {@code open} block state, which this entity sets while at least one
 *  player has the GUI open. Viewers are counted from the menu's creation/removal on the server, so a
 *  player who disconnects or walks away (the menu closes) closes the doors again. The client plays
 *  the "open"/"close" animations purely from that block state; nothing else is synced. */
public class FluxiteContainerBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity {

    public static final int SLOTS = 128;

    private static final RawAnimation OPEN = RawAnimation.begin().thenPlayAndHold("open");
    private static final RawAnimation CLOSE = RawAnimation.begin().thenPlay("close").thenLoop("closed");
    private static final RawAnimation CLOSED = RawAnimation.begin().thenLoop("closed");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private final ContainerItemHandler inventory = new ContainerItemHandler(SLOTS, this::setChanged);

    private int viewers;
    /** Client only: whether the doors were open on the previous animation tick, so a freshly loaded
     *  closed container shows closed doors instead of playing a close animation. */
    private boolean clientWasOpen;

    public FluxiteContainerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLUXITE_CONTAINER.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return this.inventory;
    }

    public IItemHandler getItemHandler() {
        return this.inventory;
    }

    // ── Viewers / doors ──────────────────────────────────────────────────────

    public void viewerOpened() {
        if (this.level == null || this.level.isClientSide) return;
        if (this.viewers++ == 0) setOpen(true);
    }

    public void viewerClosed() {
        if (this.level == null || this.level.isClientSide) return;
        this.viewers = Math.max(0, this.viewers - 1);
        if (this.viewers == 0) setOpen(false);
    }

    /** The viewer count is not saved, so doors saved as open (crash, restart) are re-checked on load. */
    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level != null && !this.level.isClientSide && getBlockState().getValue(FluxiteContainerBlock.OPEN)) {
            this.level.scheduleTick(this.worldPosition, getBlockState().getBlock(), 1);
        }
    }

    public void closeIfUnviewed() {
        if (this.viewers == 0) setOpen(false);
    }

    private void setOpen(boolean open) {
        BlockState state = getBlockState();
        if (!state.hasProperty(FluxiteContainerBlock.OPEN) || state.getValue(FluxiteContainerBlock.OPEN) == open) return;
        this.level.setBlock(this.worldPosition, state.setValue(FluxiteContainerBlock.OPEN, open), 3);
        this.level.playSound(null, this.worldPosition,
                open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.6F,
                this.level.random.nextFloat() * 0.1F + 0.9F);
    }

    // ── Drops / persistence ──────────────────────────────────────────────────

    private boolean suppressDrop;

    public boolean isEmpty() {
        for (int slot = 0; slot < this.inventory.getSlots(); slot++) {
            if (!this.inventory.getStackInSlot(slot).isEmpty()) return false;
        }
        return true;
    }

    /** Creative players breaking an empty container get nothing back, as with other blocks. */
    public void suppressDrop() {
        this.suppressDrop = true;
    }

    public boolean isDropSuppressed() {
        return this.suppressDrop;
    }

    /** The container as an item, carrying its contents (restored by vanilla when it is placed). */
    public ItemStack asItem(HolderLookup.Provider registries) {
        ItemStack stack = new ItemStack(ModBlocks.FLUXITE_CONTAINER.get());
        if (!isEmpty()) {
            saveToItem(stack, registries);
            stack.set(DataComponents.MAX_STACK_SIZE, 1);
        }
        return stack;
    }

    /** Comparator strength: how full the container is, 0 (empty) to 15. */
    public int analogOutput() {
        float fill = 0.0F;
        boolean any = false;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            any = true;
            fill += (float) stack.getCount() / (stack.getMaxStackSize() * ContainerItemHandler.STACK_MULTIPLIER);
        }
        return any ? 1 + (int) (fill / SLOTS * 14.0F) : 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", this.inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Inventory")) this.inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
    }

    // ── Menu ─────────────────────────────────────────────────────────────────

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.fluxite_container");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new FluxiteContainerMenu(id, inventory, this);
    }

    // ── GeckoLib ─────────────────────────────────────────────────────────────

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "doors", 2, state -> {
            BlockState blockState = getBlockState();
            boolean open = blockState.hasProperty(FluxiteContainerBlock.OPEN)
                    && blockState.getValue(FluxiteContainerBlock.OPEN);
            if (open) {
                state.setAnimation(OPEN);
            } else {
                state.setAnimation(this.clientWasOpen ? CLOSE : CLOSED);
            }
            this.clientWasOpen = open;
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
