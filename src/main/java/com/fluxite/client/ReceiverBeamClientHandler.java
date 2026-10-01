package com.fluxite.client;

import com.fluxite.network.ReceiverBeamPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

public final class ReceiverBeamClientHandler {

	private ReceiverBeamClientHandler() {}

	public static void handle(ReceiverBeamPacket payload) {
		Level level = Minecraft.getInstance().level;
		long gameTime = level != null ? level.getGameTime() : 0L;
		SunBeamClientState.setReceiverBeam(payload.pos(), payload.charging(), payload.transferRatePerTick(), payload.color(), gameTime);
	}
}