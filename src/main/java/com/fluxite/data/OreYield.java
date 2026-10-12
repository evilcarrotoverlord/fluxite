package com.fluxite.data;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Works out how fast an ore block "grows" from worldgen data, for the Ore Assembler.
 *
 * <p>The rate is the ore's own worldgen footprint: how many biomes spawn it (capped at
 * {@link #MAX_BIOMES}), multiplied by its spawn tries per chunk, multiplied by its vein
 * (cluster) size, divided by {@link #DIVISOR}. Deepslate copper works out to 128/tick, which
 * means a full {@link #PROGRESS_TARGET} bar in about 157 ticks.
 *
 * <p>Everything is derived from the live registries, so datapack and modpack changes to ore
 * placement are picked up automatically and an ore with no vanilla placement (a decorative
 * block, say) resolves to zero and is rejected by the machine.
 *
 * <p>The scan is done once and cached; a full pass touches every placed feature and every
 * biome, which is far too slow to repeat per tick.
 */
public final class OreYield {

    /** The common ore tag. An item must be in here to be accepted as the seed ore. */
    public static final TagKey<Item> ORES = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("c", "ores"));
    /** How many biomes an ore is allowed to count for. */
    public static final int MAX_BIOMES = 8;
    /** Progress bar fill level that counts as a completed batch. */
    public static final int PROGRESS_TARGET = 20_000;
    /** Flat divisor turning "ore per chunk" into "ore per tick". */
    private static final int DIVISOR = 20;

    /** One placed feature that generates a given ore. */
    private record FeatureInfo(ResourceLocation id, int clusterSize, float tries) {}

    /** The derived numbers for one ore block. {@code tries} and {@code clusterSize} are the raw
     *  worldgen inputs, kept so the GUI can show how a number was reached. */
    public record Info(int biomeCount, float tries, float clusterSize, int perTick) {
        public boolean valid() {
            return perTick > 0;
        }
    }

private static Map<Block, List<FeatureInfo>> featureIndex;
    private static Map<ResourceLocation, Set<ResourceLocation>> biomeFeatures;
    private static Map<Block, Info> resolved;
    /** The registry set the caches above were built from, so a world change can rebuild rather
     *  than silently reuse another world's numbers. */
    private static RegistryAccess builtAgainst;

    private static Field countField;
    private static boolean countFieldResolved;

    private OreYield() {}

    /** Called on server stop so a new world rebuilds against its own registries. */
    public static void invalidate() {
        featureIndex = null;
        biomeFeatures = null;
        resolved = null;
        builtAgainst = null;
    }

    /**
     * Builds the whole table up front - one pass over the placed-feature and biome registries,
     * then every ore in {@link #ORES} priced.
     *
     * <p>Called on world load / server start so that neither a player inserting an ore nor JEI
     * opening the page ever pays for the scan. Everything here is cached afterwards, so the
     * machine's tick only ever does a map lookup.
     */
    public static void precomputeAll(RegistryAccess access) {
        if (featureIndex != null && builtAgainst == access) return;

        featureIndex = new HashMap<>();
        biomeFeatures = new HashMap<>();
        resolved = new HashMap<>();
        builtAgainst = access;

        buildIndex(access);
        for (Block ore : oresInTag(access)) {
            resolved.computeIfAbsent(ore, OreYield::compute);
        }
    }

    /** Every ore block the machine will accept, or nothing if the tag isn't loaded yet. */
    public static java.util.Collection<Block> oresInTag(RegistryAccess access) {
        java.util.List<Block> out = new java.util.ArrayList<>();
        var tag = access.registryOrThrow(Registries.ITEM).getTag(ORES);
        if (tag.isEmpty()) return out;
        for (var holder : tag.get()) {
            if (holder.value() instanceof net.minecraft.world.item.BlockItem blockItem) {
                out.add(blockItem.getBlock());
            }
        }
        return out;
    }

    /** {@code perTick} for the ore, or an invalid record if it generates nothing. */
    public static Info of(ServerLevel level, Block ore) {
        return of(level.registryAccess(), ore);
    }

    /** Registry-driven entry point, so the JEI page can price ores client-side from the synced
     *  placed-feature and biome registries without needing a ServerLevel. */
    public static Info of(RegistryAccess access, Block ore) {
        if (featureIndex == null || builtAgainst != access) {
            precomputeAll(access);
        }
        return resolved.computeIfAbsent(ore, OreYield::compute);
    }

    private static Info compute(Block ore) {
        List<FeatureInfo> features = featureIndex.get(ore);
        if (features == null || features.isEmpty()) {
            return new Info(0, 0f, 0f, 0);
        }

        float tries = 0f;
        int maxCluster = 0;
        Set<ResourceLocation> ids = new HashSet<>();
        for (FeatureInfo info : features) {
            tries += info.tries();
            maxCluster = Math.max(maxCluster, info.clusterSize());
            ids.add(info.id());
        }

        int biomes = 0;
        for (Set<ResourceLocation> inBiome : biomeFeatures.values()) {
            for (ResourceLocation id : ids) {
                if (inBiome.contains(id)) {
                    biomes++;
                    break;
                }
            }
        }

        int cappedBiomes = Math.min(biomes, MAX_BIOMES);
        int perTick = (int) (cappedBiomes * tries * maxCluster / DIVISOR);
        return new Info(biomes, tries, maxCluster, perTick);
    }

    private static void buildIndex(RegistryAccess access) {
        featureIndex = new HashMap<>();
        biomeFeatures = new HashMap<>();

        Registry<PlacedFeature> placedFeatures =
                access.registryOrThrow(Registries.PLACED_FEATURE);
        for (ResourceLocation id : placedFeatures.keySet()) {
            PlacedFeature placed = placedFeatures.get(id);
            if (placed == null) continue;
            if (!(placed.feature().value().feature() instanceof OreFeature)) continue;
            if (!(placed.feature().value().config() instanceof OreConfiguration config)) continue;

            float tries = triesOf(placed);
            for (OreConfiguration.TargetBlockState target : config.targetStates) {
                Block block = target.state.getBlock();
                featureIndex
                        .computeIfAbsent(block, k -> new ArrayList<>())
                        .add(new FeatureInfo(id, config.size, tries));
            }
        }

        Registry<Biome> biomes = access.registryOrThrow(Registries.BIOME);
        for (ResourceLocation id : biomes.keySet()) {
            Biome biome = biomes.get(id);
            if (biome == null) continue;

            Set<ResourceLocation> ids = new HashSet<>();
            for (var group : biome.getGenerationSettings().features()) {
                for (Holder<PlacedFeature> feature : group) {
                    ResourceLocation featureId = feature.unwrapKey()
                            .map(k -> k.location()).orElse(null);
                    if (featureId != null) ids.add(featureId);
                }
            }
            biomeFeatures.put(id, ids);
        }
    }

    /**
     * Expected placement attempts per chunk.
     *
     * <p>{@link CountPlacement} keeps its {@link IntProvider} private and exposes only a
     * protected per-position evaluation, so the field is read reflectively (once, and cached).
     * The expected value of a provider is taken as the midpoint of its range, which is exact
     * for the constant providers vanilla ore uses and close enough for the randomised ones.
     */
    private static float triesOf(PlacedFeature placed) {
        for (var modifier : placed.placement()) {
            if (modifier instanceof CountPlacement count) {
                IntProvider provider = countProvider(count);
                if (provider == null) return 1f;
                return (provider.getMinValue() + provider.getMaxValue()) / 2f;
            }
        }
        return 1f;
    }

    private static IntProvider countProvider(CountPlacement placement) {
        if (!countFieldResolved) {
            countFieldResolved = true;
            try {
                countField = CountPlacement.class.getDeclaredField("count");
                countField.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                countField = null;
            }
        }
        if (countField == null) return null;
        try {
            Object value = countField.get(placement);
            return value instanceof IntProvider provider ? provider : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
