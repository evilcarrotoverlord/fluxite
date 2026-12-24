package com.fluxite.client;

import com.fluxite.block.GeneratorBlockEntity;
import com.fluxite.block.SolarGeneratorBlockEntity;
import com.fluxite.data.AbilityModuleData;
import com.fluxite.data.UpgradeTiers;
import com.fluxite.data.WarpTargetData;
import com.fluxite.energy.AbilityCoreEnergyStorage;
import com.fluxite.energy.BatteryItemEnergyStorage;
import com.fluxite.energy.FeFormat;
import com.fluxite.item.AdvancedDysonModuleItem;
import com.fluxite.item.ResistorNodeItem;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** Single source of truth for Fluxite tooltips. Universal lines always explain every job an item
 *  does; a second line is added only when the open machine actually uses that item. */
public final class FluxiteTooltipClient {

	private FluxiteTooltipClient() {}

	public static void append(ItemStack stack, List<Component> tooltip, String kind, int tier) {
		universal(stack, tooltip, kind, tier);
		contextual(stack, tooltip, kind, tier, openContext());
		if (kind.startsWith("module_")) {
			savedUpgrades(stack, tooltip);
			if ("module_warp".equals(kind)) bookmark(stack, tooltip);
		}
	}

	private static void universal(ItemStack stack, List<Component> tooltip, String kind, int tier) {
		switch (kind) {
			case "storage" -> {
				if (!validTier(tier)) return;
				add(tooltip, "fluxite.tooltip.storage.general",
						UpgradeTiers.STORAGE_BASE[tier], UpgradeTiers.STORAGE_MULT[tier]);
			}
			case "power" -> {
				if (!validTier(tier)) return;
				add(tooltip, "fluxite.tooltip.power.general",
						damageText(tier), solarPerItem(tier), UpgradeTiers.DAMAGE_POWER_MULT_PER_ITEM[tier]);
			}
			case "speed" -> {
				if (!validTier(tier)) return;
				add(tooltip, "fluxite.tooltip.speed.general", UpgradeTiers.SPEED_PERCENT_PER_ITEM[tier]);
			}
			case "efficiency" -> {
				if (!validTier(tier)) return;
				add(tooltip, "fluxite.tooltip.efficiency.general",
						UpgradeTiers.EFFICIENCY_PERCENT_PER_ITEM[tier], UpgradeTiers.EFFICIENCY_MAX_STACK[tier]);
			}
			case "defense" -> {
				if (!validTier(tier)) return;
				add(tooltip, "fluxite.tooltip.defense.general", Math.round(ResistorNodeItem.DRONE_REDUCTION[tier] * 100));
			}
			case "battery_item" -> add(tooltip, "fluxite.tooltip.battery.general", stored(stack), capacity(stack));
			case "ability_core" -> add(tooltip, "fluxite.tooltip.core.general", stored(stack), capacity(stack));
			case "module_drone" -> add(tooltip, "fluxite.tooltip.module.drone.general");
			case "module_warp" -> add(tooltip, "fluxite.tooltip.module.warp.general");
			case "module_blink" -> add(tooltip, "fluxite.tooltip.module.blink.general");
			case "module_laser" -> add(tooltip, "fluxite.tooltip.module.laser.general");
			case "module_laser_advanced" -> add(tooltip, "fluxite.tooltip.module.laser_advanced.general",
					FeFormat.format(AdvancedDysonModuleItem.PORTAL_EXTRA_FOCUS_COST));
			case "block" -> blockUniversal(stack, tooltip);
			default -> {}
		}
	}

