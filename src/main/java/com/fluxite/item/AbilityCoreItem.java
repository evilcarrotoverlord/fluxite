package com.fluxite.item;

import com.fluxite.data.AbilityCoreData;
import com.fluxite.energy.AbilityCoreEnergyStorage;
import com.fluxite.energy.FeFormat;
import com.fluxite.menu.AbilityCoreMenu;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** The Ability Core: carried anywhere in the inventory it enables whatever abilities are
 *  slotted into it (see ModEvents). Shift-right-click opens the upgrade menu. */
public class AbilityCoreItem extends Item {

    // Item-bar colour per inserted storage-cell tier (T1 green, T2 brown/orange, T3 teal).
    private static final int[] TIER_BAR_COLOR = {
            0x158528, // Tier 1: rgb(21,133,40)
            0x845216, // Tier 2: rgb(132,82,22)
            0x157985  // Tier 3: rgb(21,121,133)
    };

    public AbilityCoreItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.has(ModDataComponents.ABILITY_CORE_DATA.get())) {
            stack.set(ModDataComponents.ABILITY_CORE_DATA.get(), AbilityCoreData.empty());
        }
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                serverPlayer.openMenu(new SimpleMenuProvider(
                        (windowId, inv, p) -> new AbilityCoreMenu(windowId, inv, hand),
                        Component.translatable("container.fluxite.ability_core")
                ), buf -> buf.writeEnum(hand));
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        AbilityCoreEnergyStorage energy = new AbilityCoreEnergyStorage(stack);
        tooltip.add(Component.translatable("fluxite.tooltip.fe_stored",
                FeFormat.format(energy.getEnergyStoredLong()), FeFormat.format(energy.getMaxEnergyStoredLong())));
        tooltip.add(Component.literal("Shift-right-click to open upgrades"));
    }

    // ----- Item bar: charge level under the icon, coloured by the inserted storage-cell
    // tier. -----

    @Override
    public boolean isBarVisible(ItemStack stack) {
        AbilityCoreEnergyStorage energy = new AbilityCoreEnergyStorage(stack);
        return energy.getStorageTier() >= 0 && energy.getMaxEnergyStoredLong() > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        AbilityCoreEnergyStorage energy = new AbilityCoreEnergyStorage(stack);
        long max = energy.getMaxEnergyStoredLong();
        if (max <= 0) return 0;
        double fraction = (double) energy.getEnergyStoredLong() / (double) max;
        return Math.round(13f * (float) Math.max(0.0, Math.min(1.0, fraction)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        AbilityCoreEnergyStorage energy = new AbilityCoreEnergyStorage(stack);
        int tier = energy.getStorageTier();
        if (tier < 0 || tier >= TIER_BAR_COLOR.length) return 0xFFFFFF;
        return TIER_BAR_COLOR[tier];
    }
}
