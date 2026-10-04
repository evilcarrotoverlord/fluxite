package com.fluxite.block;

import com.fluxite.block.BlockEntitySync;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.PlayerNetworkData;
import com.fluxite.data.SpherePixel;
import com.fluxite.network.RailgunChargeStartPacket;
import com.fluxite.network.RailgunFireEffectPacket;
import com.fluxite.util.SunPosition;
import com.fluxite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;

public class RailgunBlockEntity extends BlockEntity implements GeoBlockEntity, IEnergyStorage {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** Ticks between automatic shots while a target is set, the railgun is charged
     *  and loaded, and it has line of sight to the sun. */
    public static final int SHOT_INTERVAL_TICKS = 20;

    public int storedEnergy = 0;
    public final int capacity = 40_000;
    public final int costPerShot = 2_000;

    /** Owner, bound once: at placement (RailgunBlock#setPlacedBy), or - if the railgun was not
     *  placed by a player (e.g. a dispenser) - to the first player who opens its menu
     *  (RailgunBlock#useWithoutItem). Only they may select a target (enforced in
     *  ServerPayloadHandler). A railgun never shoots without an owner (see tick). */
    public UUID owner = null;

    /** The sphere pixel this railgun is aimed at (set from the GUI's cube widget via
     *  ShootSailPacket). -1/-1 means no target selected yet. */
    public int targetFace = -1;
    public int targetPixel = -1;

    /** False (default) fires solar sails to fill an unbuilt pixel; true fires dyson_frame items
     *  into the owner's own sail-COMPLETE pixels to fill their frameCount. Toggled from the GUI's
     *  mode button (ToggleRailgunModePacket), persisted and synced with everything else. In frame
     *  mode targeting is restricted to pixels the owner owns that are full of sails. */
    public boolean frameMode = false;

    private int fireCooldown = 0;

    /** Cached line-of-sight result to avoid repeated raycasts. */
    private Boolean cachedLosResult;
    private long cachedLosTick = -1L;

    // Client-only cosmetic timers, never persisted or synced via the update tag.
    public static final int FIRE_EFFECT_DURATION_TICKS = 10;

    public static final int CHARGE_TICKS = 10;
    public long chargeEffectEndTime = Long.MIN_VALUE;
    public long lastChargeParticleSpawnTime = Long.MIN_VALUE;

    // Client-only radiator heat, bumped per shot and decaying over time
    // (see the renderer) so it never touches NBT or the update tag.
    public static final float FIN_HEAT_PER_SHOT = 0.05F;
    public static final float FIN_HEAT_DECAY_PER_SECOND = 0.02F;
    public float finHeat = 0.0F;
    public float lastHeatDecayTick = Float.NaN;

    // Client-only aim state, read and written by RailgunModel each frame so the head eases
    // toward the sun instead of snapping there (or back to rest at dawn/dusk). Never synced.
    public float aimYaw = 0.0F;
    public float aimPitch = 0.0F;
    public long lastAimUpdateTick = Long.MIN_VALUE;

    public final ItemStackHandler itemHandler = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            // Mode-gated: frame mode only accepts dyson_frames, sail mode only solar_sails, so
            // hoppers/pipes (which honour isItemValid) can only feed the right ammunition and the
            // GUI slot refuses the wrong kind outright.
            return frameMode
                    ? stack.getItem() == ModItems.DYSON_FRAME.get()
                    : stack.getItem() == ModItems.SOLAR_SAIL.get();
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    public RailgunBlockEntity(BlockPos pos, BlockState blockState) {
        super(com.fluxite.registry.ModBlockEntities.RAILGUN_BE.get(), pos, blockState);
    }

    public boolean canShoot() {
        ItemStack ammo = itemHandler.getStackInSlot(0);
        if (storedEnergy < costPerShot || ammo.isEmpty()) return false;
        return frameMode
                ? ammo.getItem() == ModItems.DYSON_FRAME.get()
                : ammo.getItem() == ModItems.SOLAR_SAIL.get();
    }

    public void shoot() {
        if (canShoot()) {
            storedEnergy -= costPerShot;
            itemHandler.getStackInSlot(0).shrink(1);
            setChanged();
        }
    }

    /** railgun.geo.json head pivot Y, Blockbench units -> blocks. The LOS ray starts here and the
     *  beam renderer clamps to the same point, so a shot ray and the visuals leave the muzzle
     *  from the same spot. */
    public static final double HEAD_PIVOT_Y = 21.5D / 16D;

