package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
import com.fluxite.menu.FluxiteFurnaceMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Arrays;
import java.util.Optional;

import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.FurnaceEnergyStorage;
import com.fluxite.inventory.FurnaceItemHandler;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/** Smelts up to four stacks at the same time, each in its own lane, powered by FE.
 *
 *  <p>Slots 0-3 are the inputs and 4-7 the outputs: lane {@code i} takes input {@code i} to output
 *  {@code i + 4}. Vanilla smelting recipes are used, at twice the speed. While any lane is working
 *  the block state is {@code lit}, which the renderer turns into the radiator glowing; the item
 *  contents are synced to clients so the renderer can show them in the in/out boxes.
 *
 *  <p>Automation sees the usual furnace rules through {@link #externalHandler}: smeltable items
 *  can be inserted into the inputs, only results can be taken out of the outputs. */
public class FluxiteFurnaceBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity {

    public static final int LANES = 4;
    public static final int STORAGE_SLOT = LANES * 2;
    public static final int UPGRADE_SLOT_A = STORAGE_SLOT + 1;
    public static final int UPGRADE_SLOT_B = STORAGE_SLOT + 2;
    public static final int SLOT_COUNT = STORAGE_SLOT + 3;
    /** Capacity without a storage upgrade (same as the assembler). */
    public static final long BASE_CAPACITY = 8_000L;
    /** FE per tick per active lane, before upgrades. */
    public static final int COST_PER_LANE = 25;
    /** Recipe cooking time is divided by this, before upgrades. */
    public static final int SPEED = 2;
    private static final int LIT_HOLD_TICKS = 10;
    /** Side-popup button ids: Direction.ordinal(), plus 100 to cycle backwards. */
    public static final int BUTTON_SIDE_MODE_REVERSE = 100;

    /** Caches the last recipe found for an input. Per instance: client and server must not share it. */
    private final RecipeManager.CachedCheck<SingleRecipeInput, SmeltingRecipe> recipeCheck =
            RecipeManager.createCheck(RecipeType.SMELTING);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private boolean contentsDirty;
    private boolean statusDirty;
    private final FurnaceItemHandler inventory = new FurnaceItemHandler(this);
    private final FurnaceEnergyStorage energyStorage = new FurnaceEnergyStorage(this);
    private final AssemblerFaceMode[] sideModes = new AssemblerFaceMode[Direction.values().length];
    {
        Arrays.fill(sideModes, AssemblerFaceMode.OFF);
    }

    private final int[] progress = new int[LANES];
    private final int[] total = new int[LANES];
    private long energy;
    private int litTicks;

    /** Client render state: how hot the radiator currently is, 0..1, eased towards the lit state. */
    public float clientHeat;
    public float heatLastTime = -1.0F;

