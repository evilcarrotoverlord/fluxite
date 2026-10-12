package com.fluxite.block;

import com.fluxite.data.OreYield;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.energy.OreAssemblerEnergyStorage;
import com.fluxite.inventory.OreAssemblerItemHandler;
import com.fluxite.item.EfficiencyUpgradeItem;
import com.fluxite.item.SpeedUpgradeItem;
import com.fluxite.item.StorageUpgradeItem;
import com.fluxite.menu.OreAssemblerMenu;
import com.fluxite.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The Ore Assembler: feeds on a block of ore and slowly grows more of the same thing.
 *
* <p>The input ore sets the rate - see {@link OreYield}. Every tick the machine draws energy and
 * adds the ore's yield to a progress bar worth {@link OreYield#PROGRESS_TARGET}. A full bar yields
 * one block of the loaded ore, so a cycle costs {@link #BASE_ENERGY_PER_TICK} per tick: the total
 * for a cycle is proportional to how long that ore takes to grow. Speed upgrades shorten the
 * cycle without reducing its total cost, so FE/t rises with speed, exactly as on the assembler.
 */
public class OreAssemblerBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity, IEnergyStorageLong {

    public static final int ORE_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;
    public static final int BATTERY_SLOT = 2;
    public static final int UPGRADE_SLOT_A = 3;
    public static final int UPGRADE_SLOT_B = 4;
    public static final int SLOT_COUNT = 5;

/** 80 ticks of the base draw, so it survives a short power gap without stalling forever.
     *  Scaled with {@link #BASE_ENERGY_PER_TICK} - at 1M FE/tick an 8M buffer would only cover
     *  8 ticks and the machine would stutter constantly without a pipe feeding it. */
    public static final long BASE_CAPACITY = 80_000_000L;
    /** Flat cost of one tick of growth. */
    public static final long BASE_ENERGY_PER_TICK = 1_000_000L;

    public static final Direction[] CONFIGURABLE_SIDES = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN
    };

    public static final int BUTTON_SIDE_MODE_BASE = 0;
    public static final int BUTTON_SIDE_MODE_REVERSE = 100;

    private final OreAssemblerItemHandler itemHandler = new OreAssemblerItemHandler(this);
    private final OreAssemblerEnergyStorage energyStorage = new OreAssemblerEnergyStorage(this);
    private final AssemblerFaceMode[] sideModes = new AssemblerFaceMode[6];
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private long storedEnergy;
    private int progress;
    private int yieldPerTick;
    private long energyPerTick;
    private boolean running;

    /** Client-only drill angle. Never synced or saved. */
    public float clientBeamAngle;

    {
        java.util.Arrays.fill(sideModes, AssemblerFaceMode.OFF);
    }

    public OreAssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ORE_ASSEMBLER.get(), pos, state);
    }

    // ---- GeckoLib ------------------------------------------------------------------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ---- Ticking -------------------------------------------------------------------

    public static void serverTick(Level level, BlockPos pos, BlockState state, OreAssemblerBlockEntity be) {
        be.tick(level, pos, state);
    }

    private void tick(Level level, BlockPos pos, BlockState state) {
        boolean dirty = false;
        boolean wasRunning = running;
        running = false;

        ItemStack ore = itemHandler.getStackInSlot(ORE_SLOT);
        boolean canGrow = false;
        int growRate = 0;

if (level instanceof ServerLevel serverLevel && !ore.isEmpty()) {
            Block oreBlock = ore.getItem() instanceof BlockItem blockItem ? blockItem.getBlock() : null;
            if (oreBlock != null) {
                OreYield.Info info = OreYield.of(serverLevel, oreBlock);
                if (info.valid()) {
                    // Same shape as the assembler: speed shortens the cycle while the total cost
                    // for the cycle stays put, so FE/t climbs with speed instead of staying flat.
                    int baseTicks = Math.max(1, (int) Math.round(OreYield.PROGRESS_TARGET / (double) info.perTick()));
                    int cycleTicks = Math.max(1, (int) Math.round(baseTicks / (1.0 + speedPercent() / 100.0)));
                    growRate = Math.max(1, (int) Math.round(OreYield.PROGRESS_TARGET / (double) cycleTicks));
                    energyPerTick = Math.max(1L, applyEfficiency(
                            (long) Math.round(BASE_ENERGY_PER_TICK * baseTicks * speedPowerMultiplier())) / cycleTicks);
                    canGrow = true;
                }
            }
        }

        if (canGrow && storedEnergy >= energyPerTick && outputHasRoom(ore)) {
            storedEnergy -= energyPerTick;
            progress += growRate;
            running = true;
            dirty = true;
            if (progress >= OreYield.PROGRESS_TARGET) {
                produceOne(ore);
                progress = 0;
            }
        }

        if (yieldPerTick != growRate) {
            yieldPerTick = growRate;
            dirty = true;
        }

        if (!canGrow) {
            // No ore, or an ore that doesn't generate: nothing accumulates.
            if (progress != 0) {
                progress = 0;
                dirty = true;
            }
            if (energyPerTick != 0L) {
                energyPerTick = 0L;
                dirty = true;
            }
        }

        if (wasRunning != running) {
            updateRunningState(level, pos, state);
            dirty = true;
        }

        if (dirty) setChangedAndSync();

        tryAutoIO(level, pos);
    }

