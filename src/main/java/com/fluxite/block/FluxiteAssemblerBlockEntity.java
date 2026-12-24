package com.fluxite.block;

import com.fluxite.data.MachineContentsData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.energy.AssemblerEnergyStorage;
import com.fluxite.inventory.AssemblerItemHandler;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.menu.FluxiteAssemblerMenu;
import com.fluxite.recipe.AssemblingRecipe;
import com.fluxite.recipe.AssemblingRecipeInput;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.registry.ModRecipes;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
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
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Spends FE to auto-craft a matching {@link AssemblingRecipe} from the 8 input slots.
 *  Stalls without losing progress when underpowered or the output is full. Base: 8000 FE
 *  buffer, 160,000 FE/craft over 200 ticks = 800 FE/t draw (efficiency chips cut the total
 *  per-craft cost, lowering the per-tick draw with it). The battery slot adds capacity; the
 *  two upgrade slots take a speed and/or an efficiency chip. */
public class FluxiteAssemblerBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity, IEnergyStorageLong {

    public static final int INPUT_SLOT_COUNT = 8;
    public static final int OUTPUT_SLOT = 8;
    public static final int BATTERY_SLOT = 9;    // single item only - StorageUpgradeItem
    public static final int UPGRADE_SLOT_A = 10; // SpeedUpgradeItem or EfficiencyUpgradeItem
    public static final int UPGRADE_SLOT_B = 11; // SpeedUpgradeItem or EfficiencyUpgradeItem
    public static final int SLOT_COUNT = 12;

    public static final long BASE_CAPACITY = 8000L;
    /** 160,000 FE per craft at the base 200 ticks => an 800 FE/t draw rate. */
    public static final long BASE_ENERGY_PER_CRAFT = 160_000L;
    public static final int BASE_PROCESS_TICKS = 200; // 10s at 20 tps

