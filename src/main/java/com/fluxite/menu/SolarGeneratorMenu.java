package com.fluxite.menu;

import com.fluxite.block.SolarGeneratorBlockEntity;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;

public class SolarGeneratorMenu extends BaseGeneratorMenu {

    public SolarGeneratorMenu(int windowId, Inventory playerInv, SolarGeneratorBlockEntity blockEntity) {
        super(ModMenus.SOLAR_GENERATOR_MENU.get(), windowId, playerInv, blockEntity);
    }

    public static SolarGeneratorMenu fromNetwork(int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = playerInv.player.level().getBlockEntity(pos);
        if (!(be instanceof SolarGeneratorBlockEntity generator)) {
            throw new IllegalStateException("No Solar Generator block entity at " + pos);
        }
        return new SolarGeneratorMenu(windowId, playerInv, generator);
    }

    @Override
    protected void addMachineSlots() {
        addSlot(new SlotItemHandler(itemHandler, SolarGeneratorBlockEntity.POWER_UPGRADE_SLOT, 8, 24));
        addSlot(new SlotItemHandler(itemHandler, SolarGeneratorBlockEntity.CHARGE_SLOT, 70, 24));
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