/** A completed bar yields exactly one block of whatever is loaded. */
    private void produceOne(ItemStack ore) {
        ItemStack output = itemHandler.getStackInSlot(OUTPUT_SLOT);
        if (output.isEmpty()) {
            ItemStack result = ore.copy();
            result.setCount(1);
            itemHandler.setStackInSlot(OUTPUT_SLOT, result);
        } else {
            output.grow(1);
            itemHandler.setStackInSlot(OUTPUT_SLOT, output);
        }
    }

    private boolean outputHasRoom(ItemStack ore) {
        ItemStack output = itemHandler.getStackInSlot(OUTPUT_SLOT);
        return output.isEmpty()
                || (ItemStack.isSameItemSameComponents(output, ore) && output.getCount() < output.getMaxStackSize());
    }

    private void updateRunningState(Level level, BlockPos pos, BlockState state) {
        if (state.hasProperty(OreAssemblerBlock.RUNNING) && state.getValue(OreAssemblerBlock.RUNNING) != running) {
            level.setBlock(pos, state.setValue(OreAssemblerBlock.RUNNING, running), Block.UPDATE_CLIENTS);
        }
    }

    private void tryAutoIO(Level level, BlockPos pos) {
        for (Direction dir : CONFIGURABLE_SIDES) {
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

    // ---- Upgrades / energy ---------------------------------------------------------

    private int speedPercent() {
        int percent = 0;
        ItemStack a = itemHandler.getStackInSlot(UPGRADE_SLOT_A);
        if (a.getItem() instanceof SpeedUpgradeItem up) percent += UpgradeTiers.speedPercentForStack(up.getTier(), a.getCount());
        ItemStack b = itemHandler.getStackInSlot(UPGRADE_SLOT_B);
        if (b.getItem() instanceof SpeedUpgradeItem up) percent += UpgradeTiers.speedPercentForStack(up.getTier(), b.getCount());
        return percent;
    }

    public int getSpeedPercent() {
        return speedPercent();
    }

    /**
 * How much a speed upgrade multiplies the whole cycle's power draw.
 *
 * <p>Deliberately NOT the assembler's rule. There, speed only shortens the duration while the
 * craft's total cost stays fixed, so FE/t rises but an ore costs the same however fast you make
 * it. Here every 1% of speed above stock adds 2% more power, so 101% speed draws 102% power and
 * 250% draws 400%.
 *
 * <p>No floor needed - at zero speed bonus this is exactly 1x.
 */
private double speedPowerMultiplier() {
    return 1.0 + 2.0 * (speedPercent() / 100.0);
}

private int efficiencyPercent() {
        int percent = 0;
        ItemStack a = itemHandler.getStackInSlot(UPGRADE_SLOT_A);
        if (a.getItem() instanceof EfficiencyUpgradeItem up) percent += UpgradeTiers.efficiencyPercentForStack(up.getTier(), a.getCount());
        ItemStack b = itemHandler.getStackInSlot(UPGRADE_SLOT_B);
        if (b.getItem() instanceof EfficiencyUpgradeItem up) percent += UpgradeTiers.efficiencyPercentForStack(up.getTier(), b.getCount());
        return Math.min(percent, 100);
    }

    public int getEfficiencyPercent() {
        return efficiencyPercent();
    }

    private long applyEfficiency(long baseCost) {
        int eff = efficiencyPercent();
        double afterEff = baseCost * (1.0 - eff / 100.0);
        double floor = baseCost * UpgradeTiers.MIN_POWER_COST_FRACTION;
        return Math.max(1L, Math.round(Math.max(afterEff, floor)));
    }

    private long bonusCapacity() {
        ItemStack stack = itemHandler.getStackInSlot(BATTERY_SLOT);
        if (stack.getItem() instanceof StorageUpgradeItem upgrade) {
            return UpgradeTiers.storageForStack(upgrade.getTier(), stack.getCount());
        }
        return 0L;
    }

    public long getMaxEnergyStoredLong() {
        return BASE_CAPACITY + bonusCapacity();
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

    public int getProgress() {
        return progress;
    }

    public int getYieldPerTick() {
        return yieldPerTick;
    }

    public long getEnergyPerTick() {
        return energyPerTick;
    }

    public boolean isRunning() {
        return running;
    }

    public ItemStack getOreStack() {
        return itemHandler.getStackInSlot(ORE_SLOT);
    }

    // ---- Side config ---------------------------------------------------------------

    private Direction frontFace() {
        BlockState state = getBlockState();
        return state.hasProperty(OreAssemblerBlock.FACING) ? state.getValue(OreAssemblerBlock.FACING) : Direction.NORTH;
    }

    public AssemblerFaceMode getSideMode(Direction side) {
        if (side == frontFace()) return AssemblerFaceMode.OFF;
        return sideModes[side.get3DDataValue()];
    }

    public boolean isConfigurable(Direction side) {
        if (side == frontFace()) return false;
        for (Direction d : CONFIGURABLE_SIDES) {
            if (d == side) return true;
        }
        return false;
    }

    public void cycleSideMode(Direction side, boolean forward) {
        if (!isConfigurable(side)) return;
        int index = side.get3DDataValue();
        sideModes[index] = forward ? sideModes[index].next() : sideModes[index].previous();
        setChangedAndSync();
    }

    // ---- Accessors / sync ----------------------------------------------------------

    public OreAssemblerItemHandler getItemHandler() {
        return itemHandler;
    }

    public OreAssemblerEnergyStorage getEnergyStorage() {
        return energyStorage;
    }

    public void invalidateRecipeCache() {
    }

    public void syncContentsChanged() {
        setChangedAndSync();
    }

    private void setChangedAndSync() {
        setChanged();
        BlockEntitySync.syncToClients(this);
    }

    public void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            ItemStack stack = itemHandler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Block.popResource(level, pos, stack);
            }
        }
    }

    // ---- Serialization -------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", itemHandler.serializeNBT(registries));
        tag.putLong("Energy", storedEnergy);
        tag.putInt("Progress", progress);
