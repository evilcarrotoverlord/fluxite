package com.fluxite.energy;

import com.fluxite.block.BaseGeneratorBlockEntity;

/** Output-only view of a generator's buffer, shared by the fuel and solar generators (both are
 *  {@link BaseGeneratorBlockEntity}s that fill their own buffer and never accept FE). */
public class GeneratorEnergyStorage extends BaseEnergyStorage {

    public GeneratorEnergyStorage(BaseGeneratorBlockEntity be) {
        super(be::getEnergyStoredLong, be::getMaxEnergyStoredLong, be::setEnergyStoredLong);
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return 0;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        long stored = getStoredLong();
        long extracted = Math.min(maxExtract, stored);
        if (extracted <= 0) return 0;
        if (!simulate) setStoredLong(stored - extracted);
        return (int) Math.min(extracted, Integer.MAX_VALUE);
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
