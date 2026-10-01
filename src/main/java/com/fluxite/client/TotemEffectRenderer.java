package com.fluxite.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Draws the Fluxite-totem sequence on the victim: during REVEAL the normal player render is
 *  replaced by a vanilla-posed PlayerModel wearing the map-ordered reveal of the bundled regen
 *  skin (always available instantly); once the reveal finishes, the victim's own Mojang skin
 *  fades in fullbright over the normal render for the GLOW phase, holds, and fades out.
 *
 *  The model copy mirrors LivingEntityRenderer exactly (entity scale, yaw, Y-flip, -1.501
 *  offset, prepareMobModel/setupAnim flag handling) so it matches the vanilla body 1:1.
 *
 *  The GAME-bus element is removal-deprecated upstream, but dropping it would silently move
 *  this to the MOD bus where RenderPlayerEvent never fires — keep until NeoForge documents
 *  the replacement. */
@SuppressWarnings("removal")
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class TotemEffectRenderer {

    /** Fullbright packed light for the glow overlay. */
    private static final int FULL_BRIGHT = 0xF000F0;

    private static PlayerModel<Player> wideModel;
    private static PlayerModel<Player> slimModel;

    private TotemEffectRenderer() {}

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        TotemEffectTracker.Active active = TotemEffectTracker.get(event.getEntity().getId());
        if (active == null) return;
        long elapsed = TotemEffectTracker.elapsedTicks(active);
        if (TotemEffectTracker.phaseFor(elapsed) != TotemEffectTracker.Phase.REVEAL) return;
        ResourceLocation reveal = TotemSkinFetcher.getRegenRevealTexture((int) elapsed);
        if (reveal == null) return; // regen skin missing: leave the normal render alone
        event.setCanceled(true);
        drawCopy(event.getEntity(), event.getPartialTick(), event.getPoseStack(),
                event.getMultiBufferSource(), event.getPackedLight(), reveal, 0xFFFFFFFF, false);
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        TotemEffectTracker.Active active = TotemEffectTracker.get(event.getEntity().getId());
        if (active == null) return;
        long elapsed = TotemEffectTracker.elapsedTicks(active);
        if (TotemEffectTracker.phaseFor(elapsed) != TotemEffectTracker.Phase.GLOW) return;
        ResourceLocation skin = TotemSkinFetcher.getGlowTexture(active.uuid());
        if (skin == null) return;
        float alpha = TotemEffectTracker.glowAlpha(elapsed);
        if (alpha <= 0f) return;
        int color = ((int) (alpha * 255f) << 24) | 0xFFFFFF;
        drawCopy(event.getEntity(), event.getPartialTick(), event.getPoseStack(),
                event.getMultiBufferSource(), FULL_BRIGHT, skin, color,
                TotemSkinFetcher.isSlim(active.uuid()));
    }

    /** Draws a vanilla-posed PlayerModel copy at the entity's feet, mirroring the
     *  LivingEntityRenderer body (entity scale, yaw, Y-flip, -1.501 offset, vanilla flag
     *  handling) so the copy sits exactly on the real body at full player size. */
    private static void drawCopy(Player victim, float partialTick, PoseStack poseStack,
                                 MultiBufferSource buffer, int packedLight, ResourceLocation texture,
                                 int color, boolean slim) {
        Minecraft mc = Minecraft.getInstance();
        if (wideModel == null) {
            wideModel = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            slimModel = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        PlayerModel<Player> model = slim ? slimModel : wideModel;

        float entityScale = victim.getScale();
        boolean shouldSit = victim.isPassenger()
                && victim.getVehicle() != null && victim.getVehicle().shouldRiderSit();
        float bodyYaw = Mth.rotLerp(partialTick, victim.yBodyRotO, victim.yBodyRot);
        float headYaw = Mth.wrapDegrees(
                Mth.rotLerp(partialTick, victim.yHeadRotO, victim.yHeadRot) - bodyYaw);
        float headPitch = Mth.lerp(partialTick, victim.xRotO, victim.getXRot());
        float limbSwing = 0f;
        float limbSwingAmount = 0f;
        if (!shouldSit && victim.isAlive()) {
            limbSwingAmount = victim.walkAnimation.speed(partialTick);
            limbSwing = victim.walkAnimation.position(partialTick);
        }
        float ageInTicks = victim.tickCount + partialTick;
        model.young = victim.isBaby();
        model.riding = shouldSit;
        model.crouching = victim.isCrouching();
        model.attackTime = victim.getAttackAnim(partialTick);
        model.prepareMobModel(victim, limbSwing, limbSwingAmount, partialTick);
        model.setupAnim(victim, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);

        poseStack.pushPose();
        poseStack.scale(entityScale, entityScale, entityScale);
        poseStack.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));
        poseStack.scale(-1f, -1f, 1f);
        poseStack.translate(0f, -1.501f, 0f);
        model.renderToBuffer(poseStack, buffer.getBuffer(RenderType.entityTranslucent(texture)),
                packedLight, OverlayTexture.NO_OVERLAY, color);
        poseStack.popPose();
    }
}
