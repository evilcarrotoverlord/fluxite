package com.fluxite.compat.jade;

import java.util.UUID;

import com.fluxite.FluxiteMod;
import com.fluxite.block.DysonTerminalBlockEntity;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.energy.IEnergyStorageLong;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.config.IPluginConfig;

/**
 * Adds the things Jade's built-in views have no place for: who owns a receiver or railgun, and an
 * energy bar using the mod's own GUI art instead of Jade's.
 *
 * <p>The long-backed energy readout is still produced by {@link FluxiteEnergyStorageProvider},
 * which also exists to shadow Jade's universal energy view (that one clamps to 2.147G FE, because
 * the capability is an int-based {@code IEnergyStorage}). That provider deliberately renders
 * nothing itself so the bar is not drawn twice - this class draws the one you see.
 */
public class FluxiteBlockInfoProvider implements IBlockComponentProvider {

    @Override
    public net.minecraft.resources.ResourceLocation getUid() {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "block_info");
    }

@Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor.getBlockEntity() instanceof ReceiverBlockEntity receiver) {
            addOwner(tooltip, receiver.owner);
        } else if (accessor.getBlockEntity() instanceof RailgunBlockEntity railgun) {
            addOwner(tooltip, railgun.owner);
        } else if (accessor.getBlockEntity() instanceof DysonTerminalBlockEntity terminal) {
            addOwner(tooltip, terminal.owner);
            tooltip.add(Component.literal("Access: " + (terminal.publicAccess ? "Public" : "Owner only"))
                    .withStyle(ChatFormatting.GRAY));
        }

        long[] energy = energyOf(accessor);
        if (energy != null) {
            int color = FluxiteEnergyTier.of(accessor.getBlockEntity()).colorArgb();
            tooltip.add(new FluxiteEnergyBarElement(energy[0], energy[1], color));
        }
    }

/** {@code {stored, capacity}}, or null if this block has nothing to show. */
    private static long[] energyOf(BlockAccessor accessor) {
        if (accessor.getBlockEntity() instanceof FluxiteBatteryBlockEntity battery) {
            // A battery's readout is the whole connected multiblock, matching the GUI.
            return battery.getClusterEnergyStats();
        }
        if (accessor.getBlockEntity() instanceof IEnergyStorageLong storage) {
            long max = storage.getMaxEnergyStoredLong();
            if (max > 0) {
                return new long[]{storage.getEnergyStoredLong(), max};
            }
            return null;
        }
        // The railgun is the one machine still on a plain int IEnergyStorage.
        if (accessor.getBlockEntity() instanceof net.neoforged.neoforge.energy.IEnergyStorage storage) {
            int max = storage.getMaxEnergyStored();
            if (max > 0) {
                return new long[]{storage.getEnergyStored(), max};
            }
        }
        return null;
    }

    private static void addOwner(ITooltip tooltip, UUID owner) {
        tooltip.add(Component.translatable("jade.fluxite.owner",
                owner == null ? Component.translatable("jade.fluxite.owner.none").withStyle(ChatFormatting.DARK_GRAY)
                        : nameOf(owner)).withStyle(ChatFormatting.GRAY));
    }

    /** Resolves a UUID through the tab list. There is no player list on the client, and the
     *  owner is not something worth round-tripping to the server just for a tooltip. */
    private static Component nameOf(UUID id) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return Component.literal(id.toString()).withStyle(ChatFormatting.GRAY);
        var info = connection.getPlayerInfo(id);
        if (info != null && info.getProfile().getName() != null) {
            return Component.literal(info.getProfile().getName());
        }
        return Component.literal(id.toString()).withStyle(ChatFormatting.GRAY);
    }
}