package com.fluxite.network;

import com.fluxite.FluxiteMod;

import com.fluxite.data.SailMoveTask;
import com.fluxite.data.SpherePixel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record SyncDysonSpherePacket(SpherePixel[][] grid, Map<UUID, Integer> playerColors, Map<UUID, String> playerNames, float sunSizeMultiplier, int gridSize, List<SailMoveTask> moves) implements CustomPacketPayload {
    public static final Type<SyncDysonSpherePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "sync_dyson_sphere"));

    public static final StreamCodec<FriendlyByteBuf, SyncDysonSpherePacket> STREAM_CODEC = CustomPacketPayload.codec(
        SyncDysonSpherePacket::write,
        SyncDysonSpherePacket::new
    );

    public SyncDysonSpherePacket(FriendlyByteBuf buf) {
        this(readGrid(buf), readColors(buf), readNames(buf), buf.readFloat(), buf.readVarInt(), readMoves(buf));
    }

    private static SpherePixel[][] readGrid(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        SpherePixel[][] grid = new SpherePixel[6][size * size];
        for (int i = 0; i < 6; i++) {
            for (int j = 0; j < size * size; j++) {
                grid[i][j] = new SpherePixel();
                if (buf.readBoolean()) {
                    grid[i][j].owner = buf.readUUID();
                }
                grid[i][j].sailCount = buf.readInt();
                grid[i][j].frameCount = buf.readInt();
                grid[i][j].laserCount = buf.readInt();
                grid[i][j].focusStored = buf.readLong();
            }
        }
        return grid;
    }

    private static Map<UUID, Integer> readColors(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<UUID, Integer> map = new HashMap<>();
        for (int i = 0; i < size; i++) {
            map.put(buf.readUUID(), buf.readInt());
        }
        return map;
    }

    private static Map<UUID, String> readNames(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<UUID, String> map = new HashMap<>();
        for (int i = 0; i < size; i++) {
            UUID uuid = buf.readUUID();
            String name = buf.readUtf(16);
            if (!name.isEmpty()) {
                map.put(uuid, name);
            }
        }
        return map;
    }

    private static List<SailMoveTask> readMoves(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        List<SailMoveTask> moves = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            moves.add(new SailMoveTask(
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readUUID(), buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), buf.readBoolean()));
        }
        return moves;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(gridSize);
        for (int i = 0; i < 6; i++) {
            for (int j = 0; j < gridSize * gridSize; j++) {
                SpherePixel pixel = grid[i][j];
                buf.writeBoolean(pixel.owner != null);
                if (pixel.owner != null) {
                    buf.writeUUID(pixel.owner);
                }
                buf.writeInt(pixel.sailCount);
                buf.writeInt(pixel.frameCount);
                buf.writeInt(pixel.laserCount);
                buf.writeLong(pixel.focusStored);
            }
        }
        buf.writeVarInt(playerColors.size());
        for (Map.Entry<UUID, Integer> entry : playerColors.entrySet()) {
            buf.writeUUID(entry.getKey());
            buf.writeInt(entry.getValue());
        }
        buf.writeVarInt(playerNames.size());
        for (Map.Entry<UUID, String> entry : playerNames.entrySet()) {
            buf.writeUUID(entry.getKey());
            buf.writeUtf(entry.getValue());
        }
        buf.writeFloat(sunSizeMultiplier);
        buf.writeVarInt(gridSize);
        buf.writeVarInt(moves.size());
        for (SailMoveTask task : moves) {
            buf.writeVarInt(task.srcFace);
            buf.writeVarInt(task.srcPixel);
            buf.writeVarInt(task.dstFace);
            buf.writeVarInt(task.dstPixel);
            buf.writeUUID(task.owner);
            buf.writeVarInt(task.dotCount);
            buf.writeVarLong(task.waveStartTick);
            buf.writeVarInt(task.durationTicks);
            buf.writeBoolean(task.structure);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
