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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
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
 * crossed the output boundary, averaged over the last second (see {@link #AVERAGE_WINDOW_TICKS}) so
 * bursty sources do not make the readout jump around (synced to clients for the monitor).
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
	/** Ticks the displayed throughput is averaged over (20 = one second). */
	public static final int AVERAGE_WINDOW_TICKS = 20;

	private long movedThisTick = 0L;
	/** Rolling average (FE/t) over the last {@link #AVERAGE_WINDOW_TICKS} ticks. */
	private long displayThroughput = 0L;
	private final long[] window = new long[AVERAGE_WINDOW_TICKS];
	private int windowIndex = 0;
	private long windowSum = 0L;
	private long budgetTick = -1L;
	private long lastSyncedThroughput = -1L;

	// Active faces, rebuilt only when a face mode changes, so the per-tick loops never touch
	// the EnumMap or look at disabled faces.
	private static final Direction[] NO_FACES = new Direction[0];
	private Direction[] inputFaces = NO_FACES;
	private Direction[] outputFaces = NO_FACES;
	// Cached neighbour energy capabilities (auto-invalidated by NeoForge), one slot per direction.
	@SuppressWarnings("unchecked")
	private final BlockCapabilityCache<IEnergyStorage, Direction>[] neighbourCaches = new BlockCapabilityCache[6];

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
		rebuildActiveFaces();
		setChangedAndSync();
		notifyNeighbors();
	}

	/** CC entry point: sets a face role directly. Returns false for the monitor face or a bad mode. */
	public boolean setFaceMode(Direction side, FluxmeterFaceMode mode) {
		if (!isConfigurable(side)) return false;
		faces.put(side, mode);
		rebuildActiveFaces();
		setChangedAndSync();
		notifyNeighbors();
		return true;
	}

	private void rebuildActiveFaces() {
		java.util.ArrayList<Direction> in = new java.util.ArrayList<>(6);
		java.util.ArrayList<Direction> out = new java.util.ArrayList<>(6);
		for (Direction direction : Direction.values()) {
			FluxmeterFaceMode mode = faces.get(direction);
			if (mode == FluxmeterFaceMode.INPUT) in.add(direction);
			else if (mode == FluxmeterFaceMode.OUTPUT) out.add(direction);
		}
		inputFaces = in.isEmpty() ? NO_FACES : in.toArray(new Direction[0]);
		outputFaces = out.isEmpty() ? NO_FACES : out.toArray(new Direction[0]);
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

	/** FE/t that crossed the output boundary, averaged over the last second. */
	public long getThroughput() {
		return displayThroughput;
	}

	// Client-side render caches (the monitor redraws every frame; the text only changes a couple
	// of times a second).
	private long cachedLinesFor = Long.MIN_VALUE;
	private String[] cachedLines = {"0", "RF/t"};
	/** Monitor readout for the current averaged throughput, rebuilt only when the value changes. */
	public String[] getReadoutLines() {
		if (cachedLinesFor != displayThroughput) {
			cachedLines = throughputLines(displayThroughput);
			cachedLinesFor = displayThroughput;
		}
		return cachedLines;
	}
	/** Caption trimmed to the monitor width; owned by the renderer, cached here per block. */
	public String cachedFittedLabel = "";
	public String cachedFittedLabelFor = null;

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

		// Nothing to move without at least one input and one output face: skip all capability work.
		if (inputFaces.length > 0 && outputFaces.length > 0) {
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
		}

		// The readout is an average, so it only needs publishing twice a second. setChanged (disk
		// save + comparator update) is done here, not on every transfer.
		if (level.getGameTime() % 10 == 0 && displayThroughput != lastSyncedThroughput) {
			lastSyncedThroughput = displayThroughput;
			setChanged();
			BlockEntitySync.syncToClients(this);
		}
	}

	/** Closes out the previous tick: pushes its total into the rolling window and refreshes the
	 *  averaged display value; also resets the per-tick budget. */
	private void ensureTick() {
		Level level = this.level;
		if (level == null) return;
		long tick = level.getGameTime();
		if (tick == budgetTick) return;

		if (budgetTick < 0L) {
			// First tick after load: seed the window with the saved reading so the monitor does
			// not drop to 0 and climb back up.
			java.util.Arrays.fill(window, displayThroughput);
			windowSum = displayThroughput * AVERAGE_WINDOW_TICKS;
		} else {
			pushSample(movedThisTick);
			// Ticks nobody ran this meter (unloaded / skipped) count as idle.
			long idle = Math.min(tick - budgetTick - 1L, AVERAGE_WINDOW_TICKS);
			for (long i = 0; i < idle; i++) pushSample(0L);
		}
		budgetTick = tick;
		movedThisTick = 0L;
		// Rounded, so a trickle of a few RF per second still shows as something.
		displayThroughput = (windowSum + AVERAGE_WINDOW_TICKS / 2) / AVERAGE_WINDOW_TICKS;
	}

	private void pushSample(long moved) {
		windowSum += moved - window[windowIndex];
		window[windowIndex] = moved;
		windowIndex = (windowIndex + 1) % AVERAGE_WINDOW_TICKS;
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
	}

	/** Simulated free space across all output faces, capped at {@code max}. */
	private long outputCapacity(long max) {
		long total = 0L;
		for (Direction direction : outputFaces) {
			if (total >= max) break;
			IEnergyStorage target = neighbour(direction);
			if (target == null || !target.canReceive()) continue;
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
		for (Direction direction : outputFaces) {
			if (remaining <= 0) break;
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
		for (Direction direction : inputFaces) {
			if (total >= max) break;
			IEnergyStorage source = neighbour(direction);
			if (source == null || !source.canExtract()) continue;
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
		for (Direction direction : inputFaces) {
			if (remaining <= 0) break;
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
		if (!(this.level instanceof ServerLevel serverLevel)) return null;
		int index = direction.ordinal();
		BlockCapabilityCache<IEnergyStorage, Direction> cache = neighbourCaches[index];
		if (cache == null) {
			cache = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, serverLevel,
					worldPosition.relative(direction), direction.getOpposite());
			neighbourCaches[index] = cache;
		}
		return cache.getCapability();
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
		rebuildActiveFaces();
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