    /** Faces that can be configured in the side popup. Every side except the display face
     *  (FACING) is configurable - the front is forced OFF and never exposed. */
    public static final Direction[] CONFIGURABLE_SIDES = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN
    };

    /** Menu button ids for the side popup (FluxiteAssemblerMenu.clickMenuButton):
     *  forward cycle = BUTTON_SIDE_MODE_BASE + Direction.ordinal(),
     *  reverse cycle = + 100. */
    public static final int BUTTON_SIDE_MODE_BASE = 0;
    public static final int BUTTON_SIDE_MODE_REVERSE = 100;

    private final AssemblerItemHandler itemHandler = new AssemblerItemHandler(this);
    private final AssemblerEnergyStorage energyStorage = new AssemblerEnergyStorage(this);

    private long storedEnergy = 0L;
    private int progress = 0;
    private int requiredTicks = BASE_PROCESS_TICKS;
    private long energyPerTick = 0L;
    /** Creative breaks drop nothing, matching vanilla; the creative pick path supplies the item. */
    private boolean suppressDrop;

    private final AssemblerFaceMode[] sideModes = new AssemblerFaceMode[Direction.values().length];

    /** Client-only eased sweep fraction of the fan ring (0 = rest, 1 = one full orbit). Written every
     *  frame by {@code FluxiteAssemblerBlockEntityRenderer#updateSweep} before the model animates;
     *  {@code AssemblerModel.setCustomAnimations} reads it to drive the grill's rotZ with the same
     *  phase the icons orbit at. Never synced or saved. */
    public float clientSweepFrac = 0f;

    {
        java.util.Arrays.fill(sideModes, AssemblerFaceMode.OFF);
    }

    // Server-side recipe cache, not persisted - re-resolved as inputs change.
    @Nullable
    private AssemblingRecipe cachedRecipe;
    private boolean cachedRecipeValid = false;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public FluxiteAssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLUXITE_ASSEMBLER.get(), pos, state);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ---------------------------------------------------------------
    // Upgrades - 1 dedicated battery slot, 2 universal speed/efficiency slots
    // ---------------------------------------------------------------

    private long bonusCapacity() {
        ItemStack stack = itemHandler.getStackInSlot(BATTERY_SLOT);
        if (stack.getItem() instanceof StorageUpgradeItem upgrade) {
            return UpgradeTiers.storageForStack(upgrade.getTier(), stack.getCount());
        }
        return 0L;
    }

    private int speedPercent() {
        int percent = 0;
        ItemStack a = itemHandler.getStackInSlot(UPGRADE_SLOT_A);
        if (a.getItem() instanceof SpeedUpgradeItem upgradeA) {
            percent += UpgradeTiers.speedPercentForStack(upgradeA.getTier(), a.getCount());
        }
        ItemStack b = itemHandler.getStackInSlot(UPGRADE_SLOT_B);
        if (b.getItem() instanceof SpeedUpgradeItem upgradeB) {
            percent += UpgradeTiers.speedPercentForStack(upgradeB.getTier(), b.getCount());
        }
        return percent;
    }

    public int getSpeedPercent() {
        return speedPercent();
    }

    private int efficiencyPercent() {
        int percent = 0;
        ItemStack a = itemHandler.getStackInSlot(UPGRADE_SLOT_A);
        if (a.getItem() instanceof EfficiencyUpgradeItem upgradeA) {
            percent += UpgradeTiers.efficiencyPercentForStack(upgradeA.getTier(), a.getCount());
        }
        ItemStack b = itemHandler.getStackInSlot(UPGRADE_SLOT_B);
        if (b.getItem() instanceof EfficiencyUpgradeItem upgradeB) {
            percent += UpgradeTiers.efficiencyPercentForStack(upgradeB.getTier(), b.getCount());
        }
        return Math.min(percent, 100);
    }

    private long applyEfficiency(long energyCost) {
        int eff = efficiencyPercent();
        double afterEff = energyCost * (1.0 - eff / 100.0);
        double floor = energyCost * UpgradeTiers.MIN_POWER_COST_FRACTION;
        return Math.max(1L, Math.round(Math.max(afterEff, floor)));
    }

    public long getMaxEnergyStoredLong() {
        return BASE_CAPACITY + bonusCapacity();
    }

    public long getEnergyStoredLong() {
        return Math.min(storedEnergy, getMaxEnergyStoredLong());
    }

    /** Public: called by AssemblerEnergyStorage (a different package) and this class's own tick logic. */
    public void setEnergyStoredLong(long value) {
        long clamped = Math.max(0L, Math.min(value, getMaxEnergyStoredLong()));
        if (clamped != storedEnergy) {
            storedEnergy = clamped;
            setChangedAndSync();
        }
    }

    public int getProgress() {
        return progress;
    }

    public int getRequiredTicks() {
        return Math.max(1, requiredTicks);
    }

    /** Current FE/tick draw rate - 0 when idle. Shown under the progress bar. */
    public long getEnergyPerTick() {
        return energyPerTick;
    }

    /** The display face - always OFF, never configurable. */
    private Direction frontFace() {
        BlockState state = getBlockState();
        return state.hasProperty(FluxiteAssemblerBlock.FACING) ? state.getValue(FluxiteAssemblerBlock.FACING) : Direction.NORTH;
    }

    /** Item mode of a face. The display face (FACING) is always OFF - it can never push or
     *  accept items, so its plate stays hidden regardless of any stale saved state. */
    public AssemblerFaceMode getSideMode(Direction side) {
        if (side == frontFace()) return AssemblerFaceMode.OFF;
        return sideModes[side.get3DDataValue()];
    }

    /** True for the faces the popup offers (all six sides except the display face). */
    public boolean isConfigurable(Direction side) {
        if (side == frontFace()) return false;
        for (Direction d : CONFIGURABLE_SIDES) {
            if (d == side) return true;
        }
        return false;
    }

    /** Cycles a configurable face's mode (OFF -> NEUTRAL -> PUSH -> ...). */
    public void cycleSideMode(Direction side, boolean forward) {
        if (!isConfigurable(side)) return;
        int index = side.get3DDataValue();
        sideModes[index] = forward ? sideModes[index].next() : sideModes[index].previous();
        if (level != null) level.invalidateCapabilities(worldPosition);
        setChangedAndSync();
    }

    public AssemblerItemHandler getItemHandler() {
        return itemHandler;
    }

    public IEnergyStorage getEnergyStorage() {
        return energyStorage;
    }

    // ---------------------------------------------------------------
    // Ticking / crafting
    // ---------------------------------------------------------------

    public static void serverTick(Level level, BlockPos pos, BlockState state, FluxiteAssemblerBlockEntity be) {
        be.tick(level, pos, state);
    }

    private void tick(Level level, BlockPos pos, BlockState state) {
        AssemblingRecipeInput input = buildInput();
        AssemblingRecipe recipe = resolveRecipe(level, input);

        boolean running = false;
        if (recipe != null) {
            requiredTicks = Math.max(1, Math.round(recipe.processingTicks() / (1.0f + speedPercent() / 100.0f)));
            long adjustedCost = applyEfficiency(recipe.energyCost());
            energyPerTick = Math.max(1L, (long) Math.ceil(adjustedCost / (double) requiredTicks));

            ItemStack output = itemHandler.getStackInSlot(OUTPUT_SLOT);
            ItemStack result = recipe.result();
            // Count the recipe result too: filling the last free slot with a multi-item result
            // would push the output past its stack limit.
            boolean outputRoom = !result.isEmpty()
                    && result.getCount() <= result.getMaxStackSize()
                    && (output.isEmpty()
                        || (ItemStack.isSameItemSameComponents(output, result)
                            && output.getCount() + result.getCount() <= output.getMaxStackSize()));

            if (outputRoom && storedEnergy >= energyPerTick) {
                storedEnergy -= energyPerTick;
                progress++;
                running = true;
                if (progress >= requiredTicks) {
                    craft(recipe);
                    progress = 0;
                }
                setChangedAndSync();
            }
        } else if (progress != 0) {
            progress = 0;
            energyPerTick = 0L;
            setChangedAndSync();
        } else {
            energyPerTick = 0L;
        }

        updateRunningState(level, pos, state, running);
        tryAutoIO(level, pos);
    }

    private void updateRunningState(Level level, BlockPos pos, BlockState state, boolean running) {
        if (state.hasProperty(FluxiteAssemblerBlock.RUNNING) && state.getValue(FluxiteAssemblerBlock.RUNNING) != running) {
            level.setBlock(pos, state.setValue(FluxiteAssemblerBlock.RUNNING, running), Block.UPDATE_CLIENTS);
        }
    }

    private void tryAutoIO(Level level, BlockPos pos) {
        Direction front = frontFace();
        for (Direction dir : CONFIGURABLE_SIDES) {
            if (dir == front) continue;
            if (sideModes[dir.get3DDataValue()] == AssemblerFaceMode.PUSH) {
                tryPushOutput(level, pos, dir);
            }
        }
    }

    private void tryPushOutput(Level level, BlockPos pos, Direction dir) {
        ItemStack output = itemHandler.getStackInSlot(OUTPUT_SLOT);
        if (output.isEmpty()) return;

        IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.relative(dir), dir.getOpposite());
        if (target == null) return;

        ItemStack remainder = ItemHandlerHelper.insertItemStacked(target, output.copy(), false);
        if (remainder.getCount() != output.getCount()) {
            itemHandler.setStackInSlot(OUTPUT_SLOT, remainder);
        }
    }

    private void craft(AssemblingRecipe recipe) {
        for (int i = 0; i < INPUT_SLOT_COUNT; i++) {
            ItemStack stack = itemHandler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                stack.shrink(1);
                itemHandler.setStackInSlot(i, stack);
            }
        }
        ItemStack output = itemHandler.getStackInSlot(OUTPUT_SLOT);
        ItemStack result = recipe.result().copy();
        if (output.isEmpty()) {
            itemHandler.setStackInSlot(OUTPUT_SLOT, result);
        } else {
            output.grow(result.getCount());
            itemHandler.setStackInSlot(OUTPUT_SLOT, output);
        }
        cachedRecipeValid = false;
    }

    private AssemblingRecipeInput buildInput() {
        NonNullList<ItemStack> items = NonNullList.withSize(INPUT_SLOT_COUNT, ItemStack.EMPTY);
        for (int i = 0; i < INPUT_SLOT_COUNT; i++) {
            items.set(i, itemHandler.getStackInSlot(i));
        }
        return new AssemblingRecipeInput(items);
    }

    @Nullable
    private AssemblingRecipe resolveRecipe(Level level, AssemblingRecipeInput input) {
        if (input.isEmpty()) return null;
        if (cachedRecipeValid && cachedRecipe != null && cachedRecipe.matches(input, level)) {
            return cachedRecipe;
        }
        Optional<RecipeHolder<AssemblingRecipe>> found =
                level.getRecipeManager().getRecipeFor(ModRecipes.ASSEMBLING_TYPE.get(), input, level);
        cachedRecipe = found.map(RecipeHolder::value).orElse(null);
        cachedRecipeValid = cachedRecipe != null;
        return cachedRecipe;
    }

    public void invalidateRecipeCache() {
        cachedRecipeValid = false;
    }

    /** Public entry point for AssemblerItemHandler: any server-side slot change must reach the
     *  client block entity immediately (the renderer draws item icons straight from the client's
     *  handler), not just be marked dirty for saving. Full tag: the slots changed. */
    public void syncContentsChanged() {
        setChanged();
        if (level == null || level.isClientSide()) return;
        BlockEntitySync.sendToTracking(this, ClientboundBlockEntityDataPacket.create(this));
    }

    /** Per-tick updates only carry the render fields; resending every slot every tick while a
     *  craft runs is pure overhead. Slot changes go through syncContentsChanged instead. */
    private void setChangedAndSync() {
        setChanged();
        if (level == null || level.isClientSide()) return;
        BlockEntitySync.sendToTracking(this,
                ClientboundBlockEntityDataPacket.create(this, (be, registries) -> statusTag()));
    }

    private CompoundTag statusTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Energy", storedEnergy);
        tag.putInt("Progress", progress);
        tag.putInt("RequiredTicks", requiredTicks);
        tag.putLong("EnergyPerTick", energyPerTick);
        int[] modes = new int[sideModes.length];
        for (int i = 0; i < sideModes.length; i++) {
            modes[i] = sideModes[i].ordinal();
        }
        tag.putIntArray("SideModes", modes);
        return tag;
    }

    public void suppressDrop() {
        suppressDrop = true;
    }

    public boolean isDropSuppressed() {
        return suppressDrop;
    }

    /** Snapshot of the slots and FE carried by the block item when this machine is broken. */
    public MachineContentsData toContents() {
        List<ItemStack> items = new ArrayList<>(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            items.add(itemHandler.getStackInSlot(i).copy());
        }
        return new MachineContentsData(storedEnergy, items);
    }

    /** Restores a carried snapshot after the block is re-placed. */
    public void loadContents(MachineContentsData data) {
        List<ItemStack> items = data.items();
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = i < items.size() ? items.get(i) : ItemStack.EMPTY;
            itemHandler.setStackInSlot(i, stack.copy());
        }
        storedEnergy = Math.min(data.energy(), getMaxEnergyStoredLong());
    }

    // ---------------------------------------------------------------
    // NBT + client sync
    // ---------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", itemHandler.serializeNBT(registries));
        tag.putLong("Energy", storedEnergy);
        tag.putInt("Progress", progress);
        // Must be synced (getUpdateTag calls this too): the client's mirrored block entity
        // needs the speed-adjusted duration or its progress bar uses BASE_PROCESS_TICKS.
        tag.putInt("RequiredTicks", requiredTicks);
        tag.putLong("EnergyPerTick", energyPerTick);
        int[] modes = new int[sideModes.length];
        for (int i = 0; i < sideModes.length; i++) {
            modes[i] = sideModes[i].ordinal();
        }
        tag.putIntArray("SideModes", modes);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Items")) itemHandler.deserializeNBT(registries, tag.getCompound("Items"));
        storedEnergy = tag.getLong("Energy");
        progress = tag.getInt("Progress");
        requiredTicks = tag.contains("RequiredTicks") ? Math.max(1, tag.getInt("RequiredTicks")) : BASE_PROCESS_TICKS;
        energyPerTick = tag.getLong("EnergyPerTick");
        int[] modes = tag.getIntArray("SideModes");
        for (int i = 0; i < sideModes.length && i < modes.length; i++) {
            int ordinal = Math.max(0, Math.min(modes[i], AssemblerFaceMode.values().length - 1));
            sideModes[i] = AssemblerFaceMode.values()[ordinal];
        }
        // The display face is never configurable - normalise any stale PUSH/NEUTRAL save.
        sideModes[frontFace().get3DDataValue()] = AssemblerFaceMode.OFF;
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

    // ---------------------------------------------------------------
    // Menu
    // ---------------------------------------------------------------

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.assembler");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new FluxiteAssemblerMenu(containerId, playerInventory, this);
    }
}
