package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumMap;
import java.util.Locale;

/**
 * Inline energy meter. Energy is pulled from faces set to INPUT and pushed out of faces set to
 * OUTPUT, with an optional per-tick cap. Nothing is stored: a move is only performed after the
 * output side has accepted the amount, so the meter cannot void energy. Throughput is the FE that
 * crossed the output boundary during the previous tick (synced to clients for the monitor).
 */
public class FluxmeterBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity {

	public static final int BUTTON_SIDE_MODE_BASE = 0;
	public static final int BUTTON_SIDE_MODE_REVERSE = 100;
	public static final int BUTTON_TOGGLE_LIMIT = 200;
	public static final long DEFAULT_LIMIT = 1_000_000L;
	public static final long MAX_LIMIT = 1_000_000_000_000_000L;
	/** Longest user label the monitor will accept; the renderer trims it further to fit. */
	public static final int MAX_LABEL_LENGTH = 9;

	private static final String[] SUFFIXES = {"", "K", "M", "G", "T", "P"};

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final EnumMap<Direction, FluxmeterFaceMode> faces = new EnumMap<>(Direction.class);
	private final EnumMap<Direction, FaceStorage> storages = new EnumMap<>(Direction.class);

	private long limit = DEFAULT_LIMIT;
	private boolean limitEnabled = false;
	private String label = "";
	private long movedThisTick = 0L;
	private long displayThroughput = 0L;
	private long budgetTick = -1L;
	private long lastSyncedThroughput = -1L;

	/** Breaks the recursion when two meters are wired output-to-input in a loop. */
	private boolean forwarding = false;

