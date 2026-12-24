package com.fluxite.energy;

import com.fluxite.block.FluxiteFurnaceBlockEntity;

/** Receive-only view of the furnace's buffer. */
public class FurnaceEnergyStorage extends BaseEnergyStorage {

    public FurnaceEnergyStorage(FluxiteFurnaceBlockEntity be) {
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
