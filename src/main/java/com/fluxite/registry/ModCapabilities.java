package com.fluxite.registry;

import com.fluxite.FluxiteMod;
import com.fluxite.block.AssemblerFaceMode;
import com.fluxite.block.FluxiteAssemblerBlockEntity;
import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.energy.AbilityCoreEnergyStorage;
import com.fluxite.energy.BatteryItemEnergyStorage;
import com.fluxite.energy.IEnergyStorageLong;
import com.fluxite.compat.curios.FluxiteCuriosCompat;
import com.fluxite.compat.computercraft.ComputerCraftCompat;
import com.fluxite.compat.draconicevolution.DraconicEvolutionCompat;
import com.fluxite.block.TransformerBlock;
import com.fluxite.block.HeaterBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;

/** Registers each energy/item store as a capability - without it they exist in code but
 *  nothing external (cables, chargers, hoppers) can find them. */
public final class ModCapabilities {

    private ModCapabilities() {}

    /** Long-backed energy readout of a receiver structure (transformer/capacitor/receiver),
     *  exposed on every side so in-world overlays can show stored energy beyond the int
     *  IEnergyStorage capability's ~2.1G limit. Read-only, like the structure itself. */
    public static final BlockCapability<IEnergyStorageLong, Direction> ENERGY_STORAGE_LONG =
            BlockCapability.createSided(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "energy_storage_long"),
                    IEnergyStorageLong.class
            );

    /** OFF assembler faces still expose an item handler (so pipes connecting to a face that is
     *  later turned on don't lose their link) but it holds nothing and accepts nothing. */
    private static final IItemHandler NO_ITEMS = new IItemHandler() {
        @Override public int getSlots() { return 0; }
        @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
    };

	/** A configurable assembler face accepts item input unless it is OFF (NEUTRAL and PUSH both
	 *  accept input; PUSH additionally exports the result out this face). */
	private static boolean isAssemblerFaceAccepting(FluxiteAssemblerBlockEntity be, Direction side) {
		return be.getSideMode(side) != AssemblerFaceMode.OFF;
	}

	/** Same face rule as the assembler, for the ore assembler. */
	private static boolean isOreAssemblerFaceAccepting(OreAssemblerBlockEntity be, Direction side) {
		return be.getSideMode(side) != AssemblerFaceMode.OFF;
	}

	/** Exposes only the first {@code visibleCount} slots of {@code delegate}. Hides upgrade/battery
	 *  slots from external automation so AE2 blocking mode (which scans all visible slots) does not
	 *  mistake installed upgrades for pattern inputs clogging the machine. */
	private static IItemHandler visibleSlots(IItemHandler delegate, int visibleCount) {
		return new IItemHandler() {
			@Override
			public int getSlots() {
				return Math.min(visibleCount, delegate.getSlots());
			}

			@Override
			public ItemStack getStackInSlot(int slot) {
				return slot >= 0 && slot < getSlots() ? delegate.getStackInSlot(slot) : ItemStack.EMPTY;
			}

			@Override
			public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
				return slot >= 0 && slot < getSlots() ? delegate.insertItem(slot, stack, simulate) : stack;
			}

			@Override
			public ItemStack extractItem(int slot, int amount, boolean simulate) {
				return slot >= 0 && slot < getSlots() ? delegate.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
			}

			@Override
			public int getSlotLimit(int slot) {
				return slot >= 0 && slot < getSlots() ? delegate.getSlotLimit(slot) : 0;
			}

			@Override
			public boolean isItemValid(int slot, ItemStack stack) {
				return slot >= 0 && slot < getSlots() && delegate.isItemValid(slot, stack);
			}
		};
	}

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerItem(
                Capabilities.EnergyStorage.ITEM,
                (stack, ctx) -> new AbilityCoreEnergyStorage(stack),
                ModItems.ABILITY_CORE.get()
        );

        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.ORE_ASSEMBLER.get(),
                (be, side) -> be.getEnergyStorage()
        );
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.HEATER_BE.get(),
                (be, side) -> be
        );
		event.registerBlockEntity(
				Capabilities.ItemHandler.BLOCK,
				ModBlockEntities.ORE_ASSEMBLER.get(),
				(be, side) -> side != null && !isOreAssemblerFaceAccepting(be, side)
						? NO_ITEMS
						: visibleSlots(be.getItemHandler(), OreAssemblerBlockEntity.SLOT_COUNT - 3)
		);

		event.registerBlockEntity(
				Capabilities.EnergyStorage.BLOCK,
				ModBlockEntities.FLUXITE_ASSEMBLER.get(),
				(be, side) -> be.getEnergyStorage()
		);
		event.registerBlockEntity(
				Capabilities.ItemHandler.BLOCK,
				ModBlockEntities.FLUXITE_ASSEMBLER.get(),
				(be, side) -> side != null && !isAssemblerFaceAccepting(be, side)
						? NO_ITEMS
						: visibleSlots(be.getItemHandler(), FluxiteAssemblerBlockEntity.OUTPUT_SLOT + 1)
		);

        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.SOLAR_GENERATOR.get(),
                (be, side) -> be.getEnergyStorage()
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.SOLAR_GENERATOR.get(),
                (be, side) -> be.getItemHandler()
        );

        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.GENERATOR.get(),
                (be, side) -> be.getEnergyStorage()
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.GENERATOR.get(),
                (be, side) -> be.getItemHandler()
        );

        // The battery is both a big store (long readout + block energy) and a machine with slots.
        event.registerBlockEntity(
                ENERGY_STORAGE_LONG,
                ModBlockEntities.FLUXITE_BATTERY.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.FLUXITE_BATTERY.get(),
                (be, side) -> be.getEnergyStorage()
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.FLUXITE_BATTERY.get(),
                (be, side) -> be.getItemHandler()
        );
        // The held battery item is chargeable too.
        event.registerItem(
                Capabilities.EnergyStorage.ITEM,
                (stack, ctx) -> new BatteryItemEnergyStorage(stack),
                ModItems.FLUXITE_BATTERY.get()
        );

        // The cable's long-readout capability lets overlays/Jade show the whole connected
        // network's total stored/capacity (each cable slice = 1M FE), matching the receiver
        // structure's readout. The cable is also an energy transport, so it exposes a block-side
        // IEnergyStorage too: generators push into it via receiveEnergy and consumers pull out via
        // extractEnergy, both routed through the whole reachable network.
        event.registerBlockEntity(
                ENERGY_STORAGE_LONG,
                ModBlockEntities.FLUXITE_CABLE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.FLUXITE_CABLE.get(),
                (be, side) -> be.getTransportStorage()
        );

        // The meter is a pure pass-through, so its energy capability is per side: only faces
        // configured as INPUT or OUTPUT answer (north/monitor and disabled faces return null).
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.FLUXMETER_BE.get(),
                (be, side) -> be.getStorage(side)
        );

        // Only touches Curios API classes when Curios is loaded.
        if (ModList.get().isLoaded("curios")) {
            FluxiteCuriosCompat.registerCapability(event);
        }

        // ─── Railgun (merged in from the standalone "fluxiterg" addon) ────────
        // The transformer pulls power out of a receiver structure; the receiver additionally
        // exports on its own faces (see its BLOCK registration above). Capacitors expose no energy
        // capability at all. FACING points at the capacitor (the connection fills that cell, so no
        // cable can reach it); the cable hooks in on the opposite face - the glass/model-north
        // side - where exported energy is pushed out.
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.TRANSFORMER_BE.get(),
                (be, side) -> side == null
                        || side == be.getBlockState().getValue(TransformerBlock.FACING).getOpposite()
                        ? be : null
        );
        // The long readout capability is exposed on every side of the structure blocks (not
        // just the transformer's output face) so in-world overlays always see the true, unclamped
        // stored energy no matter how they look at the block.
        event.registerBlockEntity(
                ENERGY_STORAGE_LONG,
                ModBlockEntities.TRANSFORMER_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                ENERGY_STORAGE_LONG,
                ModBlockEntities.RECEIVER_BE.get(),
                (be, side) -> be
        );
        // The receiver also exports straight into the world: a cable or machine attached to the
        // receiver block itself draws power with no transformer in between, hard-capped per tick
        // at ReceiverBlockEntity#DIRECT_OUTPUT_PER_TICK on its own separate budget. Output only.
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.RECEIVER_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                ENERGY_STORAGE_LONG,
                ModBlockEntities.CAPACITOR_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                ENERGY_STORAGE_LONG,
                ModBlockEntities.INFUSED_CAPACITOR_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.RAILGUN_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.RAILGUN_BE.get(),
                (be, side) -> be.itemHandler
        );

        // Infusion Bridge east/west facades - only touches DE classes with DE installed.
        if (ModList.get().isLoaded("draconicevolution")) {
            DraconicEvolutionCompat.registerCapabilities(event);
        }

        // Crystallized Residue: export-only (it rejects every insert, so a storage bus on it is
        // not a free vault). The extractor accepts crystals and exposes its output buffer.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.CRYSTALLIZED_RESIDUE_BE.get(),
                (be, side) -> be.exportHandler());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.RESIDUE_EXTRACTOR_BE.get(),
                (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.RESIDUE_EXTRACTOR_BE.get(),
                (be, side) -> be.sideHandler(side));

        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.FLUXITE_CONTAINER.get(),
                (be, side) -> be.getItemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.FLUXITE_FURNACE.get(),
                (be, side) -> be.externalHandler(side));
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.FLUXITE_FURNACE.get(),
                (be, side) -> be.getEnergyStorage());

        // Railgun + receiver peripherals for CC:Tweaked - only touches CC classes with CC installed.
        // CC:Tweaked's mod id is "computercraft", not "cc_tweaked": with the wrong id this guard is
        // always false, no peripheral is registered, and CC falls back to its GenericPeripheralProvider,
        // which names itself after the block and exposes only the BE's energy + inventory.
        if (ModList.get().isLoaded("computercraft")) {
            ComputerCraftCompat.registerCapabilities(event);
        }
    }
}
