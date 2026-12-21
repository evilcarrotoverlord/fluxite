package com.fluxite.block;

import com.fluxite.data.MachineContentsData;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.util.Dirs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;

public abstract class BaseGeneratorBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity, IEnergyStorageLong {

    protected final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    protected ItemStackHandler itemHandler;
    protected IEnergyStorage energyStorage;

    protected long storedEnergy = 0L;
    protected long currentGenPerTick = 0L;

    private boolean suppressDrop;

    protected BaseGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void suppressDrop() {
        suppressDrop = true;
    }

    public boolean isDropSuppressed() {
        return suppressDrop;
    }

    protected abstract int getChargeSlot();
    protected abstract long getCapacity();
    protected abstract void tick(Level level, BlockPos pos, BlockState state);

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    public long getMaxEnergyStoredLong() {
        return getCapacity();
    }

    public long getEnergyStoredLong() {
        return Math.min(storedEnergy, getMaxEnergyStoredLong());
    }

    public void setEnergyStoredLong(long value) {
        long clamped = Math.max(0L, Math.min(value, getMaxEnergyStoredLong()));
        if (clamped != storedEnergy) {
            storedEnergy = clamped;
            setChangedAndSync();
        }
    }

    public long getCurrentGenPerTick() {
        return currentGenPerTick;
    }

    public ItemStackHandler getItemHandler() {
        return itemHandler;
    }

    public IEnergyStorage getEnergyStorage() {
        return energyStorage;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BaseGeneratorBlockEntity be) {
        be.tick(level, pos, state);
    }

    protected void chargeHeldItem() {
        if (storedEnergy <= 0) return;
        ItemStack stack = itemHandler.getStackInSlot(getChargeSlot());
        if (stack.isEmpty()) return;

        IEnergyStorage itemEnergy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (itemEnergy == null || !itemEnergy.canReceive()) return;

        int toSend = (int) Math.min(storedEnergy, Integer.MAX_VALUE);
        int accepted = itemEnergy.receiveEnergy(toSend, false);
        if (accepted > 0) {
            storedEnergy -= accepted;
        }
    }

    protected void pushEnergyToNeighbors(Level level, BlockPos pos) {
        if (storedEnergy <= 0) return;
        for (Direction dir : Dirs.ALL) {
            if (storedEnergy <= 0) break;
            IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos.relative(dir), dir.getOpposite());
            if (target == null || !target.canReceive()) continue;

            int toSend = (int) Math.min(storedEnergy, Integer.MAX_VALUE);
            int accepted = target.receiveEnergy(toSend, false);
            if (accepted > 0) {
                storedEnergy -= accepted;
            }
        }
    }

    protected void setChangedAndSync() {
        setChanged();
        BlockEntitySync.syncToClients(this);
    }

    /** Spills every non-empty slot on the ground (used by generators that do not carry their
     *  contents on the dropped item). */
    public void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            ItemStack stack = itemHandler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Block.popResource(level, pos, stack);
            }
        }
    }

    /** Snapshot of the slots and FE carried by the block item when this generator is broken. */
    public MachineContentsData toContents() {
        List<ItemStack> items = new ArrayList<>(itemHandler.getSlots());
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            items.add(itemHandler.getStackInSlot(i).copy());
        }
        return new MachineContentsData(storedEnergy, items);
    }

    /** Restores a carried snapshot after the block is re-placed. */
    public void loadContents(MachineContentsData data) {
        List<ItemStack> items = data.items();
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            ItemStack stack = i < items.size() ? items.get(i) : ItemStack.EMPTY;
            itemHandler.setStackInSlot(i, stack.copy());
        }
        storedEnergy = Math.min(data.energy(), getMaxEnergyStoredLong());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", itemHandler.serializeNBT(registries));
        tag.putLong("Energy", storedEnergy);
        tag.putLong("GenPerTick", currentGenPerTick);
        saveAdditionalImpl(tag, registries);
    }

    protected void saveAdditionalImpl(CompoundTag tag, HolderLookup.Provider registries) {
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Items")) itemHandler.deserializeNBT(registries, tag.getCompound("Items"));
        storedEnergy = tag.getLong("Energy");
        currentGenPerTick = tag.getLong("GenPerTick");
        loadAdditionalImpl(tag, registries);
    }

    protected void loadAdditionalImpl(CompoundTag tag, HolderLookup.Provider registries) {
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        loadAdditional(tag, registries);
    }

    @Override
    public abstract Component getDisplayName();

    @Nullable
    @Override
    public abstract AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player);
}
