package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.ability.AbilitySlotResolver;
import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.item.AbilityModuleItem;
import com.fluxite.network.OrbitalLaserFirePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/** Two-stage orbital-laser targeting driven by the ability-slot keybind the module is slotted
 *  in, like every other core ability. One press highlights whatever the crosshair is on and arms
 *  a 5s window; a second press locks that block in and fires.
 *
 *  <p>Deliberately not a new key: {@link ClientAbilityInput} owns the ability-slot keybinds (a
 *  KeyMapping click can only be consumed once, so two subscribers would steal presses from each
 *  other) and forwards here after it has sent the server its normal ability press.
 *
 *  <p>The highlight is re-read from the vanilla hit result every tick while armed, which is what
 *  makes the outline slide across blocks as the player turns. The second press fires at the block
 *  highlighted at that moment, not the one that was highlighted first - the point of the first
 *  press is to arm the mode, the point of the second is to commit to whatever is currently aimed
 *  at. The shot itself is the server's to validate and broadcast. */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class ClientOrbitalLaserInput {

    /** How far the laser can be aimed, in blocks. Far past the player's interaction range, so the
     *  target has to be picked with an explicit distance rather than off minecraft.hitResult. */
    public static final double TARGET_RANGE = 64.0;

    private ClientOrbitalLaserInput() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) return;

        if (minecraft.screen != null) {
            // A GUI steals input, so don't leave an outline ticking behind a menu.
            OrbitalLaserClientState.disarm();
            return;
        }

        long gameTime = minecraft.level.getGameTime();
        OrbitalLaserClientState.pruneShots(gameTime);
        OrbitalLaserClientState.expireIfStale(gameTime);

        if (OrbitalLaserClientState.phase() != OrbitalLaserClientState.Phase.TARGETING) return;

        // Track the crosshair so the outline follows the view while the mode is armed. If the
        // player looks at nothing (sky, too far) the last highlighted block stays put.
        BlockPos looked = lookedAtBlock(minecraft);
        if (looked != null) OrbitalLaserClientState.setTarget(looked);
    }

    /** Called from {@link ClientAbilityInput} once per physical press of ability slot {@code slotIndex}.
     *  Does nothing unless that specific slot holds a control module. */
    public static void onSlotPressed(Minecraft minecraft, int slotIndex) {
        Player player = minecraft.player;
        if (player == null) return;

        Optional<AbilitySlotResolver.Resolved> resolved = AbilitySlotResolver.resolve(player, slotIndex);
        if (resolved.isEmpty() || !(resolved.get().ability() instanceof OrbitalLaserAbility module)) return;

        // Deliberately NOT gating on the daylight window or the core's charge here. The server
        // owns both checks and answers a refusal with a reason (OrbitalLaserFailPayload); a
        // client-side gate would swallow the press and the player would get no explanation at
        // all, which is exactly the silent-failure problem the reasons were added to solve.

        long gameTime = minecraft.level.getGameTime();

        if (OrbitalLaserClientState.phase() == OrbitalLaserClientState.Phase.IDLE) {
            BlockPos looked = lookedAtBlock(minecraft);
            if (looked == null) return; // nothing under the crosshair - stay idle
            OrbitalLaserClientState.arm(looked, gameTime, slotIndex);
            player.displayClientMessage(Component.translatable("fluxite.orbital_laser.targeting"), true);
            return;
        }

        // Second press: commit to the block highlighted right now.
        BlockPos locked = OrbitalLaserClientState.target();
        int armedSlot = OrbitalLaserClientState.activeSlot();
        OrbitalLaserClientState.disarm();
        if (locked == null) return;

        // The server re-resolves the module and re-checks the block, so the width and the target
        // are both its call; this only says "here, and this is who is asking".
        //
        // The destruction request is read off the module in the slot that was armed, so the mode
        // travels with the module out of the core and back rather than living on the player. Still
        // only a request: the server ANDs it with its own config before any terrain is touched.
        boolean destruction = AbilitySlotResolver.moduleStack(player, armedSlot)
                .map(AbilityModuleItem::destructionMode)
                .orElse(false);
        PacketDistributor.sendToServer(new OrbitalLaserFirePayload(locked, destruction));
    }

    private static BlockPos lookedAtBlock(Minecraft minecraft) {
        if (minecraft.player == null) return null;
        // Deliberately not minecraft.hitResult: that is capped by the player's interaction range
        // (about 5 blocks, or the creative reach), and the laser needs to reach much further.
        // Entity#pick takes an explicit distance and ignores the reach attribute entirely.
        // Partial tick 0: the pick only nudges the eye position between ticks, and this re-runs
        // every tick anyway, so interpolating it would only cost a frame of precision.
        HitResult hit = minecraft.player.pick(TARGET_RANGE, 0.0F, false);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            return blockHit.getBlockPos();
        }
        return null;
    }
}