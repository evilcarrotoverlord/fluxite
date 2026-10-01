package com.fluxite.command;

import com.fluxite.FluxiteMod;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.DysonSphereSavedData;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Debug entry points into the Dyson sphere. */
@EventBusSubscriber(modid = FluxiteMod.MODID)
public final class FluxiteCommands {

    private static final String PLAYER_ARG = "player";
    private static final String R_ARG = "r";
    private static final String G_ARG = "g";
    private static final String B_ARG = "b";
    private static final String FACE_ARG = "face";
    private static final String X_ARG = "x";
    private static final String Y_ARG = "y";
    private static final String SAILS_ARG = "sails";
    private static final String SIZE_ARG = "multiplier";

    private FluxiteCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        int faceRes = DysonConfig.gridSize();
        int maxSails = DysonConfig.sailsPerPixel();
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("fluxite")
                .then(Commands.literal("solar")
                        .then(Commands.literal("color")
                                .then(Commands.argument(PLAYER_ARG, EntityArgument.player())
                                        .then(Commands.argument(R_ARG, IntegerArgumentType.integer(0, 255))
                                                .then(Commands.argument(G_ARG, IntegerArgumentType.integer(0, 255))
                                                        .then(Commands.argument(B_ARG, IntegerArgumentType.integer(0, 255))
                                                                .executes(FluxiteCommands::setColor))))))
                        .then(Commands.literal("set")
                                .then(Commands.argument(FACE_ARG, IntegerArgumentType.integer(0, 5))
                                        .then(Commands.argument(X_ARG, IntegerArgumentType.integer(0, faceRes - 1))
                                                .then(Commands.argument(Y_ARG, IntegerArgumentType.integer(0, faceRes - 1))
                                                        .then(Commands.argument(PLAYER_ARG, EntityArgument.player())
                                                                .then(Commands.argument(SAILS_ARG,
                                                                                IntegerArgumentType.integer(0, maxSails))
                                                                        .executes(FluxiteCommands::setPixel)))))))
                        .then(Commands.literal("frames")
                                .then(Commands.argument(FACE_ARG, IntegerArgumentType.integer(0, 5))
                                        .then(Commands.argument(X_ARG, IntegerArgumentType.integer(0, faceRes - 1))
                                                .then(Commands.argument(Y_ARG, IntegerArgumentType.integer(0, faceRes - 1))
                                                        .then(Commands.argument(PLAYER_ARG, EntityArgument.player())
                                                                .then(Commands.argument(SAILS_ARG,
                                                                                IntegerArgumentType.integer(0, DysonConfig.framesPerPixel()))
                                                                        .executes(FluxiteCommands::setPixelFrames)))))))
                        .then(Commands.literal("sunsize")
                                .then(Commands.argument(SIZE_ARG,
                                                FloatArgumentType.floatArg(DysonSphereSavedData.MIN_SUN_SIZE_MULTIPLIER,
                                                        DysonSphereSavedData.MAX_SUN_SIZE_MULTIPLIER))
                                        .executes(FluxiteCommands::setSunSize)))
                        .then(Commands.literal("movescomplete")
                                .executes(FluxiteCommands::completeAllMoves))
                        .then(Commands.literal("clear")
                                .then(Commands.argument(PLAYER_ARG, EntityArgument.player())
                                        .executes(FluxiteCommands::clearSolar)))));
    }

    /** Sets the colour that player's sphere pixels are painted in. */
    private static int setColor(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = EntityArgument.getPlayer(context, PLAYER_ARG);

        int r = IntegerArgumentType.getInteger(context, R_ARG);
        int g = IntegerArgumentType.getInteger(context, G_ARG);
        int b = IntegerArgumentType.getInteger(context, B_ARG);
        int rgb = (r << 16) | (g << 8) | b;

        DysonSphereSavedData data = DysonSphereSavedData.get(source.getServer().overworld());
        data.setPlayerColor(target.getUUID(), rgb);

        source.sendSuccess(() -> Component.literal("Set " + target.getName().getString()
                + "'s Dyson sphere colour to " + describe(rgb) + "."), true);
        return 1;
    }

    /** Drops sails into one sphere pixel, crediting that player. */
    private static int setPixel(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = EntityArgument.getPlayer(context, PLAYER_ARG);

        int face = IntegerArgumentType.getInteger(context, FACE_ARG);
        int x = IntegerArgumentType.getInteger(context, X_ARG);
        int y = IntegerArgumentType.getInteger(context, Y_ARG);
        int sails = IntegerArgumentType.getInteger(context, SAILS_ARG);
        // Same index the GUI's cube sends for the (col, row) it prints: row * gridSize + col.
        int index = y * DysonConfig.gridSize() + x;
        DysonSphereSavedData data = DysonSphereSavedData.get(source.getServer().overworld());
        data.setPixelSails(face, index, target.getUUID(), sails);

        boolean complete = sails >= DysonConfig.sailsPerPixel();
        source.sendSuccess(() -> Component.literal("Set face " + face + " pixel (" + x + "," + y + ") to "
                + sails + " / " + DysonConfig.sailsPerPixel() + " sails for " + target.getName().getString()
                + (complete ? " - the pixel is fully built and now shows on the sun." : ".")), true);
        return 1;
    }

    /** Drops dysonframes into one sphere pixel (prep for the future frame machine). */
    private static int setPixelFrames(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = EntityArgument.getPlayer(context, PLAYER_ARG);

        int face = IntegerArgumentType.getInteger(context, FACE_ARG);
        int x = IntegerArgumentType.getInteger(context, X_ARG);
        int y = IntegerArgumentType.getInteger(context, Y_ARG);
        int frames = IntegerArgumentType.getInteger(context, SAILS_ARG);
        int index = y * DysonConfig.gridSize() + x;
        DysonSphereSavedData data = DysonSphereSavedData.get(source.getServer().overworld());
        data.setPixelSails(face, index, target.getUUID(), DysonConfig.sailsPerPixel());
        data.setPixelFrames(face, index, target.getUUID(), frames);

        source.sendSuccess(() -> Component.literal("Set face " + face + " pixel (" + x + "," + y + ") to "
                + frames + " / " + DysonConfig.framesPerPixel() + " dysonframes for " + target.getName().getString()
                + " (sail was filled to full so the cell completes) - frames boost this pixel's power by "
                + (100 * frames / DysonConfig.framesPerPixel()) + "%."), true);
        return 1;
    }

    private static String describe(int rgb) {
        return ((rgb >> 16) & 0xFF) + "," + ((rgb >> 8) & 0xFF) + "," + (rgb & 0xFF);
    }

    private static int setSunSize(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        float multiplier = FloatArgumentType.getFloat(context, SIZE_ARG);

        DysonSphereSavedData data = DysonSphereSavedData.get(source.getServer().overworld());
        data.setSunSizeMultiplier(multiplier);

        source.sendSuccess(() -> Component.literal("Dyson sphere sun size set to x"
                + multiplier + " (1.0 = vanilla-sized sun)."), true);
        return 1;
    }

    /** Fills every in-progress sail move's destination and deletes all its sources. */
    private static int completeAllMoves(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        DysonSphereSavedData data = DysonSphereSavedData.get(source.getServer().overworld());
        int completed = data.completeAllMoves();

        source.sendSuccess(() -> Component.literal("Completed " + completed
                + " in-flight sail move(s) - destinations filled, sources deleted."), true);
        return completed;
    }

    /** Wipes a player's sails, frames and ownership off every pixel of the sun. */
    private static int clearSolar(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = EntityArgument.getPlayer(context, PLAYER_ARG);

        DysonSphereSavedData data = DysonSphereSavedData.get(source.getServer().overworld());
        int cleared = data.clearPlayer(target.getUUID());

        source.sendSuccess(() -> Component.literal("Cleared " + cleared + " pixel(s) for "
                + target.getName().getString() + " - sails and frames removed from the sun."), true);
        return cleared;
    }
}