	private static void contextual(ItemStack stack, List<Component> tooltip, String kind, int tier, String context) {
		if (context == null) return;
		switch (kind) {
			case "storage" -> {
				if (!validTier(tier)) return;
				switch (context) {
					case "battery" -> add(tooltip, "fluxite.tooltip.storage.battery", UpgradeTiers.STORAGE_MULT[tier]);
					case "core" -> add(tooltip, "fluxite.tooltip.storage.core", UpgradeTiers.STORAGE_MULT[tier]);
					case "assembler" -> add(tooltip, "fluxite.tooltip.storage.assembler", UpgradeTiers.STORAGE_MULT[tier]);
					default -> {}
				}
			}
			case "power" -> {
				if (!validTier(tier)) return;
				switch (context) {
					case "solar" -> add(tooltip, "fluxite.tooltip.power.solar", solarPerItem(tier), damageText(tier));
					case "core" -> add(tooltip, "fluxite.tooltip.power.core",
							damageText(tier), UpgradeTiers.DAMAGE_POWER_MULT_PER_ITEM[tier]);
					default -> {}
				}
			}
			case "speed" -> {
				if (!validTier(tier)) return;
				switch (context) {
					case "generator" -> add(tooltip, "fluxite.tooltip.speed.generator", generatorPerItem(tier));
					case "assembler" -> add(tooltip, "fluxite.tooltip.speed.assembler", UpgradeTiers.SPEED_PERCENT_PER_ITEM[tier]);
					case "core" -> add(tooltip, "fluxite.tooltip.speed.core", UpgradeTiers.SPEED_PERCENT_PER_ITEM[tier]);
					default -> {}
				}
			}
			case "efficiency" -> {
				if (!validTier(tier)) return;
				switch (context) {
					case "core", "assembler", "generator" -> add(tooltip, "fluxite.tooltip.efficiency.machine",
							UpgradeTiers.EFFICIENCY_PERCENT_PER_ITEM[tier], UpgradeTiers.EFFICIENCY_MAX_STACK[tier]);
					default -> {}
				}
			}
			case "defense" -> {
				if (!validTier(tier) || !"core".equals(context)) return;
				add(tooltip, "fluxite.tooltip.defense.core", Math.round(ResistorNodeItem.DRONE_REDUCTION[tier] * 100));
			}
			case "battery_item" -> {
				if ("battery".equals(context)) add(tooltip, "fluxite.tooltip.battery.context", stored(stack), capacity(stack));
			}
			case "ability_core" -> {
				if ("core".equals(context)) add(tooltip, "fluxite.tooltip.core.context");
			}
			case "module_drone" -> moduleContext(tooltip, context, "fluxite.tooltip.module.drone.core");
			case "module_warp" -> moduleContext(tooltip, context, "fluxite.tooltip.module.warp.core");
			case "module_blink" -> moduleContext(tooltip, context, "fluxite.tooltip.module.blink.core");
			case "module_laser" -> moduleContext(tooltip, context, "fluxite.tooltip.module.laser.core");
			case "module_laser_advanced" -> {
				if ("core".equals(context)) add(tooltip, "fluxite.tooltip.module.laser_advanced.core",
						FeFormat.format(AdvancedDysonModuleItem.PORTAL_EXTRA_FOCUS_COST));
			}
			default -> {}
		}
	}

	private static void moduleContext(List<Component> tooltip, String context, String key) {
		if ("core".equals(context)) add(tooltip, key);
	}

	private static void blockUniversal(ItemStack stack, List<Component> tooltip) {
		Block block = stack.getItem() instanceof BlockItem item ? item.getBlock() : null;
		if (block instanceof com.fluxite.block.SynapticCapacitorBlock) {
			add(tooltip, "fluxite.tooltip.block.capacitor",
					FeFormat.format(com.fluxite.block.SynapticCapacitorBlockEntity.BASE_CAPACITY));
		} else if (block instanceof com.fluxite.block.InfusedCapacitorBlock) {
			add(tooltip, "fluxite.tooltip.block.capacitor",
					FeFormat.format(com.fluxite.block.InfusedCapacitorBlockEntity.BASE_CAPACITY));
		} else if (block instanceof com.fluxite.block.BaseCapacitorBlock) {
			add(tooltip, "fluxite.tooltip.block.capacitor",
					FeFormat.format(com.fluxite.block.BaseCapacitorBlockEntity.BASE_CAPACITY));
		} else if (block instanceof com.fluxite.block.TransformerBlock) {
			add(tooltip, "fluxite.tooltip.block.transformer");
		} else if (block instanceof com.fluxite.block.ReceiverBlock) {
			add(tooltip, "fluxite.tooltip.block.receiver");
		} else if (block instanceof com.fluxite.block.RailgunBlock) {
			add(tooltip, "fluxite.tooltip.block.railgun");
		} else if (block instanceof com.fluxite.block.FluxiteAssemblerBlock) {
			add(tooltip, "fluxite.tooltip.block.assembler");
		} else if (block instanceof com.fluxite.block.OreAssemblerBlock) {
			add(tooltip, "fluxite.tooltip.block.ore_assembler");
		} else if (block instanceof com.fluxite.block.GeneratorBlock) {
			add(tooltip, "fluxite.tooltip.block.generator");
		} else if (block instanceof com.fluxite.block.SolarGeneratorBlock) {
			add(tooltip, "fluxite.tooltip.block.solar");
		} else if (block instanceof com.fluxite.block.FluxiteCableBlock) {
			add(tooltip, "fluxite.tooltip.block.cable");
		} else if (block instanceof com.fluxite.block.FluxiteLampBlock) {
			add(tooltip, "fluxite.tooltip.block.lamp");
		} else if (block instanceof com.fluxite.block.CollectorExtenderBlock) {
			add(tooltip, "fluxite.tooltip.block.extender");
		} else if (block instanceof com.fluxite.block.HeaterBlock) {
			add(tooltip, "fluxite.tooltip.block.heater");
		} else if (block instanceof com.fluxite.block.FluxmeterBlock) {
			add(tooltip, "fluxite.tooltip.block.fluxmeter");
		} else if (block instanceof com.fluxite.block.DysonTerminalBlock) {
			add(tooltip, "fluxite.tooltip.block.dyson_terminal");
		} else if (block instanceof com.fluxite.block.FluxiteContainerBlock) {
			add(tooltip, "fluxite.tooltip.block.container");
		} else if (block instanceof com.fluxite.block.FluxiteFurnaceBlock) {
			add(tooltip, "fluxite.tooltip.block.furnace");
		} else if (block instanceof com.fluxite.block.FluxiteOreBlock) {
			add(tooltip, "fluxite.tooltip.block.ore");
		}
	}