	public FluxmeterBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.FLUXMETER_BE.get(), pos, state);
		for (Direction direction : Direction.values()) {
			faces.put(direction, FluxmeterFaceMode.DISABLED);
			storages.put(direction, new FaceStorage(direction));
		}
	}

	// ---------------------------------------------------------------
	// Side configuration
	// ---------------------------------------------------------------

	public FluxmeterFaceMode getFaceMode(Direction side) {
		return faces.get(side);
	}

	/** The monitor (front/FACING) face can never carry energy. */
	public boolean isConfigurable(Direction side) {
		return side != null && side != getFront();
	}

	public Direction getFront() {
		BlockState state = getBlockState();
		return state.hasProperty(FluxmeterBlock.FACING) ? state.getValue(FluxmeterBlock.FACING) : Direction.NORTH;
	}

	public void cycleFace(Direction side, boolean forward) {
		if (!isConfigurable(side)) return;
		faces.put(side, forward ? getFaceMode(side).next() : getFaceMode(side).previous());
		setChangedAndSync();
		notifyNeighbors();
	}

	/** CC entry point: sets a face role directly. Returns false for the monitor face or a bad mode. */
	public boolean setFaceMode(Direction side, FluxmeterFaceMode mode) {
		if (!isConfigurable(side)) return false;
		faces.put(side, mode);
		setChangedAndSync();
		notifyNeighbors();
		return true;
	}

	private void notifyNeighbors() {
		Level level = this.level;
		if (level == null || level.isClientSide || isRemoved()) return;
		BlockState state = getBlockState();
		// A face mode decides whether that side exposes an energy capability at all. Modded
		// cables (Mekanism et al.) cache the neighbour's capability per side, so they must be
		// told the capability changed or an existing cable keeps its old connection until it is
		// replaced. Newly placed cables query fresh, which is why only old ones looked stuck.
		level.invalidateCapabilities(worldPosition);
		level.updateNeighborsAt(worldPosition, state.getBlock());
		// Also nudge each adjacent block so vanilla/other mods re-evaluate without a block update.
		for (Direction dir : Direction.values()) {
			BlockPos neighbor = worldPosition.relative(dir);
			BlockState ns = level.getBlockState(neighbor);
			if (!ns.isAir()) {
				level.neighborChanged(neighbor, state.getBlock(), worldPosition);
			}
		}
	}

	// ---------------------------------------------------------------
	// Limit + throughput
	// ---------------------------------------------------------------

	public long getLimit() {
		return limit;
	}

	public boolean isLimitEnabled() {
		return limitEnabled;
	}

	public void setLimitValue(long value) {
		limit = Math.max(0L, Math.min(MAX_LIMIT, value));
		setChangedAndSync();
	}

	public void setLimitEnabled(boolean enabled) {
		limitEnabled = enabled;
		setChangedAndSync();
	}

	public void toggleLimit() {
		setLimitEnabled(!limitEnabled);
	}

	/** Optional custom caption shown on the monitor below the throughput readout. */
	public String getLabel() {
		return label;
	}

	/** Stores the caption, trimmed and capped; the renderer fits the final width to the monitor. */
	public void setLabel(String value) {
		String cleaned = value == null ? "" : value.strip();
		if (cleaned.length() > MAX_LABEL_LENGTH) {
			cleaned = cleaned.substring(0, MAX_LABEL_LENGTH);
		}
		if (cleaned.equals(label)) return;
		label = cleaned;
		setChangedAndSync();
	}

	/** FE that crossed the output boundary during the previous tick. */
	public long getThroughput() {
		return displayThroughput;
	}

	/** Top line = number, bottom line = unit (e.g. {"1.5", "MRF/t"}), for the monitor and GUI. */
	public static String[] throughputLines(long value) {
		long clamped = Math.max(0L, value);
		if (clamped < 1000) return new String[]{Long.toString(clamped), "RF/t"};
		double scaled = clamped;
		int index = 0;
		while (scaled >= 1000.0 && index < SUFFIXES.length - 1) {
			scaled /= 1000.0;
			index++;
		}
		String number = scaled < 10 ? String.format(Locale.ROOT, "%.2f", scaled)
				: scaled < 100 ? String.format(Locale.ROOT, "%.1f", scaled)
				: String.format(Locale.ROOT, "%.0f", scaled);
		return new String[]{number, SUFFIXES[index] + "RF/t"};
	}

	// ---------------------------------------------------------------
	// Energy movement
	// ---------------------------------------------------------------

	public IEnergyStorage getStorage(Direction side) {
		if (side == null || !isConfigurable(side)) return null;
		if (!getFaceMode(side).isActive()) return null;
		return storages.get(side);
	}

	private final class FaceStorage implements IEnergyStorage {

		private final Direction side;

		private FaceStorage(Direction side) {
			this.side = side;
		}

		@Override
		public int receiveEnergy(int maxReceive, boolean simulate) {
			if (maxReceive <= 0 || !canReceive() || forwarding) return 0;
			forwarding = true;
			try {
				ensureTick();
				long capped = Math.min(maxReceive, remainingBudget());
				long possible = Math.min(capped, outputCapacity(capped));
				// IEnergyStorage reports int, so never move more than we can report back.
				possible = Math.min(possible, Integer.MAX_VALUE);
				if (possible <= 0) return 0;
				if (simulate) return (int) possible;
				long moved = pushToOutputs(possible);
				countMoved(moved);
				return (int) Math.min(moved, Integer.MAX_VALUE);
			} finally {
				forwarding = false;
			}
		}

		@Override
		public int extractEnergy(int maxExtract, boolean simulate) {
			if (maxExtract <= 0 || !canExtract() || forwarding) return 0;
			forwarding = true;
			try {
				ensureTick();
				long capped = Math.min(maxExtract, remainingBudget());
				// IEnergyStorage reports int, so never move more than we can report back.
				capped = Math.min(capped, Integer.MAX_VALUE);
				long pulled = extractFromInputs(capped, simulate);
				if (!simulate) countMoved(pulled);
				return (int) Math.min(pulled, Integer.MAX_VALUE);
			} finally {
				forwarding = false;
			}
		}

		@Override
		public int getEnergyStored() {
			return 0;
		}

		@Override
		public int getMaxEnergyStored() {
			return 0;
		}

		@Override
		public boolean canExtract() {
			return getFaceMode(side) == FluxmeterFaceMode.OUTPUT;
		}

		@Override
		public boolean canReceive() {
			return getFaceMode(side) == FluxmeterFaceMode.INPUT;
		}
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, FluxmeterBlockEntity meter) {
		meter.tick();
	}

	private void tick() {
		ensureTick();
		Level level = this.level;
		if (level == null) return;

		forwarding = true;
		try {
			long budget = remainingBudget();
			long capacity = budget <= 0 ? 0L : Math.min(budget, outputCapacity(budget));
			if (capacity > 0) {
				long pulled = extractFromInputs(capacity, false);
				if (pulled > 0) {
					long pushed = pushToOutputs(pulled);
					countMoved(pushed);
					if (pushed < pulled) refundInputs(pulled - pushed);
				}
			}
		} finally {
			forwarding = false;
		}

		long tick = level.getGameTime();
		if (tick % 10 == 0 && displayThroughput != lastSyncedThroughput) {
			lastSyncedThroughput = displayThroughput;
			BlockEntitySync.syncToClients(this);
		}
	}

	/** Resets the per-tick budget; also latches the previous tick's total into the display value. */
	private void ensureTick() {
		Level level = this.level;
		if (level == null) return;
		long tick = level.getGameTime();
		if (tick == budgetTick) return;
		budgetTick = tick;
		displayThroughput = movedThisTick;
		movedThisTick = 0L;
	}

	private long remainingBudget() {
		// Unlimited uses a high finite ceiling so chunked int-API transfers stay bounded.
		// 1 TRF/t = 466 int-max chunks, well above the old 2.147 GRF/t int-call limit.
		long budget = limitEnabled ? limit : 1_000_000_000_000L;
		return Math.max(0L, budget - movedThisTick);
	}

	private void countMoved(long amount) {
		if (amount <= 0) return;
		movedThisTick += amount;
		setChanged();
	}

	/** Simulated free space across all output faces, capped at {@code max}. */
	private long outputCapacity(long max) {
		long total = 0L;
		for (Direction direction : Direction.values()) {
			if (total >= max) break;
			if (getFaceMode(direction) != FluxmeterFaceMode.OUTPUT) continue;
			IEnergyStorage target = neighbour(direction);
			if (target == null || !target.canReceive()) continue;
			long faceMax = max - total;
			while (total < max) {
				int request = (int) Math.min(max - total, Integer.MAX_VALUE);
				int accepted = target.receiveEnergy(request, true);
				if (accepted <= 0) break;
				total += accepted;
				if (accepted < request) break;
				// Bound by `max` so this cannot loop forever; allows >int max/tick when budget permits.
			}
		}
		return total;
	}

	private long pushToOutputs(long amount) {
		long remaining = amount;
		long moved = 0L;
		for (Direction direction : Direction.values()) {
			if (remaining <= 0) break;
			if (getFaceMode(direction) != FluxmeterFaceMode.OUTPUT) continue;
			IEnergyStorage target = neighbour(direction);
			if (target == null || !target.canReceive()) continue;
			while (remaining > 0) {
				int request = (int) Math.min(remaining, Integer.MAX_VALUE);
				int accepted = target.receiveEnergy(request, false);
				if (accepted <= 0) break;
				remaining -= accepted;
				moved += accepted;
				if (accepted < request) break;
			}
		}
		return moved;
	}

	private long extractFromInputs(long max, boolean simulate) {
		long total = 0L;
		for (Direction direction : Direction.values()) {
			if (total >= max) break;
			if (getFaceMode(direction) != FluxmeterFaceMode.INPUT) continue;
			IEnergyStorage source = neighbour(direction);
			if (source == null || !source.canExtract()) continue;
			long faceMax = max - total;
			while (total < max) {
				int request = (int) Math.min(max - total, Integer.MAX_VALUE);
				int pulled = source.extractEnergy(request, simulate);
				if (pulled <= 0) break;
				total += pulled;
				if (pulled < request) break;
				// Bound by `max` so this cannot loop forever; allows >int max/tick when budget permits.
			}
		}
		return total;
	}

	private void refundInputs(long amount) {
		long remaining = amount;
		for (Direction direction : Direction.values()) {
			if (remaining <= 0) break;
			if (getFaceMode(direction) != FluxmeterFaceMode.INPUT) continue;
			IEnergyStorage target = neighbour(direction);
			if (target == null || !target.canReceive()) continue;
			while (remaining > 0) {
				int request = (int) Math.min(remaining, Integer.MAX_VALUE);
				int accepted = target.receiveEnergy(request, false);
				if (accepted <= 0) break;
				remaining -= accepted;
				if (accepted < request) break;
			}
		}
	}

	private IEnergyStorage neighbour(Direction direction) {
		Level level = this.level;
		if (level == null) return null;
		return level.getCapability(Capabilities.EnergyStorage.BLOCK,
				worldPosition.relative(direction), direction.getOpposite());
	}

	// ---------------------------------------------------------------
	// Menu
	// ---------------------------------------------------------------

	@Override
	public Component getDisplayName() {
		return Component.translatable("container.fluxite.fluxmeter");
	}

	@Override
	public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
		return new com.fluxite.menu.FluxmeterMenu(id, inventory, this);
	}

	// ---------------------------------------------------------------
	// GeoBlockEntity - static model
	// ---------------------------------------------------------------

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	// ---------------------------------------------------------------
	// Persistence + client sync
	// ---------------------------------------------------------------

	private void setChangedAndSync() {
		setChanged();
		BlockEntitySync.syncToClients(this);
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		int[] modes = new int[Direction.values().length];
		for (Direction direction : Direction.values()) {
			modes[direction.get3DDataValue()] = getFaceMode(direction).ordinal();
		}
		tag.putIntArray("Faces", modes);
		tag.putLong("Limit", limit);
		tag.putBoolean("LimitEnabled", limitEnabled);
		tag.putLong("Throughput", displayThroughput);
		tag.putString("Label", label);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		int[] modes = tag.getIntArray("Faces");
		for (Direction direction : Direction.values()) {
			int index = direction.get3DDataValue();
			FluxmeterFaceMode mode = index < modes.length
					? FluxmeterFaceMode.values()[Math.floorMod(modes[index], FluxmeterFaceMode.values().length)]
					: FluxmeterFaceMode.DISABLED;
			faces.put(direction, mode);
		}
		// Front/monitor face can never carry energy, regardless of saved data or rotation.
		BlockState state = getBlockState();
		Direction front = state.hasProperty(FluxmeterBlock.FACING) ? state.getValue(FluxmeterBlock.FACING) : Direction.NORTH;
		faces.put(front, FluxmeterFaceMode.DISABLED);
		limit = Math.max(0L, Math.min(MAX_LIMIT, tag.getLong("Limit")));
		if (limit == 0L && !tag.contains("Limit")) limit = DEFAULT_LIMIT;
		limitEnabled = tag.getBoolean("LimitEnabled");
		displayThroughput = Math.max(0L, tag.getLong("Throughput"));
		label = tag.getString("Label");
		if (label.length() > MAX_LABEL_LENGTH) {
			label = label.substring(0, MAX_LABEL_LENGTH);
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		saveAdditional(tag, registries);
		return tag;
	}

	@Override
	public void onLoad() {
		super.onLoad();
		notifyNeighbors();
	}

	@Override
	public void setRemoved() {
		// Deliberately NOT notifyNeighbors() here. setRemoved also runs while a chunk is being
		// unloaded, and notifying neighbours from that path asks the level for blocks around this
		// position - including this block entity's own chunk, which the chunk source no longer has
		// a holder for and therefore has to load again. MinecraftServer's shutdown loop keeps
		// ticking until no chunk work is outstanding, so reloading on every unload made quitting a
		// world spin forever with no log output. Breaking the block itself already triggers
		// vanilla's own neighbour update; the capability re-nudge is only needed while the block is
		// still there, which is why cycleFace()/setFaceMode()/onLoad() keep it.
		super.setRemoved();
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
		loadAdditional(tag, registries);
	}
}
