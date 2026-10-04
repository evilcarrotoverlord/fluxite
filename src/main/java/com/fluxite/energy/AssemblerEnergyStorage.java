package com.fluxite.energy;

import com.fluxite.block.FluxiteAssemblerBlockEntity;

public class AssemblerEnergyStorage extends BaseEnergyStorage {

    public AssemblerEnergyStorage(FluxiteAssemblerBlockEntity be) {
        super(be::getEnergyStoredLong, be::getMaxEnergyStoredLong, be::setEnergyStoredLong);
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        long max = getMaxLong();
        long stored = getStoredLong();
        long room = max - stored;
        long accepted = Math.min(maxReceive, room);
        if (accepted <= 0) return 0;
        if (!simulate) setStoredLong(stored + accepted);
        return (int) Math.min(accepted, Integer.MAX_VALUE);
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
