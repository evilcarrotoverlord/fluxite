package com.fluxite.block;

import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.block.BlockEntitySync;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.PlayerNetworkData;
import com.fluxite.data.RailgunMode;
import com.fluxite.data.SpherePixel;
import com.fluxite.client.DysonSphereClientCache;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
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

    /** The sphere pixel this railgun is aimed at (resolved from owner targets). -1/-1 means none. */
    public int targetFace = -1;
    public int targetPixel = -1;
    /** Mirrored owner targets per type (for GUI). */
    public int sailTargetFace = -1, sailTargetPixel = -1;
    public int frameTargetFace = -1, frameTargetPixel = -1;
    public int laserTargetFace = -1, laserTargetPixel = -1;

    /** What this railgun launches. AUTO (the default) reads the ammunition slot, so a piped railgun
     *  does the right thing without being told; SAIL and FRAME pin the behaviour for automation
     *  that wants it fixed; LASER fires orbital laser modules into a pixel the owner owns.
     *  Cycled from the GUI's mode button (ToggleRailgunModePacket), persisted and synced with
     *  everything else. */
    public RailgunMode mode = RailgunMode.AUTO;

    /** Resolved mode: LASER is itself, SAIL/FRAME are themselves, and AUTO picks by priority:
     *  laser target -> frame target -> sail target (first ready target with matching ammo). */
    public RailgunMode effectiveMode() {
        if (mode != RailgunMode.AUTO) return mode;
        if (level instanceof ServerLevel sl && owner != null) {
            PlayerNetworkData p = DysonSphereSavedData.get(sl).playerData(owner);
            if (canAutoFire(sl, p, RailgunMode.LASER)) return RailgunMode.LASER;
            if (canAutoFire(sl, p, RailgunMode.FRAME)) return RailgunMode.FRAME;
            if (canAutoFire(sl, p, RailgunMode.SAIL)) return RailgunMode.SAIL;
            // Keep showing the highest-priority selected target even if not currently fireable.
            if (p.hasLaserTarget()) return RailgunMode.LASER;
            if (p.hasFrameTarget()) return RailgunMode.FRAME;
            if (p.hasActiveTarget()) return RailgunMode.SAIL;
        }
        // Client / fallback: infer from the mirrored target pixel.
        SpherePixel pixel = targetPixel();
        if (pixel != null) {
            int sailsPerPixel = DysonConfig.sailsPerPixel();
            int framesPerPixel = Math.max(1, DysonConfig.framesPerPixel());
            if (pixel.isComplete(sailsPerPixel, framesPerPixel)) return RailgunMode.LASER;
            if (pixel.sailCount >= sailsPerPixel && pixel.frameCount < framesPerPixel) return RailgunMode.FRAME;
        }
        return RailgunMode.SAIL;
    }

    private boolean canAutoFire(ServerLevel level, PlayerNetworkData p, RailgunMode candidate) {
        int face; int idx;
        if (candidate == RailgunMode.LASER) { face = p.laserTargetFace; idx = p.laserTargetPixel; }
        else if (candidate == RailgunMode.FRAME) { face = p.frameTargetFace; idx = p.frameTargetPixel; }
        else { face = p.targetFace; idx = p.targetPixel; }
        if (face < 0 || idx < 0) return false;
        DysonSphereSavedData data = DysonSphereSavedData.get(level);
        if (face >= 6 || idx >= data.grid[face].length) return false;
        SpherePixel pixel = data.grid[face][idx];
        if (!hasAmmoFor(candidate)) return false;
        if (candidate == RailgunMode.LASER) return canTakeLaserModule(pixel) && pixel.owner != null && pixel.owner.equals(owner);
        if (candidate == RailgunMode.FRAME) return pixel.owner != null && pixel.owner.equals(owner)
                && pixel.sailCount >= DysonConfig.sailsPerPixel() && pixel.frameCount < DysonConfig.framesPerPixel();
        return pixel.sailCount < DysonConfig.sailsPerPixel() && (pixel.owner == null || pixel.owner.equals(owner));
    }

    private boolean hasAmmoFor(RailgunMode m) {
        ItemStack ammo = itemHandler.getStackInSlot(slotFor(m));
        return !ammo.isEmpty() && ammo.is(expectedAmmo(m)) && (m == RailgunMode.LASER || storedEnergy >= costPerShot);
    }

    /** The slot index backing a mode: 0 sail, 1 frame, 2 laser. */
    public static int slotFor(RailgunMode mode) {
        return switch (mode) {
            case FRAME -> 1;
            case LASER -> 2;
            default -> 0;
        };
    }

    private SpherePixel targetPixel() {
        if (!hasTarget()) return null;
        if (level == null) return null;
        if (level.isClientSide()) {
            try { return DysonSphereClientCache.pixel(targetFace, targetPixel); }
            catch (Exception ignored) { return null; }
        }
        if (level instanceof ServerLevel sl) {
            DysonSphereSavedData data = DysonSphereSavedData.get(sl);
            if (targetFace >= 0 && targetFace < 6 && targetPixel >= 0
                    && targetPixel < data.grid[targetFace].length) {
                return data.grid[targetFace][targetPixel];
            }
        }
        return null;
    }

    /** The item this mode launches. Public so the mode-toggle handler and the GUI agree with
     *  {@link #effectiveMode()} about what counts as correct ammunition. */
    public static Item expectedAmmo(RailgunMode mode) {
        return switch (mode) {
            case LASER -> ModItems.DYSON_LASER.get();
            case FRAME -> ModItems.DYSON_FRAME.get();
            default -> ModItems.SOLAR_SAIL.get();
        };
    }

    public boolean isFrameMode() {
        return effectiveMode() == RailgunMode.FRAME;
    }

    public boolean isLaserMode() {
        return effectiveMode() == RailgunMode.LASER;
    }

    private int fireCooldown = 0;
    /** Ticks left on the current pre-shot charge; 0 when not charging. */
    private int chargeTicks = 0;

    /** Cached line-of-sight result to avoid repeated raycasts. */
    private Boolean cachedLosResult;
    private long cachedLosTick = -1L;

    // Client-only cosmetic timers, never persisted or synced via the update tag.
    public static final int FIRE_EFFECT_DURATION_TICKS = 10;

    public static final int CHARGE_TICKS = 16;
    /** Client-only: when the last shot left the barrel, for the muzzle blast. */
    public long shotEffectTime = Long.MIN_VALUE;
    public long chargeEffectEndTime = Long.MIN_VALUE;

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

    public final ItemStackHandler itemHandler = new com.fluxite.inventory.FixedSizeStackHandler(3) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot) {
                case 0 -> stack.is(ModItems.SOLAR_SAIL.get());
                case 1 -> stack.is(ModItems.DYSON_FRAME.get());
                case 2 -> stack.is(ModItems.DYSON_LASER.get());
                default -> false;
            };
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
        // Every mode launches a physical item, so a loaded railgun needs its own capacitor
        // topped up even though the ENERGY for a laser shot comes from the orbital network -
        // the item is the expensive part, the power only has to cover the railgun's own
        // capacitors charging.
        RailgunMode em = effectiveMode();
        ItemStack ammo = itemHandler.getStackInSlot(slotFor(em));
        if (storedEnergy < costPerShot || ammo.isEmpty()) return false;
        return ammo.is(expectedAmmo(em));
    }

    public void shoot() {
        if (canShoot()) {
            RailgunMode em = effectiveMode();
            storedEnergy -= costPerShot;
            itemHandler.getStackInSlot(slotFor(em)).shrink(1);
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
        if (railgun.isLaserMode()) {
            // A laser may go into any pixel that isn't someone else's. How many sails or frames
            // it already holds is irrelevant, and an unclaimed pixel is simply taken over - the
            // same way a sail claims an empty one. It does NOT require a sail-complete pixel
            // the way frame mode does.
            if (pixel.owner != null && !pixel.owner.equals(actor)) {
                return "another player owns this pixel";
            }
            if (pixel.isLaserComplete()) {
                return "this pixel already has a laser";
            }
            // Same predicate the fire path uses, so a selected target is always fillable.
            if (!canTakeLaserModule(pixel) || pixel.owner == null || !pixel.owner.equals(actor)) {
                return "laser mode needs your own fully framed pixel";
            }
        } else if (railgun.isFrameMode()) {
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
        if (!railgun.isFrameMode() && !railgun.isLaserMode() && pData.hasActiveTarget()) {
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

        if (railgun.isLaserMode()) {
            // Laser target is tracked separately again, so sail and frame work is never disturbed.
            pData.laserTargetFace = face;
            pData.laserTargetPixel = pixelIdx;
        } else if (railgun.isFrameMode()) {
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

        if (be.owner == null || !be.hasTarget() || !be.canShoot() || !be.hasLineOfSightToSun()) {
            be.chargeTicks = 0;
            return;
        }

        // Charge first, fire when it completes. The charge overlaps the shot cooldown, so the
        // rate of fire stays one shot per SHOT_INTERVAL_TICKS.
        if (be.chargeTicks == 0) {
            if (be.fireCooldown > CHARGE_TICKS) return;
            be.chargeTicks = CHARGE_TICKS;
            PacketDistributor.sendToPlayersTrackingChunk(serverLevel, new ChunkPos(pos), new RailgunChargeStartPacket(pos));
            return;
        }
        if (--be.chargeTicks > 0) return;

        DysonSphereSavedData data = DysonSphereSavedData.get(serverLevel);

        if (be.targetFace < 0 || be.targetFace >= 6
                || be.targetPixel < 0 || be.targetPixel >= data.grid[be.targetFace].length) {
            be.clearTargetAndSync();
            return;
        }
        SpherePixel pixel = data.grid[be.targetFace][be.targetPixel];
        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = DysonConfig.framesPerPixel();

        if (be.isLaserMode()) {
            // Laser modules only ever go into pixels the owner holds or can claim, same as
            // frames and sails. Sail/frame counts are irrelevant here.
            if (pixel.owner != null && !pixel.owner.equals(be.owner)) {
                PlayerNetworkData stale = data.players.get(be.owner);
                if (stale != null) stale.clearLaserTarget();
                be.clearTargetAndSync();
                return;
            }
            // One laser per pixel: once it has one, release the target exactly as the sail and
            // frame paths do when their pixel fills up, so the railgun settles back to "no
            // target" and another pixel can be picked instead of re-firing here forever.
            if (pixel.isLaserComplete()) {
                PlayerNetworkData done = data.players.get(be.owner);
                if (done != null) done.clearLaserTarget();
                be.clearTargetAndSync();
                return;
            }
            // A pixel that is not a finished frame can never take a module, so it can never
            // become a valid one either. Release the target rather than letting the shot fail:
            // the railgun has already telegraphed a charge, and failing silently left it
            // re-charging against this cell every cycle, forever, firing nothing.
            if (!canTakeLaserModule(pixel)) {
                PlayerNetworkData unfit = data.players.get(be.owner);
                if (unfit != null) unfit.clearLaserTarget();
                be.clearTargetAndSync();
                return;
            }
            if (!fireLaserShot(serverLevel, be, data, pixel)) return;
            return;
        }

        if (be.isFrameMode()) {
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
        if (be.isFrameMode()) {
            pixel.frameCount++;
        } else {
            pixel.sailCount++;
            if (pixel.owner == null) {
                pixel.owner = be.owner;
            }
        }

        PlayerNetworkData pData = data.players.computeIfAbsent(be.owner, k -> new PlayerNetworkData());
        if (!be.isFrameMode()) {
            // Frames don't add power of their own - the boost is derived live from each pixel's
            // frameCount (see DysonSphereSavedData#effectiveSails), so only sails are totalled.
            pData.totalSails++;
        }

        boolean completed = be.isFrameMode()
                ? pixel.frameCount >= framesPerPixel
                : pixel.sailCount >= sailsPerPixel;
        if (completed) {
            if (be.isFrameMode()) {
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

    /** Whether this railgun could fire a laser module right now, WITHOUT spending anything.
     *
     *  <p>Identical to the sail and frame gates: line of sight to the sun and nothing else. There
     *  is deliberately no network-energy check here. Delivering a module is construction work on
     *  the sphere - the same job as shipping a sail or a frame - so it costs the railgun's own
     *  capacitor and one item, like they do. An extra network draw here meant the focus network,
     *  charging at 400M FE/tick per focus, could drain the orbital pool faster than the sails
     *  refill it and leave laser mode permanently unable to fire. The focus network pays for
     *  FIRING A BEAM, not for installing the array that fires it.
     *
     *  <p>Also deliberately no laser-pixel or pool check: those gate the CONTROL MODULE's
     *  ground-targeted beam, and demanding a laser pixel before installing the first module made
     *  the whole thing unreachable, since with no laser pixels the pool is zero. */
    private static boolean canFireLaser(ServerLevel level, RailgunBlockEntity be,
                                        DysonSphereSavedData data) {
        // Line of sight only, NOT the orbital beam's firing window: the sun has to be high to
        // SHOOT from the ground, which is the beam's constraint, not a delivery's. Borrowing it
        // here left the gun idle until roughly 09:00 while the sail and frame guns beside it
        // worked whenever they could see the sun.
        return be.hasLineOfSightToSun();
    }

    /** Whether this pixel can still accept a laser module: the owner's own, not already full,
     *  and a FINISHED dyson frame. A module is bolted onto a completed cell, never a half-built
     *  one. Shared by the targeting rules and the fire path - when these disagreed the gun
     *  happily selected a cell the shot would then refuse. */
    public static boolean canTakeLaserModule(SpherePixel pixel) {
        if (pixel == null) return false;
        if (pixel.isLaserComplete()) return false;
        return pixel.isComplete(DysonConfig.sailsPerPixel(),
                Math.max(1, DysonConfig.framesPerPixel()));
    }
    /** Fires one orbital laser module into {@code pixel}.
     *
     *  <p>Two gates, in order, and nothing is spent or emitted until both pass:
     *  <ol>
     *   <li><b>time</b> - the sun has to be in range: the same daylight window the orbital laser
     *       uses, plus the railgun's own cached line-of-sight to the sun.</li>
     *   <li><b>network</b> - the orbital network must actually hold the energy to pay for it.</li>
     *  </ol>
     *
     *  <p>There is deliberately no "do you already have a laser pixel" or pool check here. Those
     *  gate the control module's orbital laser; applying them here too meant the first laser
     *  module could never be installed, because with no laser pixels the pool is zero.
     *
     *  <p>A pixel DOES have to be a finished frame before it accepts any module, though - the
     *  array is bolted onto a completed cell, not a half-built one.
     *
     *  <p>Like the sail and frame paths, one laser item is consumed per shot; the ENERGY behind
     *  it comes out of the orbital network, not the railgun's capacitor. Returns true when a
     *  module was fired. */
    private static boolean fireLaserShot(ServerLevel level, RailgunBlockEntity be,
                                        DysonSphereSavedData data, SpherePixel pixel) {
        // 1. sun in range - line of sight only, matching the sail and frame paths. The orbital
        // beam's own daylight window is the BEAM's constraint, not this one.
        if (!be.hasLineOfSightToSun()) {
            return false;
        }

        // No network energy gate. Delivering a module is the same job as delivering a sail or a
        // frame, and those cost only the railgun's own capacitor (see shoot()). Drawing an extra
        // network cost here meant the focus network - which charges at 400M FE/tick per focus -
        // could drain the orbital pool faster than the sails refill it, and then laser mode could
        // never pass this check at all. The FOCUS network pays for firing a beam, not for
        // installing the array that fires it.
        //
        // Never pay for a shot there is nowhere to put: the tick path already clears a complete or
        // unfit pixel's target, and this is the belt-and-braces check before anything moves.
        if (!canTakeLaserModule(pixel)) return false;

        // Same as the sail and frame paths: one laser item per shot, plus the railgun's own
        // capacitor pays its shot cost. An unclaimed pixel is taken over, like a sail would.
        be.shoot();
        if (pixel.owner == null) {
            pixel.owner = be.owner;
        }
        pixel.laserCount++;
        PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(be.getBlockPos()),
                new RailgunFireEffectPacket(be.getBlockPos()));
        be.fireCooldown = SHOT_INTERVAL_TICKS;
        be.setChanged();
        be.syncToClients();
        data.markDirty();
        data.setDirty();
        return true;
    }

    /** Mirrors the owner's single shared target onto this railgun, which is what makes a newly
     *  placed railgun pick up the pixel they're already working and makes all of their
     *  railguns clear together the moment it completes. Frame-mode rails follow the owner's
     *  FRAME target, sail-mode rails the SAIL target, so two modes never stomp each other. */
    private void followOwnerTarget(ServerLevel level) {
        PlayerNetworkData pData = DysonSphereSavedData.get(level).playerData(owner);
        RailgunMode effective = effectiveMode();
        int newFace; int newPixel;
        if (effective == RailgunMode.LASER) { newFace = pData.laserTargetFace; newPixel = pData.laserTargetPixel; }
        else if (effective == RailgunMode.FRAME) { newFace = pData.frameTargetFace; newPixel = pData.frameTargetPixel; }
        else { newFace = pData.targetFace; newPixel = pData.targetPixel; }
        boolean changed = newFace != targetFace || newPixel != targetPixel
                || sailTargetFace != pData.targetFace || sailTargetPixel != pData.targetPixel
                || frameTargetFace != pData.frameTargetFace || frameTargetPixel != pData.frameTargetPixel
                || laserTargetFace != pData.laserTargetFace || laserTargetPixel != pData.laserTargetPixel;
        targetFace = newFace; targetPixel = newPixel;
        sailTargetFace = pData.targetFace; sailTargetPixel = pData.targetPixel;
        frameTargetFace = pData.frameTargetFace; frameTargetPixel = pData.frameTargetPixel;
        laserTargetFace = pData.laserTargetFace; laserTargetPixel = pData.laserTargetPixel;
        if (changed) { setChanged(); syncToClients(); }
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
        tag.putInt("SailTargetFace", sailTargetFace);
        tag.putInt("SailTargetPixel", sailTargetPixel);
        tag.putInt("FrameTargetFace", frameTargetFace);
        tag.putInt("FrameTargetPixel", frameTargetPixel);
        tag.putInt("LaserTargetFace", laserTargetFace);
        tag.putInt("LaserTargetPixel", laserTargetPixel);
        tag.putInt("Mode", mode.ordinal());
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
        sailTargetFace = tag.contains("SailTargetFace") ? tag.getInt("SailTargetFace") : -1;
        sailTargetPixel = tag.contains("SailTargetPixel") ? tag.getInt("SailTargetPixel") : -1;
        frameTargetFace = tag.contains("FrameTargetFace") ? tag.getInt("FrameTargetFace") : -1;
        frameTargetPixel = tag.contains("FrameTargetPixel") ? tag.getInt("FrameTargetPixel") : -1;
        laserTargetFace = tag.contains("LaserTargetFace") ? tag.getInt("LaserTargetFace") : -1;
        laserTargetPixel = tag.contains("LaserTargetPixel") ? tag.getInt("LaserTargetPixel") : -1;
        // "Mode" supersedes the old boolean "FrameMode" key. The boolean is still read so a world
        // saved by an older build upgrades in place instead of resetting every railgun to AUTO.
        if (tag.contains("Mode")) {
            mode = RailgunMode.byOrdinal(tag.getInt("Mode"));
        } else {
            mode = tag.getBoolean("FrameMode") ? RailgunMode.FRAME : RailgunMode.AUTO;
        }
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
