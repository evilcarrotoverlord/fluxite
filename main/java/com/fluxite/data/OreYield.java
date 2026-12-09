package com.fluxite.data;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import com.fluxite.FluxiteMod;
import java.util.ArrayList;
import java.util.EnumMap;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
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
    public static final int PROGRESS_TARGET = 60_000;
    /** Flat divisor turning "ore per chunk" into "ore per tick". */
    private static final int DIVISOR = 20;

/** One placed feature that generates a given ore. {@code blocks} is the feature's expected ore
     *  blocks per chunk in a biome that has it - tries (already divided by any rarity filter)
     *  multiplied by vein size - so features are directly comparable and can simply be summed. */
    private record FeatureInfo(ResourceLocation id, int clusterSize, float tries, float blocks) {}

    /** The derived numbers for one ore block. {@code tries} and {@code clusterSize} are the raw
     *  worldgen inputs, kept so the GUI can show how a number was reached. */
    public record Info(int biomeCount, float tries, float clusterSize, int perTick) {
        public boolean valid() {
            return perTick > 0;
        }
    }

private static Map<Block, List<FeatureInfo>> featureIndex;
    private static Map<ResourceLocation, Set<ResourceLocation>> biomeFeatures;
    /** Which dimension a biome belongs to, which is what the cost weights are keyed on. A biome
     * that carries no dimension effect is treated as overworld. */
    public enum Dimension {
        OVERWORLD(1.0F), NETHER(2.0F), END(3.0F), OTHER(3.0F);
    
        public final float weight;
        Dimension(float weight) { this.weight = weight; }
    }

    private static Map<Block, Info> resolved;
    private static Map<ResourceLocation, Dimension> biomeDimension;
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
        biomeDimension = null;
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
    public static boolean precomputeAll(RegistryAccess access) {
        if (featureIndex != null && builtAgainst == access) return true;

        Map<Block, List<FeatureInfo>> index = new HashMap<>();
        Map<ResourceLocation, Set<ResourceLocation>> biomes = new HashMap<>();
        Map<ResourceLocation, Dimension> dims = new HashMap<>();
        // Registries may not exist yet - on the client, LevelEvent.Load fires from inside
        // ClientLevel's constructor, before the worldgen registries arrive - so bail WITHOUT
        // touching the published state. Publishing an empty index and claiming it was built for
        // this access would make every later lookup skip the rebuild and resolve every ore as
        // invalid, with no error anywhere.
        if (!buildIndex(access, index, biomes, dims)) return false;

        Map<Block, Info> results = new HashMap<>();
        for (Block ore : oresInTag(access)) {
            results.computeIfAbsent(ore, ore2 -> compute(ore2, index, biomes, dims));
        }

        featureIndex = index;
        biomeFeatures = biomes;
        biomeDimension = dims;
        resolved = results;
        builtAgainst = access;
        logUnpriced(results);
        return true;
    }

    /** Names every {@code c:ores} entry that priced to nothing.
     *
     *  <p>Such an ore is rejected by the machine and the player is told nothing but "no recipe",
     *  which is indistinguishable from a balance problem. Each one is a specific, fixable gap -
     *  an ore with no placed feature of its own, a deepslate variant the mod never gave a
     *  feature, a structure-only ore that appears in no biome's generation settings - so it is
     *  worth saying out loud which pack ores are quietly unusable. */
    private static void logUnpriced(Map<Block, Info> results) {
        // Wrapped whole: this is diagnostic output, and it runs inside precomputeAll, which JEI
        // calls during recipe registration. An exception here takes the whole plugin down and
        // every Fluxite category with it - a missing log line is never worth a blank JEI screen.
        try {
            List<String> unpriced = new ArrayList<>();
            for (var entry : results.entrySet()) {
                if (entry.getValue().perTick() <= 0) {
                    var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                            .getKey(entry.getKey());
                    unpriced.add(key == null ? entry.getKey().toString() : key.toString());
                }
            }
            if (unpriced.isEmpty()) return;
            unpriced.sort(String::compareTo);
            com.mojang.logging.LogUtils.getLogger().warn(
                    "[Fluxite] {} ore(s) are in c:ores but generated nowhere, so the Ore Assembler "
                            + "will refuse them: {}", unpriced.size(), String.join(", ", unpriced));
        } catch (RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn(
                    "[Fluxite] could not report unpriced ores", e);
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
        if (synced != null) {
            ResourceLocation key =
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(ore);
            if (key == null) return new Info(0, 0f, 0f, 0);
            Info pushed = synced.get(key);
            return pushed != null ? pushed : new Info(0, 0f, 0f, 0);
        }
        if (featureIndex == null || builtAgainst != access) {
            precomputeAll(access);
        }
        // Still unbuilt (registries not up yet) - report the ore as generating nothing rather
        // than throwing; a later call retries once the registries land.
        if (featureIndex == null) return new Info(0, 0f, 0f, 0);
        return resolved.computeIfAbsent(ore, ore2 -> compute(ore2, featureIndex, biomeFeatures, biomeDimension));
    }

    /** Prices pushed down by the server, or null until that packet lands.
     *
     *  <p>A client cannot derive these: pricing needs the placed-feature registry, which is
     *  server-only data. Singleplayer clients happen to hold a copy, dedicated-server clients
     *  never do, and that difference is invisible until the JEI page comes up empty. */
    private static Map<ResourceLocation, Info> synced;

    /** Stores the server's pricing. Takes precedence over any local scan from then on. */
    public static void applySynced(Map<ResourceLocation, float[]> entries) {
        Map<ResourceLocation, Info> parsed = new HashMap<>();
        entries.forEach((id, v) -> parsed.put(id,
                new Info(Math.round(v[0]), v[1], v[2], Math.round(v[3]))));
        synced = Map.copyOf(parsed);
    }

    /** Where the client keeps the last price table it was sent. */
    private static final String CACHE_FILE = "ore-yields.txt";

    private static Path cachePath() {
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get()
                .resolve(FluxiteMod.MODID).resolve(CACHE_FILE);
    }

    /**
     * Writes the current table to config so the next session has it before the server says anything.
     *
     * <p>JEI builds its recipe list once, at init, and caches it. Whether the price packet has
     * landed by then is a race the client cannot win reliably - the list it built first is the one
     * it keeps. Persisting the table means the very next launch reads it immediately, with no
     * packet and no timing involved.
     *
     * <p>This is deliberately written on the CLIENT, from what the client was sent. A file written
     * by the server would sit on the server's disk where a connecting client's own config dir
     * cannot see it, which is precisely the case that was broken.
     */
    public static void saveCache() {
        Map<ResourceLocation, Info> source = synced;
        if (source == null || source.isEmpty()) return;
        try {
            Path path = cachePath();
            Files.createDirectories(path.getParent());
            StringBuilder out = new StringBuilder();
            out.append("# Fluxite ore growth table - written by the client when the server sent it.\n");
            out.append("# <block> <biomes> <tries> <clusterSize> <perTick>\n");
            for (var entry : source.entrySet()) {
                Info i = entry.getValue();
                out.append(entry.getKey()).append(' ')
                        .append(i.biomeCount()).append(' ')
                        .append(i.tries()).append(' ')
                        .append(i.clusterSize()).append(' ')
                        .append(i.perTick()).append('\n');
            }
            Files.writeString(path, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger()
                    .warn("[Fluxite] could not cache the ore price table", e);
        }
    }

    /** Loads the cached table, if there is one. Returns how many ores it restored. */
    public static int loadCache() {
        if (synced != null) return 0;
        try {
            Path path = cachePath();
            if (!Files.isRegularFile(path)) return 0;
            Map<ResourceLocation, Info> parsed = new HashMap<>();
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.strip();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                String[] parts = trimmed.split("\\s+");
                if (parts.length < 5) continue;
                try {
                    parsed.put(ResourceLocation.parse(parts[0]), new Info(
                            Integer.parseInt(parts[1]),
                            Float.parseFloat(parts[2]),
                            Float.parseFloat(parts[3]),
                            Integer.parseInt(parts[4])));
                } catch (RuntimeException ignored) {
                    // One malformed line is not worth losing the whole table over.
                }
            }
            if (parsed.isEmpty()) return 0;
            synced = Map.copyOf(parsed);
            com.mojang.logging.LogUtils.getLogger().info(
                    "[Fluxite] loaded {} cached ore prices from config", parsed.size());
            return parsed.size();
        } catch (IOException | RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger()
                    .warn("[Fluxite] could not read the cached ore price table", e);
            return 0;
        }
    }

    /** Whether the server's prices have arrived - logged at JEI registration to tell an
     *  ordering problem apart from a genuinely empty price table. */
    public static boolean hasSyncedPrices() {
        return synced != null;
    }

    /** Drops synced prices, so a new world re-prices against its own registries. */
    public static void clearSynced() {
        synced = null;
    }

    /** The whole priced table in wire form, for {@code SyncOreYieldPacket}. Server-side only. */
    public static Map<ResourceLocation, float[]> exportAll(RegistryAccess access) {
        precomputeAll(access);
        Map<ResourceLocation, float[]> out = new HashMap<>();
        if (resolved == null) return out;
        for (var entry : resolved.entrySet()) {
            ResourceLocation key =
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entry.getKey());
            if (key == null) continue;
            Info info = entry.getValue();
            out.put(key, new float[]{info.biomeCount(), info.tries(), info.clusterSize(), info.perTick()});
        }
        return out;
    }
    private static Info compute(Block ore, Map<Block, List<FeatureInfo>> featureIndex,
            Map<ResourceLocation, Set<ResourceLocation>> biomeFeatures,
            Map<ResourceLocation, Dimension> biomeDimension) {
        List<FeatureInfo> features = featureIndex.get(ore);
        if (features == null || features.isEmpty()) {
            return new Info(0, 0f, 0f, 0);
        }

// Abundance is measured per DIMENSION, not pooled across the whole world. An ore is only as
        // scarce as its easiest source, so each dimension is scored on its own and the cheapest
        // one wins - overworld (1) before nether (2) before end or anything exotic (3). Pooling
        // them, and multiplying by a flat biome count, is what made lapis and redstone price above
        // diamond: a biome count is a presence measure, not a rarity measure, and capping it at
        // eight flattened ores that were wildly different.
        Map<Dimension, double[]> perDim = new EnumMap<>(Dimension.class);
        int maxCluster = 0;
        float totalTries = 0f;
        for (FeatureInfo info : features) {
            maxCluster = Math.max(maxCluster, info.clusterSize());
            totalTries += info.tries();
        }

        for (var entry : biomeFeatures.entrySet()) {
            double blocks = 0.0;
            for (FeatureInfo info : features) {
                if (entry.getValue().contains(info.id())) blocks += info.blocks();
            }
            if (blocks <= 0.0) continue;
            Dimension dim = biomeDimension.getOrDefault(entry.getKey(), Dimension.OVERWORLD);
            double[] acc = perDim.computeIfAbsent(dim, k -> new double[2]);
            acc[0] += blocks;   // total blocks across the biomes that generate this ore
            acc[1] += 1.0;      // how many biomes that is, to average over
        }
        if (perDim.isEmpty()) return new Info(0, 0f, maxCluster, 0);

        // Cheapest dimension, i.e. the lowest weight. Ties fall back to the one that actually
        // produces the most, so an ore native to both the overworld and the nether is priced off
        // whichever is genuinely easier.
        Dimension best = null;
        float abundance = 0f;
        int biomes = 0;
        for (var entry : perDim.entrySet()) {
            double[] acc = entry.getValue();
            float avg = (float) (acc[0] / acc[1]);
            if (best == null
                    || entry.getKey().weight < best.weight
                    || (entry.getKey().weight == best.weight && avg > abundance)) {
                best = entry.getKey();
                abundance = avg;
                biomes = (int) acc[1];
            }
        }

        // A rarer ore grows slower and so costs more power per block. The dimension weight
        // divides, because an ore you can walk into the overworld for should not be priced like
        // one that only exists in the end.
        int perTick = (int) Math.max(1f, Math.round(abundance / best.weight));
        return new Info(biomes, totalTries, maxCluster, perTick);
    }

    /** Fills the supplied maps. Returns false when the worldgen registries aren't loaded
     *  yet, leaving them untouched so the caller can retry later. */
    private static boolean buildIndex(RegistryAccess access,
            Map<Block, List<FeatureInfo>> featureIndex,
            Map<ResourceLocation, Set<ResourceLocation>> biomeFeatures,
            Map<ResourceLocation, Dimension> biomeDimension) {
        var placedOpt = access.registry(Registries.PLACED_FEATURE);
        var biomeOpt = access.registry(Registries.BIOME);
        if (placedOpt.isEmpty() || biomeOpt.isEmpty()) return false;

                Registry<PlacedFeature> placedFeatures = placedOpt.get();
        for (ResourceLocation id : placedFeatures.keySet()) {
            PlacedFeature placed = placedFeatures.get(id);
            if (placed == null) continue;
            // No `instanceof` on either the feature or its configuration. Mekanism's ores are
            // entirely vanilla-legal c:ores entries, but ship their own `mekanism:ore` feature
            // whose configuration is NOT an OreConfiguration - it carries an `ore_type` and
            // serialises no `size` at all - so any type check rejects every Mekanism ore and the
            // machine calls it "generates nothing". Reading targets/size reflectively instead
            // covers vanilla, Create-style custom veins and Mekanism's own shape alike.
            var config = placed.feature().value().config();
            List<BlockState> states = targetsOf(config);
            if (states == null) continue;

            float tries = triesOf(placed);
            int size = sizeOf(config);
            for (BlockState state : states) {
                featureIndex
                        .computeIfAbsent(state.getBlock(), k -> new ArrayList<>())
                        .add(new FeatureInfo(id, size, tries, tries * size));
            }
        }

        Registry<Biome> biomes = biomeOpt.get();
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
            biomeDimension.put(id, dimensionOf(id));
        }
        return true;
    }

    /** Vanilla biome ids per dimension. Dimension is read off the biome id rather than off its
     *  effects: Biome exposes no dimension effect accessor in this mapping, and a wrong guess
     *  here only shifts an ore's cost. An unrecognised biome - a modded one, or another
     *  dimension's - falls through to OVERWORLD, the cheapest weight, so an ore is never
     *  over-charged by a biome this cannot place. */
    private static final Set<String> NETHER_BIOMES = Set.of(
            "nether_wastes", "crimson_forest", "warped_forest", "soul_sand_valley",
            "basalt_deltas");
    private static final Set<String> END_BIOMES = Set.of(
            "the_end", "end_highlands", "end_midlands", "small_end_islands", "end_barrens");

    /** The dimension a biome belongs to. */
    private static Dimension dimensionOf(ResourceLocation id) {
        if (id == null) return Dimension.OVERWORLD;
        String path = id.getPath();
        if (NETHER_BIOMES.contains(path)) return Dimension.NETHER;
        if (END_BIOMES.contains(path)) return Dimension.END;
        return Dimension.OVERWORLD;
    }

