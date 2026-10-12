package com.fluxite.compat.jade;

import com.fluxite.FluxiteMod;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.energy.IEnergyStorageLong;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.view.ClientViewGroup;
import snownee.jade.api.view.EnergyView;
import snownee.jade.api.view.IClientExtensionProvider;
import snownee.jade.api.view.IServerExtensionProvider;
import snownee.jade.api.view.ViewGroup;

import java.util.List;

/** Honestly shows the receiver structure's long-backed stored energy in Jade. Unlike the built-in
 *  universal energy view the transformer exposes a plain int IEnergyStorage, so Jade reads the
 *  value clamped to 2.147G FE - this provider reads IEnergyStorageLong instead and shadows the
 *  int capability's view for the structure blocks. */
public class FluxiteEnergyStorageProvider implements IServerExtensionProvider<CompoundTag>, IClientExtensionProvider<CompoundTag, EnergyView> {

    private static final String CURRENT_KEY = "Cur";
    private static final String CAPACITY_KEY = "Capacity";

    /** Must sort before Jade's default energy provider (default priority 1000) in the per-block
     *  extension lookup, whose first match wins. */
    @Override
    public int getDefaultPriority() {
        return 800;
    }

    @Override
    public ResourceLocation getUid() {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "energy_storage");
    }

    @Override
    public List<ViewGroup<CompoundTag>> getGroups(Accessor<?> accessor) {
        if (!(accessor instanceof BlockAccessor block)) return List.of();
        if (block.getBlockEntity() instanceof FluxiteBatteryBlockEntity battery) {
            // A battery's Jade readout is the whole NEUTRAL-chained cluster, not just itself.
            long[] stats = battery.getClusterEnergyStats();
            if (stats[1] <= 0) return List.of();
            return List.of(new ViewGroup<>(List.of(EnergyView.of(stats[0], stats[1]))));
        }
        if (!(block.getBlockEntity() instanceof IEnergyStorageLong storage)) return List.of();
        long max = storage.getMaxEnergyStoredLong();
        if (max <= 0) return List.of();
        return List.of(new ViewGroup<>(List.of(EnergyView.of(storage.getEnergyStoredLong(), max))));
    }

    /**
     * Deliberately renders nothing. This provider is registered for two reasons - it supplies the
     * long-backed values, and registering it for these blocks is what shadows Jade's universal
     * energy view (priority 800, ahead of Jade's default 1000), which would otherwise clamp to
     * 2.147G FE. The bar that actually appears is drawn by {@link FluxiteBlockInfoProvider} using
     * the mod's GUI art; returning Jade's own {@code EnergyView} here would draw a second, Jade-
     * styled bar underneath it.
     */
    @Override
    public List<ClientViewGroup<EnergyView>> getClientGroups(Accessor<?> accessor, List<ViewGroup<CompoundTag>> groups) {
        return List.of();
    }
}