package com.fluxite.registry;

import com.fluxite.ability.BlinkStrikePlayerState;
import com.fluxite.ability.TotemPlayerState;
import com.fluxite.ability.WarpPlayerState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "fluxite");

    // Transient (not serialized, not synced) - purely server-side targeting state.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<WarpPlayerState>> WARP_STATE =
            ATTACHMENT_TYPES.register("warp_state",
                    () -> AttachmentType.builder(WarpPlayerState::new).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<TotemPlayerState>> TOTEM_STATE =
            ATTACHMENT_TYPES.register("totem_state",
                    () -> AttachmentType.builder(TotemPlayerState::new).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<BlinkStrikePlayerState>> BLINK_STRIKE_STATE =
            ATTACHMENT_TYPES.register("blink_strike_state",
                    () -> AttachmentType.builder(BlinkStrikePlayerState::new).build());

    public static void register(IEventBus modBus) {
        ATTACHMENT_TYPES.register(modBus);
    }

    private ModAttachments() {}
}
