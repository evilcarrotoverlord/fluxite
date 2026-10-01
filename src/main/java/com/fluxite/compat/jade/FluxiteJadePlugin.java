package com.fluxite.compat.jade;

import com.fluxite.FluxiteMod;
import com.fluxite.block.FluxiteBatteryBlock;
import com.fluxite.block.FluxiteCableBlock;
import com.fluxite.block.BaseCapacitorBlock;
import com.fluxite.block.ReceiverBlock;
import com.fluxite.block.TransformerBlock;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Discovered by Jade's @WailaPlugin scan only while Jade is installed - safe for players
 *  without it (the Jade API is compileOnly, see build.gradle). */
@WailaPlugin(FluxiteMod.MODID)
public class FluxiteJadePlugin implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration registration) {
        FluxiteEnergyStorageProvider provider = new FluxiteEnergyStorageProvider();
        registration.registerEnergyStorage(provider, ReceiverBlock.class);
        registration.registerEnergyStorage(provider, TransformerBlock.class);
        registration.registerEnergyStorage(provider, BaseCapacitorBlock.class);
        // The cable shows the whole connected network's total (sum of 1M-FE slices).
        registration.registerEnergyStorage(provider, FluxiteCableBlock.class);
        // A battery shows its whole NEUTRAL-chained cluster's total (shared storage cell).
        registration.registerEnergyStorage(provider, FluxiteBatteryBlock.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerEnergyStorageClient(new FluxiteEnergyStorageProvider());
    }
}