package com.fluxite.item;

import com.fluxite.ability.AbilitySlotResolver;
import com.fluxite.data.AbilityCoreData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Goes in the Ability Core's dedicated defense slot, defending its wearer against incoming
 *  Drone hits (see DroneEntity for the math) and fully refusing Blink Strike lock-ons.
 *  findTier() locates it through the same core search everything else uses. */
public class ResistorNodeItem extends Item {

    /** Flat drone-damage reduction per tier - 20%/40%/60%, see DroneEntity. */
    public static final float[] DRONE_REDUCTION = {0.20f, 0.40f, 0.60f};

    private final int tier; // 0, 1, 2

    public ResistorNodeItem(int tier, Properties properties) {
        super(properties.stacksTo(1));
        this.tier = tier;
    }

    public int getTier() {
        return tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fluxite.tooltip.resistor_node"));
        tooltip.add(Component.translatable("fluxite.tooltip.resistor_node_drone", (int) (DRONE_REDUCTION[tier] * 100)));
    }

    /** Installed node's tier (0/1/2), or -1 with no core / an empty defense slot. */
    public static int findTier(Player player) {
        ItemStack core = AbilitySlotResolver.findAbilityCore(player);
        if (core.isEmpty()) return -1;
        AbilityCoreData data = core.getOrDefault(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
        List<ItemStack> items = data.items();
        if (UpgradeTiers.DEFENSE_SLOT_INDEX >= items.size()) return -1;
        ItemStack defense = items.get(UpgradeTiers.DEFENSE_SLOT_INDEX);
        if (defense.getItem() instanceof ResistorNodeItem resistor) {
            return resistor.getTier();
        }
        return -1;
    }
}
