package com.fluxite.event;

import com.fluxite.FluxiteMod;

import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.network.ServerPayloadHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = FluxiteMod.MODID)
public class RailgunServerEvents {

    /** How often the grid is checked for broadcast. Railguns can fire faster than this; this just
     *  debounces the packet so a room full of them doesn't send a full grid to everyone each tick. */
    private static final int SYNC_INTERVAL_TICKS = 20;

    /** The sun is universal: every player sees the same dyson sphere. Sync to all players every
     *  5 minutes (6000 ticks) when dirty, plus immediately on sail-move start/end (event-driven). */
    private static final int GLOBAL_SYNC_INTERVAL_TICKS = 6000;

    /** The grid only goes out on change, which is fine for a GUI a player opens deliberately -
     *  but the sky cube is drawn from the same client cache all the time, so someone joining
     *  after the last change would see a blank sun until the next sail was fired anywhere.
     *  Send them the current state as they log in. */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.level() instanceof ServerLevel level) {
            ServerPayloadHandler.sendInitialSync(player, level);
            // Ore prices have to come from the server - the client has no placed-feature
            // registry to work them out from, and without them JEI shows an empty page.
            var orePrices = com.fluxite.data.OreYield.exportAll(level.registryAccess());
            com.mojang.logging.LogUtils.getLogger().info(
                    "[Fluxite] sending {} ore prices to {} on login", orePrices.size(), player.getName().getString());
            PacketDistributor.sendToPlayer(player,
                    new com.fluxite.network.SyncOreYieldPacket(orePrices));
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            // Only tick in overworld to avoid duplicating
            if (serverLevel == serverLevel.getServer().overworld()) {
DysonSphereSavedData data = DysonSphereSavedData.get(serverLevel);
                data.tick();
                data.tickFocuses(serverLevel.getGameTime());
                data.tickMoves(serverLevel);

                // Read the flag ONCE per tick. It used to be consumed destructively by each branch in
                // turn, but 6000 is a multiple of 20 - so the owner sync below ran first, ate the
                // flag, and the global broadcast could never fire.
                boolean dirty = data.isDirtySinceSync();
                boolean synced = false;

                if (dirty && serverLevel.getGameTime() % SYNC_INTERVAL_TICKS == 0) {
                    var packet = ServerPayloadHandler.buildSyncPacket(data, serverLevel);
                    for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
                        if (data.players.containsKey(player.getUUID())) {
                            PacketDistributor.sendToPlayer(player, packet);
                        }
                    }
                    synced = true;
                }

                if (dirty && serverLevel.getGameTime() % GLOBAL_SYNC_INTERVAL_TICKS == 0) {
                    PacketDistributor.sendToAllPlayers(ServerPayloadHandler.buildSyncPacket(data, serverLevel));
                    synced = true;
                }

                // One clear per tick, after both consumers have had their look.
                if (synced) data.consumeDirtySinceSync();

                if (serverLevel.getGameTime() % SYNC_INTERVAL_TICKS == 0) {
                    var players = serverLevel.getServer().getPlayerList().getPlayers().stream()
                            .filter(p -> data.players.containsKey(p.getUUID()))
                            .toList();
                    ServerPayloadHandler.sendAllPlayerEnergySync(players, serverLevel);
                }
            }
        }
    }
}
