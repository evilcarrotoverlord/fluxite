package com.fluxite.menu;

import com.fluxite.block.GeneratorBlockEntity;
import com.fluxite.registry.ModBlocks;
import com.fluxite.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;

public class GeneratorMenu extends BaseGeneratorMenu {

    public GeneratorMenu(int windowId, Inventory playerInv, GeneratorBlockEntity blockEntity) {
        super(ModMenus.GENERATOR_MENU.get(), windowId, playerInv, blockEntity);
    }

    public static GeneratorMenu fromNetwork(int windowId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = playerInv.player.level().getBlockEntity(pos);
        if (!(be instanceof GeneratorBlockEntity generator)) {
            throw new IllegalStateException("No Generator block entity at " + pos);
        }
        return new GeneratorMenu(windowId, playerInv, generator);
    }

    @Override
    protected void addMachineSlots() {
        addSlot(new SlotItemHandler(itemHandler, GeneratorBlockEntity.SPEED_UPGRADE_SLOT, 8, 24));
        addSlot(new SlotItemHandler(itemHandler, GeneratorBlockEntity.FUEL_SLOT, 39, 24));
        addSlot(new SlotItemHandler(itemHandler, GeneratorBlockEntity.CHARGE_SLOT, 70, 24));
    }

    @Override
    protected int getMachineSlotCount() {
        return GeneratorBlockEntity.SLOT_COUNT;
    }

    @Override
    protected Block getBlock() {
        return ModBlocks.GENERATOR.get();
    }
}
