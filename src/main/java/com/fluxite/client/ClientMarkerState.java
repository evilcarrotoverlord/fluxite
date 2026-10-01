package com.fluxite.client;

/** Client-only: which entity (by id) the local player currently has marked, or -1 for none. */
public final class ClientMarkerState {

    private static volatile int markedEntityId = -1;

    private ClientMarkerState() {}

    public static void set(int entityId) {
        markedEntityId = entityId;
    }

    public static int get() {
        return markedEntityId;
    }
}
