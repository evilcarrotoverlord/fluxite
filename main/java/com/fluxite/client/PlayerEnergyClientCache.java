package com.fluxite.client;

/** Client mirror of the local player's own network totals (SyncPlayerEnergyPacket):
 *  refreshed about once a second, and immediately when a Railgun menu opens. */
public final class PlayerEnergyClientCache {
    private static volatile long storedEnergy = 0;
    private static volatile long capacity = 0;
    private static volatile long generationPerTick = 0;

    private PlayerEnergyClientCache() {}

    public static void update(long newStoredEnergy, long newCapacity, long newGenerationPerTick) {
        storedEnergy = newStoredEnergy;
        capacity = newCapacity;
        generationPerTick = newGenerationPerTick;
    }

    public static long storedEnergy() {
        return storedEnergy;
    }

    public static long capacity() {
        return capacity;
    }

    public static long generationPerTick() {
        return generationPerTick;
    }
}
