package com.fluxite.block;

import com.fluxite.data.MachineContentsData;
import com.fluxite.data.ResiduePayload;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.energy.ResidueExtractorEnergyStorage;
import com.fluxite.inventory.ResidueExtractorItemHandler;
import com.fluxite.item.CrystallizedResidueItem;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.menu.ResidueExtractorMenu;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Spends FE to unpack a Crystallized Residue into a 27-slot output buffer. Base: 100,000 FE
 *  buffer, 2000 FE per 32 items, 32 items/second (speed chips raise the rate, efficiency chips
 *  lower the cost, the battery slot adds capacity). Power is accepted on every face; item access
 *  is configured per face, with the display face (FACING) always off. */
public class ResidueExtractorBlockEntity extends BlockEntity implements MenuProvider, IEnergyStorageLong, GeoBlockEntity {

    public static final int INPUT_SLOT = 0;
    public static final int UPGRADE_SLOT_A = 1;
    public static final int UPGRADE_SLOT_B = 2;
    public static final int OUTPUT_START = 3;
    public static final int OUTPUT_SLOTS = 27;
    public static final int BATTERY_SLOT = OUTPUT_START + OUTPUT_SLOTS;
    public static final int SLOT_COUNT = BATTERY_SLOT + 1;

    public static final long BASE_CAPACITY = 100_000L;
    private static final double BASE_ENERGY_PER_ITEM = 2000.0 / 32.0;
    private static final int BASE_ITEMS_PER_SECOND = 32;

    public static final int BUTTON_SIDE_MODE_BASE = 0;
    public static final int BUTTON_SIDE_MODE_REVERSE = 100;

    public static final int STATUS_IDLE = 0;
    public static final int STATUS_WORKING = 1;
    public static final int STATUS_NO_POWER = 2;
    public static final int STATUS_OUTPUT_FULL = 3;

    private final ResidueExtractorItemHandler items = new ResidueExtractorItemHandler(this);
    private final ResidueExtractorEnergyStorage energyStorage = new ResidueExtractorEnergyStorage(this);
    private final ResidueExtractorFaceMode[] sideModes = new ResidueExtractorFaceMode[Direction.values().length];
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private long storedEnergy;
    /** Progress toward the next items, in hundredths of an item. */
    private int workBuffer;
    private int status = STATUS_IDLE;

    // The crystal in the input slot is the only record of the work left: there is no separate list,
    // so nothing can be extracted without a crystal sitting there.
    private long remaining;
    private long totalLoaded;
    /** The stack the progress bar is measuring, to notice when a different crystal is put in. */
    private ItemStack tracked;

    // Client mirrors of values derived from the upgrade slots.
    private long clientMaxEnergy = BASE_CAPACITY;
    private int clientItemsPerSecond = BASE_ITEMS_PER_SECOND;
    private int clientFePerSecond = 2000;
    private boolean clientHasCrystal;

    private boolean suppressDrop;