/** Cache of the reflective lookups, keyed by configuration class - resolved once per shape. */
    private static final Map<Class<?>, Field> TARGETS_CACHE = new HashMap<>();
    private static final Map<Class<?>, Field> SIZE_CACHE = new HashMap<>();
    private static final Map<Class<?>, Field> STATE_CACHE = new HashMap<>();
    /** Vein size assumed when a config exposes no `size` of its own (Mekanism derives it from
     *  its ore_type index instead). A mid-sized vein, so such an ore is priced in the same
     *  range as its neighbours rather than being rejected outright. */
    private static final int DEFAULT_CLUSTER_SIZE = 6;

    /** Resolves and caches a field per class, negative results included.
     *
     *  <p>Two reasons this is not a plain computeIfAbsent. A lookup that throws from
     *  setAccessible would escape with nothing catching it - the caller only guards the
     *  get - and that runs straight into JEI's recipe registration. And computeIfAbsent
     *  does not store null, so every configuration class with no such field - which is
     *  every non-ore feature in the pack - would redo the whole class-hierarchy scan on
     *  every single lookup. Caching the miss is what makes the scan linear. */
    private static Field cachedField(Map<Class<?>, Field> cache, Class<?> type,
            java.util.function.Function<Class<?>, Field> resolver) {
        if (cache.containsKey(type)) return cache.get(type);
        Field found = null;
        try {
            found = resolver.apply(type);
            if (found != null) found.setAccessible(true);
        } catch (RuntimeException e) {
            found = null;
        }
        cache.put(type, found);
        return found;
    }
    /** Walks the class and its superclasses - config fields are frequently inherited, and the
     *  subclass is the one that is actually instantiated. */
    private static Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // keep climbing
            }
        }
        return null;
    }

    /** The blocks this feature places, or null if this config is not shaped like an ore config. */
    private static List<BlockState> targetsOf(Object config) {
        Field f = cachedField(TARGETS_CACHE, config.getClass(), c -> {
            Field named = findField(c, "targets");
            if (named != null && List.class.isAssignableFrom(named.getType())) return named;
            for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field cand : k.getDeclaredFields()) {
                    if (List.class.isAssignableFrom(cand.getType())) return cand;
                }
            }
            return null;
        });
        if (f == null) return null;
        try {
            Object value = f.get(config);
            if (!(value instanceof List<?> list)) return null;
            List<BlockState> out = new ArrayList<>();
            for (Object entry : list) {
                if (entry == null) continue;
                Field sf = cachedField(STATE_CACHE, entry.getClass(), c -> findField(c, "state"));
                if (sf == null) continue;
                if (sf.get(entry) instanceof BlockState state) out.add(state);
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The vein size, or a default when the config has none. */
    private static int sizeOf(Object config) {
        Field f = cachedField(SIZE_CACHE, config.getClass(), c -> findField(c, "size"));
        if (f == null) return DEFAULT_CLUSTER_SIZE;
        try {
            Object value = f.get(config);
            // Vanilla holds a plain int; a mod may hold an IntProvider or a boxed number.
            if (value instanceof Number number) return number.intValue();
            if (value instanceof IntProvider provider) {
                return (provider.getMinValue() + provider.getMaxValue()) / 2;
            }
            return DEFAULT_CLUSTER_SIZE;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return DEFAULT_CLUSTER_SIZE;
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
        float count = 1f;
        boolean found = false;
        float rarity = 1f;
        for (var modifier : placed.placement()) {
            if (modifier instanceof CountPlacement c) {
                IntProvider provider = countProvider(c);
                count = provider == null ? 1f : (provider.getMinValue() + provider.getMaxValue()) / 2f;
                found = true;
            } else if (modifier instanceof net.minecraft.world.level.levelgen.placement.RarityFilter r) {
                // A rarity filter means the vein is only attempted on one chunk in `chance`.
                // Ignoring it is how ore_diamond_large - chance 9 - came out looking like a full
                // vein in every chunk, which inflated diamond above ores that are genuinely
                // rarer. Its `chance` is private, so it is read the same way as CountPlacement's.
                rarity = rarityChance(r);
            }
        }
        return found ? count / Math.max(1f, rarity) : 1f / Math.max(1f, rarity);
    }

    private static final Map<Class<?>, Field> RARITY_CACHE = new HashMap<>();

    /** A RarityFilter's `chance`, or 1 when it can't be read. */
    private static float rarityChance(Object filter) {
        Field f = cachedField(RARITY_CACHE, filter.getClass(), c -> findField(c, "chance"));
        if (f == null) return 1f;
        try {
            Object value = f.get(filter);
            return value instanceof Number number ? Math.max(1f, number.floatValue()) : 1f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 1f;
        }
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