tag.putInt("YieldPerTick", yieldPerTick);
        tag.putLong("EnergyPerTick", energyPerTick);
        // The client renderer drives the drill spin and the beam tint off isRunning(), and that
        // is not derivable client-side, so it has to travel with the sync payload.
        tag.putBoolean("Running", running);
        int[] modes = new int[sideModes.length];
        for (int i = 0; i < sideModes.length; i++) {
            modes[i] = sideModes[i].ordinal();
        }
        tag.putIntArray("SideModes", modes);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Items")) {
            itemHandler.deserializeNBT(registries, tag.getCompound("Items"));
        }
        storedEnergy = tag.getLong("Energy");
        progress = tag.getInt("Progress");
yieldPerTick = tag.getInt("YieldPerTick");
        energyPerTick = tag.getLong("EnergyPerTick");
        running = tag.getBoolean("Running");
        int[] modes = tag.getIntArray("SideModes");
        for (int i = 0; i < sideModes.length && i < modes.length; i++) {
            int ordinal = Math.max(0, Math.min(modes[i], AssemblerFaceMode.values().length - 1));
            sideModes[i] = AssemblerFaceMode.values()[ordinal];
        }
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

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.ore_assembler");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new OreAssemblerMenu(containerId, playerInventory, this);
    }
}
