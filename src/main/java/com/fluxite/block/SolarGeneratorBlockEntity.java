package com.fluxite.block;

import com.fluxite.data.UpgradeTiers;
import com.fluxite.energy.GeneratorEnergyStorage;
import com.fluxite.inventory.SolarGeneratorItemHandler;
import com.fluxite.item.DamageUpgradeItem;
import com.fluxite.menu.SolarGeneratorMenu;
import com.fluxite.registry.ModBlockEntities;
import com.fluxite.util.SunPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class SolarGeneratorBlockEntity extends BaseGeneratorBlockEntity {

    public static final int POWER_UPGRADE_SLOT = 0;
    public static final int CHARGE_SLOT = 1;
    public static final int SLOT_COUNT = 2;

    public static final long BASE_GEN_PER_TICK = 100L;
    public static final long BASE_CAPACITY = 100_000L;

    public SolarGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SOLAR_GENERATOR.get(), pos, state);
        this.itemHandler = new SolarGeneratorItemHandler(this);
        this.energyStorage = new GeneratorEnergyStorage(this);
    }

    @Override
    protected int getChargeSlot() {
        return CHARGE_SLOT;
    }

    @Override
    protected long getCapacity() {
        return BASE_CAPACITY;
    }

    private double genMultiplier() {
        ItemStack stack = itemHandler.getStackInSlot(POWER_UPGRADE_SLOT);
        if (stack.getItem() instanceof DamageUpgradeItem upgrade) {
            return UpgradeTiers.damageMultiplierForStack(upgrade.getTier(), stack.getCount());
        }
        return 1.0;
    }

    /** Output multiplier while it rains / thunders on this panel (thunder replaces rain, it does not
     *  stack on top of it). Only applied where the biome actually has precipitation. */
    public static final double RAIN_MULTIPLIER = 0.6;
    public static final double THUNDER_MULTIPLIER = 0.3;
    /** Sun height (sine of its elevation) at which the panel reaches full daylight output. */
    private static final float FULL_SUN_HEIGHT = 0.35F;
    /** How often (ticks) the sun/weather/sky-exposure factor is re-evaluated. */
    private static final int LIGHT_REFRESH_TICKS = 10;

    private double cachedLightFactor = 0.0;
    private int lightRefreshCooldown = 0;

    /** 0..1: how much sun reaches the panel right now. Zero without open sky or while the sun is
     *  below the horizon (the old stored-sky-light check never went below 4/15 at night); in between
     *  it follows the sun's height with a smooth dawn/dusk ramp, dimmed by weather. */
    private double computeLightFactor(Level level, BlockPos pos) {
        if (!level.dimensionType().hasSkyLight()) return 0.0;
        BlockPos above = pos.above();
        if (!level.canSeeSky(above)) return 0.0;

        double exposure = level.getBrightness(LightLayer.SKY, above) / 15.0;
        if (exposure <= 0.0) return 0.0;

        float sunHeight = SunPosition.direction(level.getTimeOfDay(1.0F)).y;
        if (sunHeight <= 0.0F) return 0.0;
        double ramp = Math.min(1.0, sunHeight / FULL_SUN_HEIGHT);
        double daylight = ramp * ramp * (3.0 - 2.0 * ramp);

        double weather = 1.0;
        if (level.getBiome(above).value().hasPrecipitation()) {
            weather = 1.0 - level.getRainLevel(1.0F) * (1.0 - RAIN_MULTIPLIER);
            weather = Math.min(weather, 1.0 - level.getThunderLevel(1.0F) * (1.0 - THUNDER_MULTIPLIER));
        }
        return daylight * weather * exposure;
    }

    @Override
    protected void tick(Level level, BlockPos pos, BlockState state) {
        if (lightRefreshCooldown-- <= 0) {
            lightRefreshCooldown = LIGHT_REFRESH_TICKS;
            cachedLightFactor = computeLightFactor(level, pos);
        }
        double lightFactor = cachedLightFactor;
        double multiplier = genMultiplier();
        long generated = lightFactor > 0.0 ? Math.round(BASE_GEN_PER_TICK * lightFactor * multiplier) : 0L;

        long beforeEnergy = storedEnergy;
        long beforeGen = currentGenPerTick;

        currentGenPerTick = generated;
        if (generated > 0) {
            storedEnergy = Math.min(getMaxEnergyStoredLong(), storedEnergy + generated);
        }

        chargeHeldItem();
        pushEnergyToNeighbors(level, pos);
        updateGeneratingState(level, pos, state, generated > 0);

        if (storedEnergy != beforeEnergy || currentGenPerTick != beforeGen) {
            setChangedAndSync();
        }
    }

    private void updateGeneratingState(Level level, BlockPos pos, BlockState state, boolean generating) {
        if (state.hasProperty(SolarGeneratorBlock.GENERATING) && state.getValue(SolarGeneratorBlock.GENERATING) != generating) {
            level.setBlock(pos, state.setValue(SolarGeneratorBlock.GENERATING, generating), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.fluxite.solar_generator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new SolarGeneratorMenu(containerId, playerInventory, this);
    }
}
