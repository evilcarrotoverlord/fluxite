package com.fluxite.energy;

import com.fluxite.block.ResidueExtractorBlockEntity;

/** Receive-only FE capability of the residue extractor, exposed on every side. */
public class ResidueExtractorEnergyStorage extends BaseEnergyStorage {

    public ResidueExtractorEnergyStorage(ResidueExtractorBlockEntity be) {
        super(be::getEnergyStoredLong, be::getMaxEnergyStoredLong, be::setEnergyStoredLong);
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        long stored = getStoredLong();
        long accepted = Math.min(maxReceive, getMaxLong() - stored);
        if (accepted <= 0) return 0;
        if (!simulate) setStoredLong(stored + accepted);
        return (int) accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
    }

    @Override
    public boolean canExtract() {
        return false;
    }

    @Override
    public boolean canReceive() {
        return true;
    }
}
