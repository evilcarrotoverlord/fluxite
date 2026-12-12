package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Client-side skin supply for the Fluxite-totem effect. The reveal phase wears the bundled
 *  regen skin (map-ordered, instantly available); the victim's Mojang skin (pulled by UUID off-
 *  thread: sessionserver profile -> textures property -> SKIN url) appears only once the reveal
 *  finishes, for the glow phase — falling back to bundled Steve/Alex when offline or on
 *  offline-mode UUIDs. Texture registration and per-step reveal bakes happen on the client thread
 *  via the tracker tick calling {@link #pumpMainThreadWork()}.
 *
 *  Reveal bake reuses the regen calibration ordering (regena map brightness, ffffff -> first,
 *  dcdcdc -> last) at a fixed group of 12 levels per step: step s shows brightness >= 256-s*12.
 *  Entries are cached by UUID and never released (bounded by distinct players seen). */
public final class TotemSkinFetcher {

    private static final String PROFILE_URL = "https://sessionserver.mojang.com/session/minecraft/profile/";
    private static final ResourceLocation STEVE =
            ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ALEX =
            ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");
    private static final ResourceLocation REGEN_SKIN =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/regen.png");
    private static final ResourceLocation REGEN_REVEAL_ID =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "totem_regen_reveal");
    private static final ResourceLocation MAP =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/regena.png");
    private static final ResourceLocation MAP_ALT =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/entity/regena.png");

    /** Reveal group: 12 map levels per step, matching the totem effect spec. */
    public static final int REVEAL_GROUP = 12;
    /** Steps to a fully shown skin (256 / 12 rounded up). */
    public static final int REVEAL_STEPS = 22;

    /** Skin downloads run on their own daemon threads. A half-open request to Mojang must never
     *  be able to hold the JVM open once the game has been told to stop: the previous version
     *  freed the client from a JVM shutdown hook, and {@link HttpClient#close()} waits for every
     *  in-flight exchange - so quitting the game hung at "Stopping!" with nothing in the log.
     *  There is deliberately no shutdown hook here any more, and nothing GL is touched at exit:
     *  the process is already going away, so the textures do not need releasing. */
    private static final ExecutorService DOWNLOAD_EXECUTOR =
            Executors.newCachedThreadPool(runnable -> {
                Thread thread = new Thread(runnable, "fluxite-totem-skin");
                thread.setDaemon(true);
                return thread;
            });

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .executor(DOWNLOAD_EXECUTOR)
            .build();

    private static final int MAX_CACHED_SKINS = 256;

    private record SkinEntry(UUID uuid, ResourceLocation texId, boolean slimFallback) {}

    private static final Map<UUID, SkinEntry> ENTRIES = new ConcurrentHashMap<>();
    private static final Map<UUID, NativeImage> IMAGES = new ConcurrentHashMap<>();
    private static final Map<UUID, DynamicTexture> TEXTURES = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> SLIM_FLAGS = new ConcurrentHashMap<>();

    private static void evictIfNeeded() {
        if (ENTRIES.size() > MAX_CACHED_SKINS) {
            TEXTURES.values().forEach(DynamicTexture::close);
            ENTRIES.clear();
            IMAGES.clear();
            TEXTURES.clear();
            SLIM_FLAGS.clear();
        }
    }

    private static NativeImage map;
    private static boolean mapLoaded;
    private static NativeImage regenSkin;
    private static DynamicTexture regenRevealTex;
    private static boolean regenLoaded;
    private static int regenBakedStep = -1;

    private TotemSkinFetcher() {}

    /** Kicks off an async fetch for this UUID (no-op when already requested). */
    public static void request(UUID uuid) {
        evictIfNeeded();
        if (ENTRIES.containsKey(uuid)) return;
        boolean slimFallback = (uuid.hashCode() & 1) == 1;
        ResourceLocation texId = ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID,
                "totem/" + uuid.toString().replace("-", ""));
        ENTRIES.put(uuid, new SkinEntry(uuid, texId, slimFallback));
        CompletableFuture.supplyAsync(() -> downloadSkin(uuid), DOWNLOAD_EXECUTOR)
                .thenAccept(image -> {
                    if (image != null) IMAGES.put(uuid, image);
                });
    }

    /** Registers finished downloads on the client thread; called from the tracker tick. */
    public static void pumpMainThreadWork() {
        Minecraft mc = Minecraft.getInstance();
        for (var entry : ENTRIES.entrySet()) {
            UUID uuid = entry.getKey();
            if (TEXTURES.containsKey(uuid)) continue;
            NativeImage image = IMAGES.get(uuid);
            if (image == null) {
                if (!loadFallback(uuid)) continue;
                image = IMAGES.get(uuid);
                if (image == null) continue;
            }
            var tex = new DynamicTexture(image);
            mc.getTextureManager().register(entry.getValue().texId(), tex);
            TEXTURES.put(uuid, tex);
        }
    }

    /** True once the slim model (Alex arms) should be used for this UUID. */
    public static boolean isSlim(UUID uuid) {
        SkinEntry entry = ENTRIES.get(uuid);
        if (entry == null) return false;
        Boolean flag = SLIM_FLAGS.get(uuid);
        if (flag != null) return flag;
        return entry.slimFallback();
    }

    /** Map-ordered reveal of the bundled regen skin at the given step (shared across victims),
     *  or null when regen.png itself is missing. Always available — no network involved. */
    public static ResourceLocation getRegenRevealTexture(int step) {
        Minecraft mc = Minecraft.getInstance();
        if (!regenLoaded) {
            regenLoaded = true;
            regenSkin = load(REGEN_SKIN);
            ensureMap();
            if (regenSkin != null) {
                regenRevealTex = new DynamicTexture(new NativeImage(NativeImage.Format.RGBA,
                        regenSkin.getWidth(), regenSkin.getHeight(), false));
                mc.getTextureManager().register(REGEN_REVEAL_ID, regenRevealTex);
            }
        }
        if (regenSkin == null || regenRevealTex == null) return null;
        if (step != regenBakedStep) {
            bakeReveal(regenSkin, regenRevealTex, step);
            regenBakedStep = step;
        }
        return REGEN_REVEAL_ID;
    }

    /** Full player skin for the glow phase (Mojang fetch when it landed, else bundled
     *  Steve/Alex loaded synchronously), or null when even the fallback is unreadable. */
    public static ResourceLocation getGlowTexture(UUID uuid) {
        SkinEntry entry = ENTRIES.get(uuid);
        if (entry == null) return null;
        if (TEXTURES.containsKey(uuid)) return entry.texId();
        if (IMAGES.get(uuid) == null && !loadFallback(uuid)) return null;
        NativeImage image = IMAGES.get(uuid);
        if (image == null) return null;
        var tex = new DynamicTexture(image);
        Minecraft.getInstance().getTextureManager().register(entry.texId(), tex);
        TEXTURES.put(uuid, tex);
        return entry.texId();
    }

    private static void bakeReveal(NativeImage skin, DynamicTexture holder, int step) {
        ensureMap();
        NativeImage out = holder.getPixels();
        int w = skin.getWidth(), h = skin.getHeight();
        int threshold = 256 - step * REVEAL_GROUP;
        boolean mapsMatch = map != null && map.getWidth() == w && map.getHeight() == h;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int brightness;
                if (map == null) {
                    brightness = 255;
                } else if (mapsMatch) {
                    brightness = luminance(map.getPixelRGBA(x, y));
                } else {
                    brightness = luminance(map.getPixelRGBA(x * map.getWidth() / w, y * map.getHeight() / h));
                }
                out.setPixelRGBA(x, y, brightness >= threshold ? skin.getPixelRGBA(x, y) : 0);
            }
        }
        holder.upload();
    }

    private static NativeImage downloadSkin(UUID uuid) {
        try {
            String profile = get(PROFILE_URL + uuid.toString().replace("-", ""));
            JsonObject root = JsonParser.parseString(profile).getAsJsonObject();
            String texturesValue = null;
            for (var element : root.getAsJsonArray("properties")) {
                JsonObject prop = element.getAsJsonObject();
                if ("textures".equals(prop.get("name").getAsString())) {
                    texturesValue = prop.get("value").getAsString();
                }
            }
            if (texturesValue == null) return null;
            JsonObject textures = JsonParser.parseString(
                    new String(Base64.getDecoder().decode(texturesValue), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("textures");
            JsonObject skin = textures.getAsJsonObject("SKIN");
            if (skin == null) return null;
            String url = skin.get("url").getAsString().replace("http://", "https://");
            boolean slim = skin.has("metadata")
                    && "slim".equals(skin.getAsJsonObject("metadata").get("model").getAsString());
            SLIM_FLAGS.put(uuid, slim);
            byte[] png = getBytes(url);
            try (var in = new ByteArrayInputStream(png)) {
                return normalize(NativeImage.read(in));
            }
        } catch (Exception e) {
            return null; // offline / offline-mode UUID / rate-limited -> Steve/Alex fallback
        }
    }

    /** Modern skins are 64x64; legacy 64x32 layouts get their top half copied into a 64x64
     *  canvas (missing jacket layers stay transparent). Anything else is rejected. */
    private static NativeImage normalize(NativeImage image) {
        if (image.getWidth() == 64 && image.getHeight() == 64) return image;
        if (image.getWidth() == 64 && image.getHeight() == 32) {
            NativeImage out = new NativeImage(NativeImage.Format.RGBA, 64, 64, false);
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 64; x++) {
                    out.setPixelRGBA(x, y, image.getPixelRGBA(x, y));
                }
            }
            image.close();
            return out;
        }
        image.close();
        return null;
    }

    private static boolean loadFallback(UUID uuid) {
        SkinEntry entry = ENTRIES.get(uuid);
        if (entry == null) return false;
        ResourceLocation id = entry.slimFallback() ? ALEX : STEVE;
        try (InputStream in = Minecraft.getInstance().getResourceManager()
                .getResource(id).orElseThrow().open()) {
            NativeImage image = normalize(NativeImage.read(in));
            if (image != null) IMAGES.put(uuid, image);
            return image != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static void ensureMap() {
        if (mapLoaded) return;
        mapLoaded = true;
        map = load(MAP);
        if (map == null) map = load(MAP_ALT);
    }

    private static NativeImage load(ResourceLocation id) {
        try (var in = Minecraft.getInstance().getResourceManager().getResource(id).orElseThrow().open()) {
            return NativeImage.read(in);
        } catch (Exception e) {
            return null;
        }
    }

    private static int luminance(int rgba) {
        return (((rgba >> 16) & 0xFF) + ((rgba >> 8) & 0xFF) + (rgba & 0xFF)) / 3;
    }

    private static String get(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10)).GET().build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
        return response.body();
    }

    private static byte[] getBytes(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10)).GET().build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
        return response.body();
    }
}
