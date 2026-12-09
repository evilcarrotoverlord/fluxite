package com.fluxite.energy;

import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

public abstract class BaseEnergyStorage implements IEnergyStorage {

    private final LongSupplier stored;
    private final LongSupplier max;
    private final LongConsumer setStored;

    protected BaseEnergyStorage(LongSupplier stored, LongSupplier max, LongConsumer setStored) {
        this.stored = stored;
        this.max = max;
        this.setStored = setStored;
    }

    @Override
    public int getEnergyStored() {
        return (int) Math.min(stored.getAsLong(), Integer.MAX_VALUE);
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(max.getAsLong(), Integer.MAX_VALUE);
    }

    protected long getStoredLong() {
        return stored.getAsLong();
    }

    protected long getMaxLong() {
        return max.getAsLong();
    }

    protected void setStoredLong(long value) {
        setStored.accept(value);
    }
}