    /** How far the fired beam reaches, matching the client beam visual
     *  (drawn by SunBeamRenderHandler's sky pass). */
    private static final double SHOT_BEAM_RANGE = 500.0D;
    /** Entities whose centreline comes within this distance of the beam axis are hit. */
    private static final double SHOT_HIT_RADIUS = 1.0D;
    /** Damage dealt to every entity caught in a shot. */
    private static final float SHOT_DAMAGE = 100.0F;

    /** This machine only works in the overworld - it aims and fires at the real sun, which only
     *  exists there. Everywhere else the GUI shows "Invalid location" and nothing charges/fires. */
    public boolean isValidLocation() {
        return level != null && level.dimension() == Level.OVERWORLD;
    }

    /** A skylight dimension, the sun actually above the horizon, and a clear ray from the
     *  muzzle to the sun at vanilla's 100-block draw distance. Uses the same SunPosition math
     *  the client aims the head bone with, so firing and tracking can't agree on different
     *  places. Mirrored once per tick on the server (tick()) and per frame on the client
     *  (RailgunModel#setCustomAnimations). */
    public boolean hasLineOfSightToSun() {
        if (!isValidLocation()) return false;
        long tick = level.getGameTime();
        if (tick == cachedLosTick && cachedLosResult != null) {
            return cachedLosResult;
        }

        Vector3f sunDir = SunPosition.direction(level.getTimeOfDay(1.0F));
        if (sunDir.y <= 0.0F) {
            cachedLosResult = false;
            cachedLosTick = tick;
            return false;
        }
        Vec3 start = new Vec3(
                worldPosition.getX() + 0.5D,
                worldPosition.getY() + HEAD_PIVOT_Y,
                worldPosition.getZ() + 0.5D);
        Vec3 end = start.add(
                sunDir.x * SunPosition.SUN_DISTANCE,
                sunDir.y * SunPosition.SUN_DISTANCE,
                sunDir.z * SunPosition.SUN_DISTANCE);
        boolean result = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS;
        cachedLosResult = result;
        cachedLosTick = tick;
        return result;
    }

    /** Invalidate cached LOS when neighbor blocks change. */
    public void invalidateLosCache() {
        cachedLosResult = null;
        cachedLosTick = -1L;
    }

    /** Sweeps every living entity along the fired beam (same ray start and direction the visuals
     *  use) and deals SHOT_DAMAGE to each whose bounding-box centre comes within SHOT_HIT_RADIUS
     *  of the beam axis. Runs once per real shot, on the server only. */
    private static void damageEntitiesInBeam(ServerLevel level, BlockPos pos, Vector3f sunDir) {
        if (sunDir.y <= 0.0F) return;
        Vec3 direction = new Vec3(sunDir.x, sunDir.y, sunDir.z);
        Vec3 start = new Vec3(pos.getX() + 0.5D, pos.getY() + HEAD_PIVOT_Y, pos.getZ() + 0.5D);
        Vec3 end = start.add(direction.scale(SHOT_BEAM_RANGE));
        AABB swept = new AABB(start, end).inflate(SHOT_HIT_RADIUS);
        List<Entity> targets = level.getEntities((Entity) null, swept,
                e -> e instanceof LivingEntity && e.isAlive());
        for (Entity target : targets) {
            Vec3 centre = target.getBoundingBox().getCenter();
            if (distanceToSegmentSq(start, end, centre) <= SHOT_HIT_RADIUS * SHOT_HIT_RADIUS) {
                target.hurt(level.damageSources().generic(), SHOT_DAMAGE);
            }
        }
    }

    private static double distanceToSegmentSq(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 ab = b.subtract(a);
        double lengthSq = ab.lengthSqr();
        if (lengthSq < 1.0E-9) return p.distanceToSqr(a);
        double t = Math.max(0.0D, Math.min(1.0D, p.subtract(a).dot(ab) / lengthSq));
        return p.distanceToSqr(a.add(ab.scale(t)));
    }

    public boolean hasTarget() {
        return targetFace >= 0 && targetPixel >= 0;
    }

