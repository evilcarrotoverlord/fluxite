package com.fluxite.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Client-side Fluxite-totem effect clock. One active entry per victim entity id, ticked off the
 *  client level clock: 22 reveal ticks (1 step/tick) + 8 wait + 10 glow-in + 20 hold + 20 glow-out
 *  = 80 ticks total. The renderer queries {@link #phaseFor} per frame. */
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class TotemEffectTracker {

    public static final int REVEAL_TICKS = TotemSkinFetcher.REVEAL_STEPS; // 22
    public static final int WAIT_TICKS = 8;
    public static final int GLOW_IN_TICKS = 10;
    public static final int GLOW_HOLD_TICKS = 20;
    public static final int GLOW_OUT_TICKS = 20;
    public static final int TOTAL_TICKS = REVEAL_TICKS + WAIT_TICKS
            + GLOW_IN_TICKS + GLOW_HOLD_TICKS + GLOW_OUT_TICKS; // 80

    public enum Phase { REVEAL, WAIT, GLOW, DONE }

    public record Active(UUID uuid, long startTick) {}

    private static final Map<Integer, Active> ACTIVE = new ConcurrentHashMap<>();

    private TotemEffectTracker() {}

    /** Starts (or restarts) the sequence for a victim entity; kicks off the skin fetch. */
    public static void start(int entityId, UUID playerUuid) {
        if (Minecraft.getInstance().level == null) return;
        TotemSkinFetcher.request(playerUuid);
        ACTIVE.put(entityId, new Active(playerUuid, Minecraft.getInstance().level.getGameTime()));
    }

    public static Active get(int entityId) {
        return ACTIVE.get(entityId);
    }

    /** Elapsed ticks for an entry against the client clock, or -1 when it should be dropped. */
    public static long elapsedTicks(Active active) {
        if (Minecraft.getInstance().level == null) return -1;
        return Minecraft.getInstance().level.getGameTime() - active.startTick();
    }

    public static Phase phaseFor(long elapsed) {
        if (elapsed < 0 || elapsed >= TOTAL_TICKS) return Phase.DONE;
        if (elapsed < REVEAL_TICKS) return Phase.REVEAL;
        if (elapsed < REVEAL_TICKS + WAIT_TICKS) return Phase.WAIT;
        return Phase.GLOW;
    }

    /** Glow overlay alpha 0..1 (fade in, hold, fade out). Only meaningful in GLOW phase. */
    public static float glowAlpha(long elapsed) {
        long glowStart = REVEAL_TICKS + WAIT_TICKS;
        long t = elapsed - glowStart;
        if (t < 0) return 0f;
        if (t < GLOW_IN_TICKS) return (t + 1) / (float) GLOW_IN_TICKS;
        if (t < GLOW_IN_TICKS + GLOW_HOLD_TICKS) return 1f;
        long out = t - GLOW_IN_TICKS - GLOW_HOLD_TICKS;
        if (out >= GLOW_OUT_TICKS) return 0f;
        return 1f - (out + 1) / (float) GLOW_OUT_TICKS;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level == null) {
            ACTIVE.clear();
            return;
        }
        TotemSkinFetcher.pumpMainThreadWork();
        long now = Minecraft.getInstance().level.getGameTime();
        Iterator<Map.Entry<Integer, Active>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            long elapsed = now - entry.getValue().startTick();
            if (elapsed < 0 || elapsed >= TOTAL_TICKS
                    || Minecraft.getInstance().level.getEntity(entry.getKey()) == null) {
                it.remove();
            }
        }
    }
}
