package com.fluxite.item;

import com.fluxite.data.AbilityModuleData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Base for ability module items (Drone/Warp/Blink Strike/Dyson Laser Control). Each one carries its
 *  own {@link AbilityModuleData} component with its upgrade slots; the Ability Core copies those
 *  into/out of its expansion slots when the module is placed/removed. Subclasses append their own
 *  flavour lines via {@link #appendModuleHoverText}.
 *
 *  <p><b>How many upgrade slots a module offers is per-module</b>, not the core's global
 *  {@link UpgradeTiers#EXPANSION_SLOTS_PER_ABILITY}. The core always reserves three slots per row so
 *  the layout does not shift when modules change, but a module with fewer slots has the rest locked
 *  out - it cannot accept a chip there and the core does not draw the slot. Drone and Warp take the
 *  full three; Blink Strike and the Dyson Laser Control Module take a single one each, since one
 *  upgrade is all either of them reads. */
public abstract class AbilityModuleItem extends Item {

    private final int expansionSlots;

    public AbilityModuleItem(Properties properties) {
        this(properties, 1);
    }

    public AbilityModuleItem(Properties properties, int maxStack) {
        this(properties, maxStack, UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY);
    }

    public AbilityModuleItem(Properties properties, int maxStack, int expansionSlots) {
        super(properties.stacksTo(maxStack));
        this.expansionSlots = expansionSlots;
    }

    /** How many upgrade slots this module offers, out of the core's
     *  {@link UpgradeTiers#EXPANSION_SLOTS_PER_ABILITY} reserved per row. */
    public int expansionSlots() {
        return expansionSlots;
    }

    /** {@link #expansionSlots()} for a stack, falling back to the full count for anything that is
     *  not a module. Used by the core, which has a slot index rather than an item in hand. */
    public static int expansionSlotsOf(ItemStack stack) {
        return stack != null && stack.getItem() instanceof AbilityModuleItem module
                ? module.expansionSlots()
                : UpgradeTiers.EXPANSION_SLOTS_PER_ABILITY;
    }

    /** The module's own stored fire mode. Off - damage only - unless it has been set on the item,
     *  so a module that has never been toggled behaves the safe way. */
    public static boolean destructionMode(ItemStack stack) {
        AbilityModuleData data = stack.get(ModDataComponents.ABILITY_MODULE_DATA.get());
        return data != null && data.destructionMode();
    }

    /** Stores the fire mode on the module itself, so it travels with the module out of the core and
     *  back. Static because the core has a slot rather than an item subclass to call it on. */
    public static void setDestructionMode(ItemStack stack, boolean mode) {
        AbilityModuleData data = stack.get(ModDataComponents.ABILITY_MODULE_DATA.get());
        stack.set(ModDataComponents.ABILITY_MODULE_DATA.get(),
                (data == null ? AbilityModuleData.empty() : data).withDestructionMode(mode));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        AbilityModuleData data = stack.get(ModDataComponents.ABILITY_MODULE_DATA.get());
        if (data != null) {
            long saved = data.items().stream().filter(itemStack -> !itemStack.isEmpty()).count();
            if (saved > 0) {
                tooltip.add(Component.translatable("fluxite.tooltip.module_saved", saved));
            }
        }
        appendModuleHoverText(stack, context, tooltip, flag);
    }

    /** Ability-specific hover lines (e.g. Drone/Warp/Blink instructions). */
    protected void appendModuleHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {}
}