    /** Aims this railgun at a sphere pixel on behalf of {@code actor}, applying the exact rules
     *  the GUI's pixel click uses: "one unfinished pixel per player until it's completed", frame
     *  mode restricted to the actor's own sail-complete pixels, and pixels someone else is
     *  actively building are refused. Shared by {@code ServerPayloadHandler.handleShootSail} and
     *  the CC:Tweaked peripheral so the two can never disagree.
     *  Returns null on success, or the reason it was rejected. */
    public static String tryTargetPixel(ServerLevel level, RailgunBlockEntity railgun, UUID actor,
                                        int face, int pixelIdx) {
        if (face < 0 || face >= 6) return "face must be 1-6";
        DysonSphereSavedData data = DysonSphereSavedData.get(level);
        if (pixelIdx < 0 || pixelIdx >= data.grid[face].length) return "pixel index out of range";
        if (data.isPixelLockedByMove(face, pixelIdx)) return "pixel is being moved";
        SpherePixel pixel = data.grid[face][pixelIdx];
        if (railgun.frameMode) {
            if (pixel.owner == null || !pixel.owner.equals(actor)
                    || pixel.sailCount < DysonConfig.sailsPerPixel()
                    || pixel.frameCount >= DysonConfig.framesPerPixel()) {
                return "frame mode needs your own sail-complete pixel with frame room";
            }
        } else if (pixel.sailCount >= DysonConfig.sailsPerPixel()) {
            return "pixel is already full";
        }

        PlayerNetworkData pData = data.playerData(actor);
        // Sail mode keeps the strict "one unfinished pixel at a time" rule: a leftover target
        // that's still filling can't be redirected. Frame mode skips the lock entirely, so a
        // stale sail target can't block picking a frame target - any valid frame pixel wins.
        if (!railgun.frameMode && pData.hasActiveTarget()) {
            SpherePixel current = data.grid[pData.targetFace][pData.targetPixel];
            boolean finished = current.sailCount >= DysonConfig.sailsPerPixel();
            if (finished) {
                pData.clearTarget();
            } else if (pData.targetFace != face || pData.targetPixel != pixelIdx) {
                return "you already have an unfinished pixel targeted";
            }
        }

        if (pixel.owner != null && !pixel.owner.equals(actor) && pixel.sailCount > 0) {
            return "another player is building this pixel";
        }

        if (railgun.frameMode) {
            // Frame target is tracked separately from the sail target, so sail railguns
            // finishing their own pixel can never wipe a frame selection (and vice versa).
            pData.frameTargetFace = face;
            pData.frameTargetPixel = pixelIdx;
        } else {
            pData.targetFace = face;
            pData.targetPixel = pixelIdx;
            if (pixel.owner == null) {
                pixel.owner = actor;
            }
        }

        railgun.targetFace = face;
        railgun.targetPixel = pixelIdx;
        railgun.setChanged();
        railgun.syncToClients();

        data.markDirty();
        data.setDirty();
        return null;
    }

