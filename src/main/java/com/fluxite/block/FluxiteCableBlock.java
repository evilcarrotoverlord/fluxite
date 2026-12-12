package com.fluxite.block;

import com.fluxite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Locale;

/** Cables carry FE between machines and other cables. A strut arm automatically extends toward any
 *  neighbour that can exchange energy (another cable, or a block exposing a block-side energy
 *  capability), so the cable auto-connects to power machines. Wrench-click a strut (ability_core,
 *  or a Mekanism configurator) to cycle its mode: NEUTRAL passively joins the network (and both
 *  absorbs from and supplies any adjacent machine), INPUT (red, "PULL") pulls its energy in through
 *  that face, OUTPUT (blue, "PUSH") pushes the network's energy out, NONE (dark, "OFF") cuts the
 *  face - it can never connect to anything and the WHOLE segment bone is hidden. The action bar
 *  reports which part was clicked and its new mode. The hitbox is dynamic: a clean 4x4x4 hub plus
 *  only the struts that actually have something to connect to (cut-off arms are skipped). Each of
 *  the hub's six faces maps to the segment in that direction, so a hidden/off segment can still be
 *  re-configured by wrench-clicking its side of the hub. */
public class FluxiteCableBlock extends Block implements EntityBlock {

    /** Central core: a clean 4x4x4 cube (block 6..10). Each of its six faces maps to the segment
     *  in that direction, so clicking a hub side configures that direction even while its arm is
     *  hidden (NONE/off or nothing to connect to) - the hub is always there and clickable. */
    static final VoxelShape HUB_SHAPE = Block.box(6, 6, 6, 10, 10, 10);

    /** Small tolerance so clicks that land exactly on a part's outer face or corner — where
     *  the raycast hit point sits on the boundary of its box — still register. Without this the
     *  strict AABB containment test drops those boundary hits, making the sides of a strut
     *  (and the hub faces) unclickable. */
    private static final double HIT_EPSILON = 1.0E-3D;

    /** One per face, matching cable.geo.json's hitbox cubes (the Blockbench "hitboxes" group the
     *  user placed around the arms, hidden at render): north [-1.5,6,-8] 3x3.5x6, southh [-1.5,6.5,2]
     *  3x3x6, easth [-8,6.5,-1.5] 6x3x3, westh [2,6.5,-1.5] 6x3x3, toph [-1.5,10,-1.5] 3x6x3,
     *  bottomh [-1.5,0,-1.5] 3x6x3 - so each offshoot's click zone is exactly the model strut.
     *  GeckoLib mirrors model X, so a cube centred x=-1.5..1.5 maps to block 6.5..9.5, an east strut
     *  (authored -8..-2) to block 10..16, and Z shifts +8. Each hitbox bone also holds a thin 4x4x0.1
     *  "plate" on the hub face it belongs to (the hub's per-side click zone); faceForHit resolves the
     *  hub side with the raycast hit side, which matches those plates. */
    static final EnumMap<Direction, VoxelShape> ARM_SHAPES = new EnumMap<>(Direction.class);

    static {
        ARM_SHAPES.put(Direction.DOWN, Block.box(6.5, 0, 6.5, 9.5, 6, 9.5));
        ARM_SHAPES.put(Direction.UP, Block.box(6.5, 10, 6.5, 9.5, 16, 9.5));
        ARM_SHAPES.put(Direction.NORTH, Block.box(6.5, 6, 0, 9.5, 9.5, 6));
        ARM_SHAPES.put(Direction.SOUTH, Block.box(6.5, 6.5, 10, 9.5, 9.5, 16));
        ARM_SHAPES.put(Direction.EAST, Block.box(10, 6.5, 6.5, 16, 9.5, 9.5));
        ARM_SHAPES.put(Direction.WEST, Block.box(0, 6.5, 6.5, 6, 9.5, 9.5));
    }

    public FluxiteCableBlock(Properties properties) {
        super(properties);
    }

