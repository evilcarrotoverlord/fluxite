package com.fluxite.event;

import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;
import com.fluxite.data.SpherePixel;
import com.fluxite.entity.FluxiteConstructEntity;
import com.fluxite.registry.ModEntityTypes;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Locale;
import java.util.UUID;

/** Once per day, between 11:00 and 13:00, each Dyson builder standing on the surface rolls for a
 *  Fluxite Construct to crash down nearby. */
@EventBusSubscriber(modid = "fluxite")
public final class ConstructMeteorSpawner {

    private static final long WINDOW_START = 5000; // 11:00
    private static final long WINDOW_END = 7000;   // 13:00
    private static final double BASE_CHANCE = 0.01;
    private static final double PER_SAIL_PIXEL = 0.0002;
    private static final double PER_FRAME_PIXEL = 0.004;
    private static final double DROP_HEIGHT = 90;
    private static final String DAY_KEY = "fluxiteMeteorDay";
    /** How many constructs have dropped for this player. */
    private static final String COUNT_KEY = "fluxiteConstructCount";

    private ConstructMeteorSpawner() {}

    /** 0 without at least one sail-filled pixel. A frame pixel counts at the frame rate only. */
    public static double chance(ServerLevel level, UUID owner) {
        DysonSphereSavedData data = DysonSphereSavedData.get(level);
        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = DysonConfig.framesPerPixel();
        int sails = 0;
        int frames = 0;
        for (SpherePixel[] face : data.grid) {
            for (SpherePixel pixel : face) {
                if (pixel == null || !owner.equals(pixel.owner)) continue;
                if (pixel.isComplete(sailsPerPixel, framesPerPixel)) frames++;
                else if (pixel.sailCount >= sailsPerPixel) sails++;
            }
        }
        if (sails + frames == 0) return 0;
        return Math.min(1.0, BASE_CHANCE + sails * PER_SAIL_PIXEL + frames * PER_FRAME_PIXEL);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) return;
        ServerLevel level = event.getServer().overworld();
        if (level.getDifficulty() == Difficulty.PEACEFUL
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        long time = level.getDayTime() % 24000;
        if (time < WINDOW_START || time >= WINDOW_END) return;
        long day = level.getDayTime() / 24000 + 1; // so that 0 means "never rolled"

        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            CompoundTag saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            if (saved.getLong(DAY_KEY) == day) continue;
            // A moment in the window that differs per player and per day.
            long rollAt = WINDOW_START + RandomSource.create(player.getUUID().hashCode() * 31L + day).nextInt(1900);
            if (time < rollAt) continue;
            double chance = chance(level, player.getUUID());
            if (chance <= 0 || !onSurface(level, player)) continue;
            BlockPos spot = landingSpot(level, player);
            if (spot == null) continue;

            saved.putLong(DAY_KEY, day);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, saved);
            boolean alreadyOne = !level.getEntitiesOfClass(FluxiteConstructEntity.class,
                    player.getBoundingBox().inflate(128)).isEmpty();
            if (!alreadyOne && level.random.nextDouble() < chance) {
                drop(level, player, spot);
            }
        }
    }

    private static boolean onSurface(ServerLevel level, ServerPlayer player) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                player.getBlockX(), player.getBlockZ());
        return player.getY() >= top - 10;
    }

    private static BlockPos landingSpot(ServerLevel level, ServerPlayer player) {
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double distance = 10 + level.random.nextDouble() * 12;
            BlockPos column = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(),
                    player.getZ() + Math.sin(angle) * distance);
            if (!level.isPositionEntityTicking(column) || !level.getWorldBorder().isWithinBounds(column)) continue;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
            BlockState ground = level.getBlockState(top.below());
            if (!ground.getFluidState().isEmpty() || ground.is(BlockTags.LEAVES)) continue;
            if (Math.abs(top.getY() - player.getY()) > 16) continue;
            if (!level.noCollision(new AABB(top.getX() + 0.2, top.getY(), top.getZ() + 0.2,
                    top.getX() + 0.8, top.getY() + 2, top.getZ() + 0.8))) continue;
            return top;
        }
        return null;
    }

    private static void drop(ServerLevel level, ServerPlayer player, BlockPos spot) {
        FluxiteConstructEntity construct = ModEntityTypes.FLUXITE_CONSTRUCT.get().create(level);
        if (construct == null) return;
        construct.moveTo(spot.getX() + 0.5, spot.getY() + DROP_HEIGHT, spot.getZ() + 0.5,
                level.random.nextFloat() * 360, 0);
        CompoundTag saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        int count = saved.getInt(COUNT_KEY);
        construct.setConstructLevel(count + 1);
        construct.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null);
        construct.startMeteor();
        if (!level.addFreshEntity(construct)) return;
        saved.putInt(COUNT_KEY, count + 1);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, saved);
        player.displayClientMessage(Component.translatable("fluxite.construct.incoming"), false);
    }

    /** Testing aids: /fluxite construct meteor, chance, level <next level>. */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("fluxite")
                .then(Commands.literal("construct")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("meteor").executes(context -> meteorCommand(context.getSource())))
                        .then(Commands.literal("chance").executes(context -> chanceCommand(context.getSource())))
                        .then(Commands.literal("level")
                                .then(Commands.argument("next", IntegerArgumentType.integer(1, 200))
                                        .executes(context -> levelCommand(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "next")))))));
    }

    private static int meteorCommand(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.serverLevel();
        BlockPos spot = level.dimension() == Level.OVERWORLD ? landingSpot(level, player) : null;
        if (spot == null) {
            source.sendFailure(Component.literal("No landing spot nearby (overworld surface only)"));
            return 0;
        }
        drop(level, player, spot);
        return 1;
    }

    private static int levelCommand(CommandSourceStack source, int next) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        CompoundTag saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        saved.putInt(COUNT_KEY, next - 1);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, saved);
        source.sendSuccess(() -> Component.literal("Your next Fluxite Construct is level " + next), false);
        return 1;
    }

    private static int chanceCommand(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        double chance = chance(player.serverLevel(), player.getUUID());
        source.sendSuccess(() -> Component.literal(
                String.format(Locale.ROOT, "Daily meteor chance: %.2f%%", chance * 100)), false);
        return 1;
    }
}
