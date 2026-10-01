package com.fluxite.energy;

import com.fluxite.block.FluxiteBatteryBlockEntity;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** FE capability for the battery block: both receive and extract, each capped at the battery's
 *  10%-of-capacity-per-tick transfer rate (see FluxiteBatteryBlockEntity#getTransferRatePerTick). */
public class BatteryEnergyStorage implements IEnergyStorage {

    private final FluxiteBatteryBlockEntity be;

    public BatteryEnergyStorage(FluxiteBatteryBlockEntity be) {
        this.be = be;
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        long cap = be.getTransferRatePerTick();
        long stored = be.getEnergyStoredLong();
        long max = be.getMaxEnergyStoredLong();
        long accepted = Math.min(Math.min(maxReceive, cap), max - stored);
        if (accepted <= 0) return 0;
        if (!simulate) be.setEnergyStoredLong(stored + accepted);
        return (int) Math.min(accepted, Integer.MAX_VALUE);
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        long cap = be.getTransferRatePerTick();
        long stored = be.getEnergyStoredLong();
        long extracted = Math.min(Math.min(maxExtract, cap), stored);
        if (extracted <= 0) return 0;
        if (!simulate) be.setEnergyStoredLong(stored - extracted);
        return (int) Math.min(extracted, Integer.MAX_VALUE);
    }

    @Override
    public int getEnergyStored() {
        return (int) Math.min(be.getEnergyStoredLong(), Integer.MAX_VALUE);
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(be.getMaxEnergyStoredLong(), Integer.MAX_VALUE);
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }
}