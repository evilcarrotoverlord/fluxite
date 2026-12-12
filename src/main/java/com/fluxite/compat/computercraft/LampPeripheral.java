package com.fluxite.compat.computercraft;

import com.fluxite.block.FluxiteLampBlock;
import com.fluxite.block.FluxiteLampBlockEntity;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

/** CC:Tweaked peripheral for a fluxite lamp. The colour is a render-only override: it never
 *  changes the block, so breaking the lamp still drops the block it was placed as. */
public class LampPeripheral implements IPeripheral {

	private final FluxiteLampBlockEntity lamp;

	public LampPeripheral(FluxiteLampBlockEntity lamp) {
		this.lamp = lamp;
	}

	@Override
	public final String getType() {
		return "fluxite:lamp";
	}

	@Override
	public final Object getTarget() {
		return lamp;
	}

	@Override
	public final boolean equals(IPeripheral other) {
		return other instanceof LampPeripheral p && p.lamp == lamp;
	}

	@Override
	public final int hashCode() {
		return System.identityHashCode(lamp);
	}

	/** The colour currently being rendered, including any override. */
	@LuaFunction(mainThread = true)
	public final String getColor() {
		return lamp.getDisplayColor().getName();
	}

	/** The colour the block was placed as, ignoring any override. */
	@LuaFunction(mainThread = true)
	public final String getBaseColor() {
		return lamp.getBlockColor().getName();
	}

	@LuaFunction(mainThread = true)
	public final boolean hasOverride() {
		return lamp.getColorOverride() != null;
	}

	/** Sets the rendered colour by dye name, e.g. "cyan" or "light_blue". */
	@LuaFunction(mainThread = true)
	public final boolean setColor(String color) {
		DyeColor dye = dye(color);
		if (dye == null) return false;
		lamp.setColorOverride(dye);
		return true;
	}

	/** Drops the override and renders the block's own colour again. */
	@LuaFunction(mainThread = true)
	public final void clearColor() {
		lamp.setColorOverride(null);
	}

	/** The current layout, 1-6. This is the block's real CONFIG property, not a render override. */
	@LuaFunction(mainThread = true)
	public final int getState() {
		return lamp.getBlockState().getValue(FluxiteLampBlock.CONFIG) + 1;
	}

	/** Switches the lamp to layout 1-6. Returns false when the value is out of range or there is no level. */
	@LuaFunction(mainThread = true)
	public final boolean setState(int state) {
		if (state < 1 || state > 6) return false;
		if (lamp.getLevel() == null || lamp.getLevel().isClientSide()) return false;
		BlockState updated = lamp.getBlockState().setValue(FluxiteLampBlock.CONFIG, state - 1);
		lamp.getLevel().setBlock(lamp.getBlockPos(), updated, Block.UPDATE_ALL);
		return true;
	}

	private static DyeColor dye(String name) {
		if (name == null) return null;
		return DyeColor.byName(name.toLowerCase(Locale.ROOT), null);
	}
}