	private static void savedUpgrades(ItemStack stack, List<Component> tooltip) {
		AbilityModuleData data = stack.get(ModDataComponents.ABILITY_MODULE_DATA.get());
		if (data == null) return;
		long saved = data.items().stream().filter(item -> !item.isEmpty()).count();
		if (saved > 0) add(tooltip, "fluxite.tooltip.module_saved", saved);
	}

	private static void bookmark(ItemStack stack, List<Component> tooltip) {
		WarpTargetData target = stack.get(ModDataComponents.WARP_TARGET_DATA.get());
		if (target == null) return;
		BlockPos pos = target.pos();
		ResourceKey<Level> dimension = target.dimension();
		add(tooltip, "fluxite.tooltip.warp_bookmark", pos.getX(), pos.getY(), pos.getZ(), dimension.location().getPath());
	}

	private static String openContext() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		AbstractContainerMenu menu = mc.player.containerMenu;
		if (menu == null) return null;
		MenuType<?> type;
		try {
			type = menu.getType();
		} catch (UnsupportedOperationException ignored) {
			return null; // inventory/vanilla menus without a registered type
		}
		if (type == ModMenus.BATTERY_MENU.get()) return "battery";
		if (type == ModMenus.ABILITY_CORE_MENU.get()) return "core";
		if (type == ModMenus.ASSEMBLER_MENU.get()) return "assembler";
		if (type == ModMenus.ORE_ASSEMBLER_MENU.get()) return "assembler";
		if (type == ModMenus.SOLAR_GENERATOR_MENU.get()) return "solar";
		if (type == ModMenus.GENERATOR_MENU.get()) return "generator";
		if (type == ModMenus.RAILGUN_MENU.get()) return "railgun";
		if (type == ModMenus.RECEIVER_MENU.get()) return "receiver";
		if (type == ModMenus.HEATER_MENU.get()) return "heater";
		if (type == ModMenus.FLUXMETER_MENU.get()) return "fluxmeter";
		return null;
	}

	private static String stored(ItemStack stack) {
		boolean core = stack.getItem() instanceof com.fluxite.item.AbilityCoreItem;
		return FeFormat.format(core ? new AbilityCoreEnergyStorage(stack).getEnergyStoredLong()
				: new BatteryItemEnergyStorage(stack).getEnergyStoredLong());
	}

	private static String capacity(ItemStack stack) {
		boolean core = stack.getItem() instanceof com.fluxite.item.AbilityCoreItem;
		return FeFormat.format(core ? new AbilityCoreEnergyStorage(stack).getMaxEnergyStoredLong()
				: new BatteryItemEnergyStorage(stack).getMaxEnergyStoredLong());
	}

	private static boolean validTier(int tier) {
		return tier >= 0 && tier < 3;
	}

	private static String damageText(int tier) {
		double value = UpgradeTiers.DAMAGE_MULTIPLIER_PER_ITEM[tier];
		return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
	}

	private static long solarPerItem(int tier) {
		return Math.round(SolarGeneratorBlockEntity.BASE_GEN_PER_TICK *
				(UpgradeTiers.DAMAGE_MULTIPLIER_PER_ITEM[tier] - 1.0));
	}

	private static long generatorPerItem(int tier) {
		return Math.round(GeneratorBlockEntity.BASE_GEN_PER_TICK * UpgradeTiers.SPEED_PERCENT_PER_ITEM[tier] / 100.0);
	}

	private static void add(List<Component> tooltip, String key, Object... args) {
		tooltip.add(Component.translatable(key, args));
	}
}
