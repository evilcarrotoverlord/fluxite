package com.fluxite.energy;

import com.fluxite.block.FluxiteAssemblerBlockEntity;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** FE capability for the Assembler: receive-only - it consumes energy for crafting and
 *  never exports, so extractEnergy is a no-op. */
public class AssemblerEnergyStorage implements IEnergyStorage {

    private final FluxiteAssemblerBlockEntity be;

    public AssemblerEnergyStorage(FluxiteAssemblerBlockEntity be) {
        this.be = be;
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        long max = be.getMaxEnergyStoredLong();
        long stored = be.getEnergyStoredLong();
        long room = max - stored;
        long accepted = Math.min(maxReceive, room);
        if (accepted <= 0) return 0;
        if (!simulate) be.setEnergyStoredLong(stored + accepted);
        return (int) Math.min(accepted, Integer.MAX_VALUE);
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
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
        return false;
    }

    @Override
    public boolean canReceive() {
        return true;
    }
}