    public FluxiteFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLUXITE_FURNACE.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return this.inventory;
    }

    public void contentsChanged() {
        this.contentsDirty = true;
        this.setChanged();
    }

    // ── Upgrades ─────────────────────────────────────────────────────────────

    public int getSpeedPercent() {
        int percent = 0;
        for (int slot = UPGRADE_SLOT_A; slot <= UPGRADE_SLOT_B; slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (stack.getItem() instanceof SpeedUpgradeItem upgrade) {
                percent += UpgradeTiers.speedPercentForStack(upgrade.getTier(), stack.getCount());
            }
        }
        return percent;
    }

    public int getEfficiencyPercent() {
        int percent = 0;
        for (int slot = UPGRADE_SLOT_A; slot <= UPGRADE_SLOT_B; slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (stack.getItem() instanceof EfficiencyUpgradeItem upgrade) {
                percent += UpgradeTiers.efficiencyPercentForStack(upgrade.getTier(), stack.getCount());
            }
        }
        return Math.min(percent, 100);
    }

    public long getMaxEnergyStoredLong() {
        ItemStack stack = this.inventory.getStackInSlot(STORAGE_SLOT);
        long bonus = stack.getItem() instanceof StorageUpgradeItem upgrade
                ? UpgradeTiers.storageForStack(upgrade.getTier(), stack.getCount()) : 0L;
        return BASE_CAPACITY + bonus;
    }

    public long getEnergyStoredLong() {
        return Math.min(this.energy, getMaxEnergyStoredLong());
    }

    public void setEnergyStoredLong(long value) {
        long clamped = Math.max(0L, Math.min(value, getMaxEnergyStoredLong()));
        if (clamped != this.energy) {
            this.energy = clamped;
            this.statusDirty = true;
            this.setChanged();
        }
    }

    public int getProgress(int lane) {
        return this.progress[lane];
    }

    public int getRequiredTicks(int lane) {
        return Math.max(1, this.total[lane]);
    }

    // ── Sides ────────────────────────────────────────────────────────────────

    private Direction frontFace() {
        BlockState state = getBlockState();
        return state.hasProperty(FluxiteFurnaceBlock.FACING) ? state.getValue(FluxiteFurnaceBlock.FACING) : Direction.NORTH;
    }

    public boolean isConfigurable(Direction side) {
        return side != frontFace();
    }

    public AssemblerFaceMode getSideMode(Direction side) {
        return side == frontFace() ? AssemblerFaceMode.OFF : this.sideModes[side.get3DDataValue()];
    }

    public void cycleSideMode(Direction side, boolean forward) {
        if (!isConfigurable(side)) return;
        int index = side.get3DDataValue();
        this.sideModes[index] = forward ? this.sideModes[index].next() : this.sideModes[index].previous();
        this.statusDirty = true;
        this.setChanged();
        sync();
    }

    // ── Ticking ──────────────────────────────────────────────────────────────

    public static void serverTick(Level level, BlockPos pos, BlockState state, FluxiteFurnaceBlockEntity be) {
        boolean worked = false;
        for (int lane = 0; lane < LANES; lane++) {
            worked |= be.tickLane(level, lane);
        }
        be.pushOutputs(level, pos);

        be.litTicks = worked ? LIT_HOLD_TICKS : Math.max(0, be.litTicks - 1);
        boolean lit = be.litTicks > 0;
        if (state.getValue(FluxiteFurnaceBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(FluxiteFurnaceBlock.LIT, lit), 3);
        }
        be.sync();
    }

    /** Sends what changed to nearby clients: everything if a slot changed, else just the numbers. */
    private void sync() {
        if (this.level == null || this.level.isClientSide || !(this.contentsDirty || this.statusDirty)) return;
        BlockEntitySync.sendToTracking(this, this.contentsDirty
                ? ClientboundBlockEntityDataPacket.create(this)
                : ClientboundBlockEntityDataPacket.create(this, (be, registries) -> statusTag()));
        this.contentsDirty = false;
        this.statusDirty = false;
    }

    /** @return true if this lane consumed energy this tick */
    private boolean tickLane(Level level, int lane) {
        ItemStack input = this.inventory.getStackInSlot(lane);
        Optional<RecipeHolder<SmeltingRecipe>> recipe = input.isEmpty() ? Optional.empty()
                : this.recipeCheck.getRecipeFor(new SingleRecipeInput(input), level);
        if (recipe.isEmpty()) {
            if (this.progress[lane] != 0) {
                this.progress[lane] = 0;
                this.statusDirty = true;
            }
            return false;
        }
        ItemStack result = recipe.get().value().getResultItem(level.registryAccess());
        if (result.isEmpty() || !canAccept(lane + LANES, result)) return false;

        int cookingTime = recipe.get().value().getCookingTime();
        int ticks = Math.max(1, Math.round(cookingTime / (SPEED * (1.0F + getSpeedPercent() / 100.0F))));
        long costPerItem = UpgradeTiers.computeFinalCost(
                (long) COST_PER_LANE * Math.max(1, cookingTime / SPEED), 1.0, getEfficiencyPercent());
        long perTick = Math.max(1L, (long) Math.ceil(costPerItem / (double) ticks));
        // Heavy speed upgrades must not ask for more per tick than the buffer can ever hold.
        long capacity = getMaxEnergyStoredLong();
        if (perTick > capacity) {
            ticks = (int) Math.ceil(costPerItem / (double) capacity);
            perTick = (long) Math.ceil(costPerItem / (double) ticks);
        }
        this.total[lane] = ticks;
        if (this.energy < perTick) return false;

        this.energy -= perTick;
        this.statusDirty = true;
        if (++this.progress[lane] >= ticks) {
            this.progress[lane] = 0;
            this.inventory.extractItem(lane, 1, false);
            ItemStack out = this.inventory.getStackInSlot(lane + LANES);
            this.inventory.setStackInSlot(lane + LANES,
                    out.isEmpty() ? result.copy() : out.copyWithCount(out.getCount() + result.getCount()));
        }
        this.setChanged();
        return true;
    }

    private void pushOutputs(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            if (getSideMode(dir) != AssemblerFaceMode.PUSH) continue;
            IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.relative(dir), dir.getOpposite());
            if (target == null) continue;
            for (int slot = LANES; slot < LANES * 2; slot++) {
                ItemStack output = this.inventory.getStackInSlot(slot);
                if (output.isEmpty()) continue;
                ItemStack rest = ItemHandlerHelper.insertItemStacked(target, output.copy(), false);
                if (rest.getCount() != output.getCount()) this.inventory.setStackInSlot(slot, rest);
            }
        }
    }

    private boolean canAccept(int outputSlot, ItemStack result) {
        ItemStack out = this.inventory.getStackInSlot(outputSlot);
        if (out.isEmpty()) return true;
        return ItemStack.isSameItemSameComponents(out, result)
                && out.getCount() + result.getCount() <= out.getMaxStackSize();
    }

    /** Whether the stack has a smelting recipe (used to filter what may be put in the inputs). */
    public boolean isSmeltable(ItemStack stack) {
        return this.level != null && !stack.isEmpty()
                && this.recipeCheck.getRecipeFor(new SingleRecipeInput(stack), this.level).isPresent();
    }

    // ── Automation view ──────────────────────────────────────────────────────

    /** The in/out slots as seen from {@code side}; a face set to Off holds and accepts nothing.
     *  The mode is read on every call, so cached capabilities follow changes. */
    public IItemHandler externalHandler(@Nullable Direction side) {
        return new IItemHandler() {
            private boolean open() {
                return side == null || getSideMode(side) != AssemblerFaceMode.OFF;
            }

            @Override
            public int getSlots() {
                return LANES * 2;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return open() ? inventory.getStackInSlot(slot) : ItemStack.EMPTY;
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return open() && slot < LANES && isSmeltable(stack) ? inventory.insertItem(slot, stack, simulate) : stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return open() && slot >= LANES ? inventory.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return inventory.getSlotLimit(slot);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return open() && slot < LANES && isSmeltable(stack);
            }
        };
    }

    public IEnergyStorage getEnergyStorage() {
        return this.energyStorage;
    }

    // ── Persistence and client sync ──────────────────────────────────────────

    public void dropContents(Level level, BlockPos pos) {
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
        }
    }

    private CompoundTag statusTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Energy", this.energy);
        tag.putIntArray("Progress", this.progress);
        tag.putIntArray("Total", this.total);
        int[] modes = new int[this.sideModes.length];
        for (int i = 0; i < modes.length; i++) modes[i] = this.sideModes[i].ordinal();
        tag.putIntArray("SideModes", modes);
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", this.inventory.serializeNBT(registries));
        tag.merge(statusTag());
    }

    /** Also receives the numbers-only sync packet, so every key is optional. */
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Inventory")) this.inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        if (tag.contains("Energy")) this.energy = Math.max(0L, tag.getLong("Energy"));
        int[] saved = tag.getIntArray("Progress");
        for (int i = 0; i < LANES && i < saved.length; i++) this.progress[i] = saved[i];
        int[] ticks = tag.getIntArray("Total");
        for (int i = 0; i < LANES && i < ticks.length; i++) this.total[i] = ticks[i];
        int[] modes = tag.getIntArray("SideModes");
        AssemblerFaceMode[] values = AssemblerFaceMode.values();
        for (int i = 0; i < this.sideModes.length && i < modes.length; i++) {
            this.sideModes[i] = values[Math.max(0, Math.min(modes[i], values.length - 1))];
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ── Menu ─────────────────────────────────────────────────────────────────

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.fluxite_furnace");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new FluxiteFurnaceMenu(id, inventory, this);
    }

    // ── GeckoLib (no animations: the radiator heat is a render-time effect) ──

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