    /** True when the neighbour in the given direction can exchange energy with this cable: either
     *  another cable, or a block exposing a block-side energy capability on the facing side. */
    public static boolean canConnect(Level level, BlockPos pos, Direction direction) {
        if (level == null) return false;
        BlockPos neighborPos = pos.relative(direction);
        var neighbor = level.getBlockEntity(neighborPos);
        if (neighbor instanceof FluxiteCableBlockEntity) return true;
        return level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, direction.getOpposite()) != null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(level, pos);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(level, pos);
    }

    /** Hub plus the arms that currently have a connectable neighbour. */
    private VoxelShape shapeFor(BlockGetter level, BlockPos pos) {
        if (level instanceof Level world && world.getBlockEntity(pos) instanceof FluxiteCableBlockEntity cable) {
            return cable.getShape();
        }
        return HUB_SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluxiteCableBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.FLUXITE_CABLE.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<FluxiteCableBlockEntity>) FluxiteCableBlockEntity::serverTick;
    }

    /** Wrench-clicking with the ability_core (or a Mekanism configurator) cycles the clicked
     *  face's mode: NEUTRAL → INPUT (pull) → OUTPUT (push) → NONE (cut) → NEUTRAL; sneaking
     *  reverses it. The action bar then reports the clicked part and its new mode, e.g. "SOUTH: PULL"
     *  or "NORTH: OFF". */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
        if (isConfigurator(stack) && level.getBlockEntity(pos) instanceof FluxiteCableBlockEntity cable) {
            Direction face = faceForHit(level, pos, hitResult.getLocation(), hitResult.getDirection());
            if (face != null) {
                if (!level.isClientSide()) {
                    boolean reverse = player.isShiftKeyDown();
                    cable.cycleFace(face, reverse);
                    // The debug function lives on the wrench now: report which part was clicked and
                    // its new mode in the action bar, e.g. "SOUTH: PULL".
                    Component part = Component.literal(face.getName().toUpperCase(Locale.ROOT))
                            .withStyle(ChatFormatting.AQUA);
                    Component mode = Component.literal(modeLabel(cable.getFace(face)))
                            .withStyle(modeColor(cable.getFace(face)));
                    player.displayClientMessage(
                            Component.literal("").append(part).append(Component.literal(": ")).append(mode),
                            true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide());
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** PULL (INPUT, red), PUSH (OUTPUT, blue), NEUTRAL (grey), OFF (NONE, dark grey). */
    private static String modeLabel(CableFaceMode mode) {
        return switch (mode) {
            case INPUT -> "PULL";
            case OUTPUT -> "PUSH";
            case NEUTRAL -> "NEUTRAL";
            case NONE -> "OFF";
        };
    }

    private static ChatFormatting modeColor(CableFaceMode mode) {
        return switch (mode) {
            case INPUT -> ChatFormatting.RED;
            case OUTPUT -> ChatFormatting.BLUE;
            case NEUTRAL -> ChatFormatting.GRAY;
            case NONE -> ChatFormatting.DARK_GRAY;
        };
    }

    /** Maps a click onto which face should be configured using ONLY the part that was actually
     *  clicked - there is no whole-block fallback. Clicking any side of a strut configures that
     *  strut's own outward direction; clicking the central hub configures whatever hub face the
     *  raycast actually hit (each face of the 4x4x4 core is that direction's segment zone, matching
     *  the per-side plates in cable.geo.json). The hitbox is the same per-part shape the player
     *  sees: each part of the model has its own voxel, so "I clicked the south part" is exactly
     *  what happens - never a guess from which side of the full block the ray came. */
    public static Direction faceForHit(Level level, BlockPos pos, Vec3 hitLocation, Direction hitSide) {
        FluxiteCableBlockEntity cable = level.getBlockEntity(pos) instanceof FluxiteCableBlockEntity c ? c : null;
        double x = hitLocation.x - pos.getX();
        double y = hitLocation.y - pos.getY();
        double z = hitLocation.z - pos.getZ();
        for (Direction direction : Direction.values()) {
            if (cable != null && cable.getFace(direction) == CableFaceMode.NONE) continue; // arm hidden entirely
            if (!canConnect(level, pos, direction)) continue;
            if (ARM_SHAPES.get(direction).bounds().inflate(HIT_EPSILON).contains(x, y, z)) {
                return direction;
            }
        }
        if (!HUB_SHAPE.bounds().inflate(HIT_EPSILON).contains(x, y, z)) return null;
        // On the central hub: the face the raycast hit IS the segment zone for that direction
        // (each of the hub's six faces maps to its own segment, like the plates in the model),
        // so clicking a hub side always configures that direction - never a nearest-half guess.
        return hitSide;
    }

    /** The Fluxite Core, or anything from other mods whose registry id contains "configurator"
     *  (soft compat with Mekanism's Configurator - no required dependency). */
    private boolean isConfigurator(ItemStack stack) {
        if (stack.is(com.fluxite.registry.ModItems.ABILITY_CORE.get())) return true;
        ResourceLocation id = stack.getItem().builtInRegistryHolder().key().location();
        return id.getPath().contains("configurator");
    }

    /** When a neighbour changes, refresh the hitbox and let clients re-render (arms may appear or
     *  vanish). Interaction/pick shapes are cached per game-tick by the block entity. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof FluxiteCableBlockEntity cable) {
            cable.invalidateShape();
            cable.syncToClients();
        }
    }
}