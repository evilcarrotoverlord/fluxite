package com.fluxite.compat.jade;

import com.fluxite.FluxiteMod;
import com.fluxite.block.BaseCapacitorBlock;
import com.fluxite.block.DysonTerminalBlock;
import com.fluxite.block.FluxiteAssemblerBlock;
import com.fluxite.block.FluxiteBatteryBlock;
import com.fluxite.block.FluxiteCableBlock;
import com.fluxite.block.GeneratorBlock;
import com.fluxite.block.OreAssemblerBlock;
import com.fluxite.block.RailgunBlock;
import com.fluxite.block.ReceiverBlock;
import com.fluxite.block.SolarGeneratorBlock;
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

        // Every block with an EnergyStorage.BLOCK capability has to be listed here. Registering
        // our provider for a block class is what shadows Jade's universal ForgeEnergy view, which
        // would otherwise draw its own RF bar. A block missing from this list keeps Jade's bar.
        registration.registerEnergyStorage(provider, ReceiverBlock.class);
        registration.registerEnergyStorage(provider, TransformerBlock.class);
        registration.registerEnergyStorage(provider, BaseCapacitorBlock.class);
        // The cable shows the whole connected network's total (sum of 1M-FE slices).
        registration.registerEnergyStorage(provider, FluxiteCableBlock.class);
        // A battery shows its whole connected multiblock's total (shared storage cell).
        registration.registerEnergyStorage(provider, FluxiteBatteryBlock.class);
        registration.registerEnergyStorage(provider, SolarGeneratorBlock.class);
        registration.registerEnergyStorage(provider, GeneratorBlock.class);
        registration.registerEnergyStorage(provider, FluxiteAssemblerBlock.class);
        registration.registerEnergyStorage(provider, OreAssemblerBlock.class);
        // The railgun is the one machine still on a plain int IEnergyStorage.
        registration.registerEnergyStorage(provider, RailgunBlock.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerEnergyStorageClient(new FluxiteEnergyStorageProvider());

        FluxiteBlockInfoProvider info = new FluxiteBlockInfoProvider();
        registration.registerBlockComponent(info, ReceiverBlock.class);
        registration.registerBlockComponent(info, RailgunBlock.class);
        registration.registerBlockComponent(info, DysonTerminalBlock.class);
        registration.registerBlockComponent(info, FluxiteCableBlock.class);
        registration.registerBlockComponent(info, TransformerBlock.class);
        registration.registerBlockComponent(info, BaseCapacitorBlock.class);
        registration.registerBlockComponent(info, FluxiteBatteryBlock.class);
        registration.registerBlockComponent(info, SolarGeneratorBlock.class);
        registration.registerBlockComponent(info, GeneratorBlock.class);
        registration.registerBlockComponent(info, FluxiteAssemblerBlock.class);
        registration.registerBlockComponent(info, OreAssemblerBlock.class);
    }
}