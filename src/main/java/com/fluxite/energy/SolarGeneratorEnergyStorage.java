package com.fluxite.energy;

import com.fluxite.block.SolarGeneratorBlockEntity;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** FE capability for the Solar Generator: extract-only - it exports energy and never takes
 *  a charge from outside, so receiveEnergy is a no-op. */
public class SolarGeneratorEnergyStorage implements IEnergyStorage {

    private final SolarGeneratorBlockEntity be;

    public SolarGeneratorEnergyStorage(SolarGeneratorBlockEntity be) {
        this.be = be;
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return 0;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        long stored = be.getEnergyStoredLong();
        long extracted = Math.min(maxExtract, stored);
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
        return false;
    }
}
