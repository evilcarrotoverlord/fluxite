package com.fluxite.energy;

/** Long-backed energy readout surface, for in-world overlays and tools that want to show
 *  stored/available energy beyond the ~2.1G int limit of {@link
 *  net.neoforged.neoforge.energy.IEnergyStorage}. Read-only the same way the receiver
 *  structure is read-only through its int capability: energy still only moves in and out
 *  through pullEnergy/TransformerBlockEntity. */
public interface IEnergyStorageLong {

    long getEnergyStoredLong();

    long getMaxEnergyStoredLong();
}