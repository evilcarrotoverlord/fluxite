package com.fluxite.compat.computercraft;

import com.fluxite.registry.ModBlockEntities;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** CC:Tweaked support, only linked when CC:Tweaked is present - the single call site
 *  (ModCapabilities.register) is guarded by ModList.isLoaded("computercraft") - CC:Tweaked's real
 *  mod id - so the JVM never
 *  resolves the CC API classes otherwise. Standard optional-capability pattern, same as the
 *  Curios/JEI/Jade/DE integrations.
 *
 *  <p>A peripheral is exposed through CC's own {@code PeripheralCapability} block capability
 *  rather than a provider registration: in CC 1.21 {@code ComputerCraftAPI} has no
 *  {@code registerPeripheralProvider} any more, and the peripheral methods themselves are
 *  discovered by reflection over the {@code IPeripheral} implementation. */
public final class ComputerCraftCompat {

    private ComputerCraftCompat() {}

    /** Called from ModCapabilities.register, itself guarded by an isLoaded("computercraft") check. */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.RAILGUN_BE.get(),
                (be, side) -> new RailgunPeripheral((com.fluxite.block.RailgunBlockEntity) be)
        );
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.RECEIVER_BE.get(),
                (be, side) -> new ReceiverPeripheral((com.fluxite.block.ReceiverBlockEntity) be)
        );
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.DYSON_TERMINAL_BE.get(),
                (be, side) -> new TerminalPeripheral((com.fluxite.block.DysonTerminalBlockEntity) be)
        );
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.FLUXITE_BATTERY.get(),
                (be, side) -> new BatteryPeripheral((com.fluxite.block.FluxiteBatteryBlockEntity) be)
        );
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.CAPACITOR_BE.get(),
                (be, side) -> new CapacitorPeripheral((com.fluxite.block.BaseCapacitorBlockEntity) be)
        );
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.INFUSED_CAPACITOR_BE.get(),
                (be, side) -> new CapacitorPeripheral((com.fluxite.block.BaseCapacitorBlockEntity) be)
        );
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.SYNAPTIC_CAPACITOR_BE.get(),
                (be, side) -> new CapacitorPeripheral((com.fluxite.block.BaseCapacitorBlockEntity) be)
        );
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.FLUXMETER_BE.get(),
                (be, side) -> new FluxmeterPeripheral((com.fluxite.block.FluxmeterBlockEntity) be)
        );
        event.registerBlockEntity(
                PeripheralCapability.get(),
                ModBlockEntities.FLUXITE_LAMP_BE.get(),
                (be, side) -> new LampPeripheral((com.fluxite.block.FluxiteLampBlockEntity) be)
        );
    }
}
