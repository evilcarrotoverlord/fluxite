package com.fluxite.menu;

import com.fluxite.block.SolarGeneratorBlockEntity;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.items.SlotItemHandler;

public class SolarGeneratorMenu extends BaseGeneratorMenu {

    public SolarGeneratorMenu(int windowId, Inventory playerInv, SolarGeneratorBlockEntity blockEntity) {
        super(ModMenus.SOLAR_GENERATOR_MENU.get(), windowId, playerInv, blockEntity);
    }

    public static SolarGeneratorMenu fromNetwork(int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        return fromNetwork(windowId, playerInv, buf, SolarGeneratorBlockEntity.class, (wid, inv, be) -> new SolarGeneratorMenu(wid, inv, be));
    }

    @Override
    protected void addMachineSlots() {
        addSlot(new SlotItemHandler(itemHandler, SolarGeneratorBlockEntity.POWER_UPGRADE_SLOT, 8, 24));
        addSlot(new SlotItemHandler(itemHandler, SolarGeneratorBlockEntity.CHARGE_SLOT, 150, 24));
    }

    @Override
    protected int getMachineSlotCount() {
        return SolarGeneratorBlockEntity.SLOT_COUNT;
    }

    @Override
    protected Block getBlock() {
        return ModBlocks.SOLAR_GENERATOR.get();
    }
}
