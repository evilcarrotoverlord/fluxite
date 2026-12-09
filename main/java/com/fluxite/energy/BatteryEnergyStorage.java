package com.fluxite.energy;

import com.fluxite.block.FluxiteBatteryBlockEntity;

public class BatteryEnergyStorage extends BaseEnergyStorage {

    private final FluxiteBatteryBlockEntity be;

    public BatteryEnergyStorage(FluxiteBatteryBlockEntity be) {
        super(be::getEnergyStoredLong, be::getMaxEnergyStoredLong, be::setEnergyStoredLong);
        this.be = be;
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        long cap = be.getTransferRatePerTick();
        long stored = getStoredLong();
        long max = getMaxLong();
        long accepted = Math.min(Math.min(maxReceive, cap), max - stored);
        if (accepted <= 0) return 0;
        if (!simulate) setStoredLong(stored + accepted);
        return (int) Math.min(accepted, Integer.MAX_VALUE);
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        long cap = be.getTransferRatePerTick();
        long stored = getStoredLong();
        long extracted = Math.min(Math.min(maxExtract, cap), stored);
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
        return true;
    }
}