    public ResidueExtractorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RESIDUE_EXTRACTOR_BE.get(), pos, state);
        Arrays.fill(sideModes, ResidueExtractorFaceMode.OFF);
    }

    public ResidueExtractorItemHandler getItems() {
        return items;
    }

    // ---------------------------------------------------------------
    // Energy and upgrades
    // ---------------------------------------------------------------

    private boolean isClient() {
        return level != null && level.isClientSide();
    }

    @Override
    public long getMaxEnergyStoredLong() {
        if (isClient()) return clientMaxEnergy;
        ItemStack stack = items.getStackInSlot(BATTERY_SLOT);
        if (stack.getItem() instanceof StorageUpgradeItem upgrade) {
            return BASE_CAPACITY + UpgradeTiers.storageForStack(upgrade.getTier(), stack.getCount());
        }
        return BASE_CAPACITY;
    }

    @Override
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

    public IEnergyStorage getEnergyStorage() {
        return energyStorage;
    }

    private int speedPercent() {
        int percent = 0;
        for (int slot = UPGRADE_SLOT_A; slot <= UPGRADE_SLOT_B; slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (stack.getItem() instanceof SpeedUpgradeItem upgrade) {
                percent += UpgradeTiers.speedPercentForStack(upgrade.getTier(), stack.getCount());
            }
        }
        return percent;
    }

    private double energyPerItem() {
        int percent = 0;
        for (int slot = UPGRADE_SLOT_A; slot <= UPGRADE_SLOT_B; slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (stack.getItem() instanceof EfficiencyUpgradeItem upgrade) {
                percent += UpgradeTiers.efficiencyPercentForStack(upgrade.getTier(), stack.getCount());
            }
        }
        double factor = Math.max(UpgradeTiers.MIN_POWER_COST_FRACTION, 1.0 - Math.min(percent, 100) / 100.0);
        return BASE_ENERGY_PER_ITEM * factor;
    }

    /** Hundredths of an item per tick (160 = 32 items/second). */
    private int rate() {
        return BASE_ITEMS_PER_SECOND * 100 / 20 * (100 + speedPercent()) / 100;
    }

    public int getItemsPerSecond() {
        return isClient() ? clientItemsPerSecond : rate() * 20 / 100;
    }

    public int getFePerSecond() {
        return isClient() ? clientFePerSecond : (int) Math.round(rate() * 20 / 100.0 * energyPerItem());
    }

    public long getRemaining() {
        return remaining;
    }

    public long getTotalLoaded() {
        return totalLoaded;
    }

    public int getStatus() {
        return status;
    }

    public boolean hasCrystal() {
        return isClient() ? clientHasCrystal : items.getStackInSlot(INPUT_SLOT).getItem() instanceof CrystallizedResidueItem;
    }

    // ---------------------------------------------------------------
    // Side configuration
    // ---------------------------------------------------------------

    private Direction frontFace() {
        BlockState state = getBlockState();
        return state.hasProperty(ResidueExtractorBlock.FACING) ? state.getValue(ResidueExtractorBlock.FACING) : Direction.NORTH;
    }

    public boolean isConfigurable(Direction side) {
        return side != frontFace();
    }

    public ResidueExtractorFaceMode getSideMode(Direction side) {
        return isConfigurable(side) ? sideModes[side.get3DDataValue()] : ResidueExtractorFaceMode.OFF;
    }

    public void cycleSideMode(Direction side, boolean forward) {
        if (!isConfigurable(side)) return;
        int i = side.get3DDataValue();
        sideModes[i] = forward ? sideModes[i].next() : sideModes[i].previous();
        setChangedAndSync();
    }

    /** Item capability for one face. A null side (no face) gets insert-and-extract access. The
     *  wrapper reads the mode live, so pipes that cached it follow later changes. */
    public IItemHandler sideHandler(@Nullable Direction side) {
        return new SideHandler(side);
    }

    private final class SideHandler implements IItemHandler {
        @Nullable
        private final Direction side;

        SideHandler(@Nullable Direction side) {
            this.side = side;
        }

        private boolean accepts() {
            return side == null || getSideMode(side) == ResidueExtractorFaceMode.INPUT;
        }

        private boolean emits() {
            return side == null || getSideMode(side) == ResidueExtractorFaceMode.OUTPUT;
        }

        // Virtual slot 0 is the crystal slot, 1..27 the output buffer.
        private int real(int slot) {
            return slot == 0 ? INPUT_SLOT : OUTPUT_START + slot - 1;
        }

        @Override
        public int getSlots() {
            return 1 + OUTPUT_SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            boolean visible = slot == 0 ? accepts() : emits();
            return visible ? items.getStackInSlot(real(slot)) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot == 0 && accepts() ? items.insertItem(INPUT_SLOT, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot > 0 && emits() ? items.extractItem(real(slot), amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return items.getSlotLimit(real(slot));
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && accepts() && items.isItemValid(INPUT_SLOT, stack);
        }
    }

    // ---------------------------------------------------------------
    // Ticking
    // ---------------------------------------------------------------

    public static void serverTick(Level level, BlockPos pos, BlockState state, ResidueExtractorBlockEntity be) {
        be.tick(level, pos, state);
    }

    private void tick(Level level, BlockPos pos, BlockState state) {
        pullFromInputSides(level, pos);

        long before = remaining;
        int newStatus = extractStep();
        pushOutputs(level, pos);

        if (newStatus != status || before != remaining) {
            status = newStatus;
            setChangedAndSync();
        }
        boolean lit = status == STATUS_WORKING;
        if (state.getValue(ResidueExtractorBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(ResidueExtractorBlock.LIT, lit), Block.UPDATE_CLIENTS);
        }
    }

    /** What is still inside the crystal in the input slot, or empty if there is none. */
    private ResiduePayload slotPayload() {
        ItemStack stack = items.getStackInSlot(INPUT_SLOT);
        if (!(stack.getItem() instanceof CrystallizedResidueItem)) return ResiduePayload.EMPTY;
        return stack.getOrDefault(ModDataComponents.RESIDUE_PAYLOAD.get(), ResiduePayload.EMPTY);
    }

    /** Moves items out of the slotted crystal, writes what is left back onto it, and destroys it
     *  once nothing is left. */
    private int extractStep() {
        ItemStack crystal = items.getStackInSlot(INPUT_SLOT);
        ResiduePayload payload = slotPayload();
        remaining = payload.totalCount();
        if (payload.isEmpty()) {
            totalLoaded = 0L;
            tracked = null;
            workBuffer = 0;
            return STATUS_IDLE;
        }
        if (crystal != tracked) {
            // After a world load there is no tracked stack yet; keep the saved total then.
            if (tracked != null || totalLoaded < remaining) totalLoaded = remaining;
            tracked = crystal;
        }

        double perItem = energyPerItem();
        if (storedEnergy < Math.ceil(perItem)) return STATUS_NO_POWER;

        int rate = rate();
        // Capped so a stall never banks up into a burst.
        workBuffer = Math.min(workBuffer + rate, rate + 100);
        int budget = workBuffer / 100;
        if (budget <= 0) return STATUS_WORKING;

        List<ResiduePayload.Entry> left = new ArrayList<>(payload.entries());
        int moved = 0;
        int i = 0;
        while (budget > 0 && i < left.size()) {
            ResiduePayload.Entry entry = left.get(i);
            ItemStack proto = entry.stack();
            int want = Math.min(Math.min(budget, entry.count()), proto.getMaxStackSize());
            want = (int) Math.min(want, (long) (storedEnergy / perItem));
            if (want <= 0) break;
            ItemStack rest = ItemHandlerHelper.insertItemStacked(outputBuffer, proto.copyWithCount(want), false);
            int inserted = want - rest.getCount();
            if (inserted <= 0) {
                i++; // no room for this item; another kind may still fit
                continue;
            }
            storedEnergy = Math.max(0L, storedEnergy - (long) Math.ceil(inserted * perItem));
            budget -= inserted;
            moved += inserted;
            if (inserted >= entry.count()) {
                left.remove(i);
            } else {
                left.set(i, new ResiduePayload.Entry(proto, entry.count() - inserted));
            }
        }
        workBuffer = Math.max(0, workBuffer - moved * 100);

        if (moved == 0) return storedEnergy < Math.ceil(perItem) ? STATUS_NO_POWER : STATUS_OUTPUT_FULL;
        if (left.isEmpty()) {
            items.setStackInSlot(INPUT_SLOT, ItemStack.EMPTY);
            tracked = null;
            remaining = 0L;
            totalLoaded = 0L;
            workBuffer = 0;
            return STATUS_IDLE;
        }
        ItemStack updated = crystal.copy();
        ResiduePayload next = ResiduePayload.of(left);
        updated.set(ModDataComponents.RESIDUE_PAYLOAD.get(), next);
        tracked = updated;
        remaining = next.totalCount();
        items.setStackInSlot(INPUT_SLOT, updated);
        return STATUS_WORKING;
    }

    /** Extractors saved by the previous version held the work outside the slot. Put it back into
     *  a crystal, merged with any crystal already waiting there. */
    private void restoreCrystal(ResiduePayload work) {
        if (work.isEmpty()) return;
        List<ResiduePayload.Entry> entries = new ArrayList<>(work.entries());
        entries.addAll(slotPayload().entries());
        ItemStack crystal = new ItemStack(ModItems.CRYSTALLIZED_RESIDUE.get());
        crystal.set(ModDataComponents.RESIDUE_PAYLOAD.get(), ResiduePayload.of(entries));
        items.setStackInSlot(INPUT_SLOT, crystal);
    }

    /** Write access to the output slots for the machine itself. */
    private final IItemHandler outputBuffer = new IItemHandler() {
        @Override public int getSlots() { return OUTPUT_SLOTS; }
        @Override public ItemStack getStackInSlot(int slot) { return items.getStackInSlot(OUTPUT_START + slot); }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return true; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            ItemStack current = items.getStackInSlot(OUTPUT_START + slot);
            if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, stack)) return stack;
            int room = stack.getMaxStackSize() - current.getCount();
            int take = Math.min(room, stack.getCount());
            if (take <= 0) return stack;
            if (!simulate) items.setStackInSlot(OUTPUT_START + slot, stack.copyWithCount(current.getCount() + take));
            return stack.copyWithCount(stack.getCount() - take);
        }
    };

    private void pushOutputs(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            if (getSideMode(dir) != ResidueExtractorFaceMode.OUTPUT) continue;
            IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.relative(dir), dir.getOpposite());
            if (target == null) continue;
            for (int slot = OUTPUT_START; slot < OUTPUT_START + OUTPUT_SLOTS; slot++) {
                ItemStack stack = items.getStackInSlot(slot);
                if (stack.isEmpty()) continue;
                ItemStack rest = ItemHandlerHelper.insertItemStacked(target, stack.copy(), false);
                if (rest.getCount() != stack.getCount()) items.setStackInSlot(slot, rest);
            }
        }
    }

    private void pullFromInputSides(Level level, BlockPos pos) {
        if (!items.getStackInSlot(INPUT_SLOT).isEmpty()) return;
        for (Direction dir : Direction.values()) {
            if (getSideMode(dir) != ResidueExtractorFaceMode.INPUT) continue;
            IItemHandler source = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.relative(dir), dir.getOpposite());
            if (source == null) continue;
            for (int s = 0; s < source.getSlots(); s++) {
                if (!(source.getStackInSlot(s).getItem() instanceof CrystallizedResidueItem)) continue;
                ItemStack extracted = source.extractItem(s, 1, false);
                if (!extracted.isEmpty()) {
                    items.setStackInSlot(INPUT_SLOT, extracted);
                    return;
                }
            }
        }
    }

    // ---------------------------------------------------------------
    // Carried contents
    // ---------------------------------------------------------------

    public void suppressDrop() {
        suppressDrop = true;
    }

    public boolean isDropSuppressed() {
        return suppressDrop;
    }

    /** Slots and FE for the dropped block item; a half-unpacked crystal goes along in its slot. */
    public MachineContentsData toContents() {
        List<ItemStack> carried = new ArrayList<>(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            carried.add(items.getStackInSlot(i).copy());
        }
        return new MachineContentsData(storedEnergy, carried);
    }

    public void loadContents(MachineContentsData data) {
        List<ItemStack> carried = data.items();
        for (int i = 0; i < SLOT_COUNT; i++) {
            items.setStackInSlot(i, i < carried.size() ? carried.get(i).copy() : ItemStack.EMPTY);
        }
        // Block items made by the previous version carry the unfinished work after the slots.
        if (carried.size() > SLOT_COUNT) {
            restoreCrystal(carried.get(SLOT_COUNT).getOrDefault(ModDataComponents.RESIDUE_PAYLOAD.get(), ResiduePayload.EMPTY));
        }
        storedEnergy = Math.min(data.energy(), getMaxEnergyStoredLong());
        setChangedAndSync();
    }

    // ---------------------------------------------------------------
    // NBT + client sync
    // ---------------------------------------------------------------

    public void onSlotChanged(int slot) {
        setChanged();
        // Upgrades change displayed rates; input slot changes crystal visibility on the model.
        if (slot == BATTERY_SLOT || slot == UPGRADE_SLOT_A || slot == UPGRADE_SLOT_B || slot == INPUT_SLOT) {
            setChangedAndSync();
        }
    }

    private void setChangedAndSync() {
        setChanged();
        if (level == null || level.isClientSide()) return;
        BlockEntitySync.sendToTracking(this, ClientboundBlockEntityDataPacket.create(this));
    }

    private int[] packedModes() {
        int[] modes = new int[sideModes.length];
        for (int i = 0; i < sideModes.length; i++) modes[i] = sideModes[i].ordinal();
        return modes;
    }

    private void readModes(CompoundTag tag) {
        int[] modes = tag.getIntArray("SideModes");
        ResidueExtractorFaceMode[] values = ResidueExtractorFaceMode.values();
        for (int i = 0; i < sideModes.length && i < modes.length; i++) {
            sideModes[i] = values[Math.max(0, Math.min(modes[i], values.length - 1))];
        }
    }

    /** What the screen needs. The working list and slots are never sent this way. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("ClientStatus", true);
        tag.putLong("Energy", storedEnergy);
        tag.putLong("MaxEnergy", getMaxEnergyStoredLong());
        tag.putLong("Remaining", remaining);
        tag.putLong("TotalLoaded", totalLoaded);
        tag.putInt("Status", status);
        tag.putInt("ItemsPerSecond", getItemsPerSecond());
        tag.putInt("FePerSecond", getFePerSecond());
        tag.putBoolean("HasCrystal", hasCrystal());
        tag.putIntArray("SideModes", packedModes());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", items.serializeNBT(registries));
        tag.putLong("Energy", storedEnergy);
        tag.putInt("WorkBuffer", workBuffer);
        tag.putLong("TotalLoaded", totalLoaded);
        tag.putIntArray("SideModes", packedModes());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.getBoolean("ClientStatus")) {
            storedEnergy = tag.getLong("Energy");
            clientMaxEnergy = tag.getLong("MaxEnergy");
            remaining = tag.getLong("Remaining");
            totalLoaded = tag.getLong("TotalLoaded");
            status = tag.getInt("Status");
            clientItemsPerSecond = tag.getInt("ItemsPerSecond");
            clientFePerSecond = tag.getInt("FePerSecond");
            clientHasCrystal = tag.getBoolean("HasCrystal");
            readModes(tag);
            return;
        }
        if (tag.contains("Items")) items.deserializeNBT(registries, tag.getCompound("Items"));
        storedEnergy = tag.getLong("Energy");
        workBuffer = tag.getInt("WorkBuffer");
        readModes(tag);
        totalLoaded = tag.getLong("TotalLoaded");
        tracked = null;
        if (tag.contains("Working")) {
            ResiduePayload.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag.get("Working"))
                    .result().ifPresent(this::restoreCrystal);
        }
        remaining = slotPayload().totalCount();
    }

    // ---------------------------------------------------------------
    // Menu
    // ---------------------------------------------------------------

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.fluxite.residue_extractor");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new ResidueExtractorMenu(containerId, playerInv, this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