    /** Fires one sail per SHOT_INTERVAL_TICKS into the pixel this railgun is aimed at, while it
     *  is charged, loaded and has line of sight to the sun. The target isn't per-railgun: it
     *  mirrors the owner's single shared target (see followOwnerTarget). */
    public static void tick(Level level, BlockPos pos, BlockState state, RailgunBlockEntity be) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) return;

        if (be.fireCooldown > 0) {
            be.fireCooldown--;
        }

        if (be.owner != null) {
            be.followOwnerTarget(serverLevel);
        }

        if (be.owner == null || !be.hasTarget() || be.fireCooldown > 0) return;
        if (!be.canShoot() || !be.hasLineOfSightToSun()) return;

        // Telegraph the shot while every fire condition still holds; best-effort only.
        if (be.fireCooldown == 0) {
            PacketDistributor.sendToPlayersTrackingChunk(serverLevel, new ChunkPos(pos), new RailgunChargeStartPacket(pos));
        }

        DysonSphereSavedData data = DysonSphereSavedData.get(serverLevel);
        if (be.targetFace < 0 || be.targetFace >= 6
                || be.targetPixel < 0 || be.targetPixel >= data.grid[be.targetFace].length) {
            be.clearTargetAndSync();
            return;
        }
        SpherePixel pixel = data.grid[be.targetFace][be.targetPixel];
        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = DysonConfig.framesPerPixel();

        if (be.frameMode) {
            // Frame launching only ever targets the owner's own sail-COMPLETE pixels that still
            // have room for more frames. Anything else means the target is no longer valid.
            boolean valid = pixel.owner != null
                    && pixel.owner.equals(be.owner)
                    && pixel.sailCount >= sailsPerPixel
                    && pixel.frameCount < framesPerPixel;
            if (!valid) {
                // No longer a valid frame target - clear only the FRAME target so sail
                // railguns can keep working their own pixel undisturbed.
                PlayerNetworkData stalePData = data.players.get(be.owner);
                if (stalePData != null) {
                    stalePData.clearFrameTarget();
                }
                be.clearTargetAndSync();
                return;
            }
        } else if (pixel.sailCount >= sailsPerPixel) {
            // Another of the owner's railguns finished this pixel a tick ago - clear the
            // shared target so every one of their railguns settles back to "no target".
            PlayerNetworkData stalePData = data.players.get(be.owner);
            if (stalePData != null) {
                stalePData.clearTarget();
            }
            be.clearTargetAndSync();
            return;
        }

        be.shoot();
        damageEntitiesInBeam(serverLevel, pos, SunPosition.direction(serverLevel.getTimeOfDay(1.0F)));
        PacketDistributor.sendToPlayersTrackingChunk(serverLevel, new ChunkPos(pos), new RailgunFireEffectPacket(pos));
        if (be.frameMode) {
            pixel.frameCount++;
        } else {
            pixel.sailCount++;
            if (pixel.owner == null) {
                pixel.owner = be.owner;
            }
        }

        PlayerNetworkData pData = data.players.computeIfAbsent(be.owner, k -> new PlayerNetworkData());
        if (!be.frameMode) {
            // Frames don't add power of their own - the boost is derived live from each pixel's
            // frameCount (see DysonSphereSavedData#effectiveSails), so only sails are totalled.
            pData.totalSails++;
        }

        boolean completed = be.frameMode
                ? pixel.frameCount >= framesPerPixel
                : pixel.sailCount >= sailsPerPixel;
        if (completed) {
            if (be.frameMode) {
                pData.clearFrameTarget();
            } else {
                pData.clearTarget();
            }
            be.targetFace = -1;
            be.targetPixel = -1;
        }

        be.fireCooldown = SHOT_INTERVAL_TICKS;
        be.setChanged();
        be.syncToClients();
        data.markDirty();
        data.setDirty();
    }

    /** Mirrors the owner's single shared target onto this railgun, which is what makes a newly
     *  placed railgun pick up the pixel they're already working and makes all of their
     *  railguns clear together the moment it completes. Frame-mode rails follow the owner's
     *  FRAME target, sail-mode rails the SAIL target, so two modes never stomp each other. */
    private void followOwnerTarget(ServerLevel level) {
        PlayerNetworkData pData = DysonSphereSavedData.get(level).players.get(owner);
        int newFace = -1;
        int newPixel = -1;
        if (pData != null) {
            newFace = frameMode ? pData.frameTargetFace : pData.targetFace;
            newPixel = frameMode ? pData.frameTargetPixel : pData.targetPixel;
        }
        if (newFace != targetFace || newPixel != targetPixel) {
            targetFace = newFace;
            targetPixel = newPixel;
            setChanged();
            syncToClients();
        }
    }

    private void clearTargetAndSync() {
        targetFace = -1;
        targetPixel = -1;
        setChanged();
        syncToClients();
    }

    /** Pushes this block entity's data (energy, sail, target) to tracking clients
     *  right now, instead of waiting for the next natural chunk/BE sync. */
    public void syncToClients() {
        BlockEntitySync.syncToClients(this);
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        int energyReceived = Math.min(capacity - storedEnergy, maxReceive);
        if (!simulate) {
            storedEnergy += energyReceived;
            setChanged();
        }
        return energyReceived;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0; // cannot extract from railgun
    }

    @Override
    public int getEnergyStored() {
        return storedEnergy;
    }

    @Override
    public int getMaxEnergyStored() {
        return capacity;
    }

    @Override
    public boolean canExtract() {
        return false;
    }

    @Override
    public boolean canReceive() {
        return true;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("StoredEnergy", storedEnergy);
        tag.put("Inventory", itemHandler.serializeNBT(registries));
        tag.putInt("TargetFace", targetFace);
        tag.putInt("TargetPixel", targetPixel);
        tag.putBoolean("FrameMode", frameMode);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        storedEnergy = tag.getInt("StoredEnergy");
        if (tag.contains("Inventory")) {
            itemHandler.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
        targetFace = tag.contains("TargetFace") ? tag.getInt("TargetFace") : -1;
        targetPixel = tag.contains("TargetPixel") ? tag.getInt("TargetPixel") : -1;
        frameMode = tag.getBoolean("FrameMode");
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
    }

    // ─── Client sync (without this, the GUI's energy bar/status/target never
    // update live for the player looking at them - they'd only refresh on reload) ──

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        loadAdditional(tag, registries);
    }
}
