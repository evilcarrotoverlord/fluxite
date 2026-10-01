package com.fluxite.compat.curios;

import com.fluxite.registry.ModItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

import java.util.Optional;

/** Curios support, only linked when Curios is present - both call sites (ModCapabilities,
 *  AbilitySlotResolver) are guarded by ModList.isLoaded("curios"), so the JVM never resolves the
 *  Curios API classes otherwise. Standard optional-capability pattern.
 *
 *  Written from the Curios 9.x API rather than compiled against it - if the mod fails to load
 *  with Curios installed, or the Core isn't found when worn, start here. The whole package can be
 *  deleted without affecting anything else: the Core works carried in the inventory or offhand. */
public final class FluxiteCuriosCompat {

    private FluxiteCuriosCompat() {}

    /** Called from ModCapabilities.register, itself guarded by an isLoaded("curios") check. */
    public static void registerCapability(RegisterCapabilitiesEvent event) {
        event.registerItem(
                CuriosCapability.ITEM,
                (stack, ctx) -> (ICurio) () -> stack,
                ModItems.ABILITY_CORE.get()
        );
    }

    /** Called from AbilitySlotResolver.findAbilityCore, itself guarded by an isLoaded("curios") check. */
    public static ItemStack findCore(Player player) {
        Optional<ICuriosItemHandler> handler = CuriosApi.getCuriosInventory(player);
        if (handler.isEmpty()) return ItemStack.EMPTY;
        Optional<SlotResult> result = handler.get().findFirstCurio(ModItems.ABILITY_CORE.get());
        return result.map(SlotResult::stack).orElse(ItemStack.EMPTY);
    }
}
