package com.fluxite.compat.jade;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.fluxite.block.FluxiteAssemblerBlockEntity;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.item.StorageUpgradeItem;

/**
 * Colour band for the in-world energy bar.
 *
 * <p>Only machines that can be upgraded draw the ramp. They follow the same idea the battery uses
 * for its capacity - the tier of the storage upgrade installed - so an empty battery slot is the
 * base band (white) and each storage tier walks up through green, orange and blue.
 *
 * <p>Everything with a single fixed tier (the capacitors and their infused/synaptic variants, the
 * railgun, the passive network blocks and the generators) stays red, because nothing about them can
 * change band.
 *
 * <p>Purely presentation: nothing in the simulation depends on it.
 */
public enum FluxiteEnergyTier {

    /** Fixed-tier machine, or an upgrade slot with nothing in it is T0 rather than this. */
    TIERLESS(0xFFFF5555),
    /** Upgrade slot, empty. */
    T0(0xFFFFFFFF),
    T1(0xFF55DD55),
    T2(0xFFFFAA33),
    T3(0xFF5599FF);

    private final int colorArgb;

    FluxiteEnergyTier(int colorArgb) {
        this.colorArgb = colorArgb;
    }

    public int colorArgb() {
        return colorArgb;
    }

    /** StorageUpgradeItem tiers are 0-based; this maps them onto the three coloured bands. */
    private static final FluxiteEnergyTier[] BY_UPGRADE_TIER = {T1, T2, T3};

    public static FluxiteEnergyTier of(BlockEntity be) {
        if (be == null) return TIERLESS;
        if (be instanceof FluxiteBatteryBlockEntity battery) {
            return forUpgrade(battery.getItemHandler()
                    .getStackInSlot(FluxiteBatteryBlockEntity.STORAGE_UPGRADE_SLOT));
        }
        if (be instanceof FluxiteAssemblerBlockEntity assembler) {
            return forUpgrade(assembler.getItemHandler()
                    .getStackInSlot(FluxiteAssemblerBlockEntity.BATTERY_SLOT));
        }
        if (be instanceof OreAssemblerBlockEntity oreAssembler) {
            return forUpgrade(oreAssembler.getItemHandler()
                    .getStackInSlot(OreAssemblerBlockEntity.BATTERY_SLOT));
        }
        if (be instanceof ReceiverBlockEntity receiver) {
            // A receiver is banded by the best capacitor feeding it, not by a slot. The counts are
            // rescanned on the server and ride along in the BE update tag.
            return forCapacitors(receiver.linkedSynapticCapacitorCount,
                    receiver.linkedInfusedCapacitorCount,
                    receiver.linkedCapacitorCount);
        }
        return TIERLESS;
    }

    /** Highest capacitor in the stack wins; nothing linked at all is the base band. */
    private static FluxiteEnergyTier forCapacitors(int synaptic, int infused, int plain) {
        if (synaptic > 0) return T3;
        if (infused > 0) return T2;
        if (plain > 0) return T1;
        return T0;
    }

    /** White with an empty slot; otherwise the installed upgrade's tier, clamped to the top band. */
    private static FluxiteEnergyTier forUpgrade(ItemStack stack) {
        if (!(stack.getItem() instanceof StorageUpgradeItem upgrade)) return T0;
        int tier = upgrade.getTier();
        if (tier < 0) return T0;
        return BY_UPGRADE_TIER[Math.min(tier, BY_UPGRADE_TIER.length - 1)];
    }
}