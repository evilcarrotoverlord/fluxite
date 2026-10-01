package com.fluxite.item;

import com.fluxite.FluxiteMod;
import com.fluxite.data.BatteryData;
import com.fluxite.energy.BatteryItemEnergyStorage;
import com.fluxite.energy.FeFormat;
import com.fluxite.menu.BatteryMenu;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** The battery's item form: a GeoBlockItem that renders the same geo model in hand, holds the
 *  battery's whole contents in its BatteryData component (so it can be charged with FE, or carry
 *  a dismantled block's charge), and opens the battery GUI on shift-right-click. Its charge bar
 *  under the icon is coloured by the installed storage-cell tier. */
public class FluxiteBatteryItem extends FluxiteGeoBlockItem {

    // Item-bar colour per installed storage-cell tier (T1 green, T2 brown, T3 teal) -
    // same values as the battery GUI.
    private static final int[] TIER_BAR_COLOR = {
            0x158528, // Tier 1: rgb(21,133,40)
            0x845216, // Tier 2: rgb(132,82,22)
            0x157985  // Tier 3: rgb(21,121,133)
    };

    public FluxiteBatteryItem(Block block) {
        super(block, new Item.Properties().stacksTo(1),
                ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/battery.geo.json"),
                ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"),
                ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "animations/item/battery.animation.json"));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.has(ModDataComponents.BATTERY_DATA.get())) {
            stack.set(ModDataComponents.BATTERY_DATA.get(), BatteryData.empty());
        }
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                serverPlayer.openMenu(new SimpleMenuProvider(
                        (windowId, inv, p) -> new BatteryMenu(windowId, inv, hand),
                        Component.translatable("container.fluxite.battery")
                ), buf -> {
                    buf.writeByte(1);
                    buf.writeEnum(hand);
                });
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        BatteryItemEnergyStorage energy = new BatteryItemEnergyStorage(stack);
        tooltip.add(Component.translatable("fluxite.tooltip.fe_stored",
                FeFormat.format(energy.getEnergyStoredLong()), FeFormat.format(energy.getMaxEnergyStoredLong())));
        tooltip.add(Component.literal("Shift-right-click to open the battery"));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        BatteryItemEnergyStorage energy = new BatteryItemEnergyStorage(stack);
        return energy.getMaxEnergyStoredLong() > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        BatteryItemEnergyStorage energy = new BatteryItemEnergyStorage(stack);
        long max = energy.getMaxEnergyStoredLong();
        if (max <= 0) return 0;
        double fraction = (double) energy.getEnergyStoredLong() / (double) max;
        return Math.round(13f * (float) Math.max(0.0, Math.min(1.0, fraction)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        BatteryItemEnergyStorage energy = new BatteryItemEnergyStorage(stack);
        int tier = energy.getStorageTier();
        if (tier < 0 || tier >= TIER_BAR_COLOR.length) return 0xFFFFFF;
        return TIER_BAR_COLOR[tier];
    }
}