package com.zee.terminator.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.zee.terminator.TerminatorRuntime;
import com.zee.terminator.entity.ModEntityTypes;
import com.zee.terminator.entity.TerminatorEntity;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ChunkPos;

public final class TerminatorCommands {
    private TerminatorCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                CommandBuildContext registryAccess,
                                Commands.CommandSelection environment) {
        dispatcher.register(Commands.literal("terminator")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("spawn")
                        .executes(context -> spawn(context, 1))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 32))
                                .executes(context -> spawn(context, IntegerArgumentType.getInteger(context, "count")))))
                .then(Commands.literal("start")
                        .executes(context -> start(context, 0))
                        .then(Commands.argument("delaySeconds", IntegerArgumentType.integer(0, 86400))
                                .executes(context -> start(context, IntegerArgumentType.getInteger(context, "delaySeconds")))))
                .then(Commands.literal("stop").executes(TerminatorCommands::stop))
                .then(Commands.literal("target")
                        .then(Commands.literal("all").executes(context -> setTargetAll(context)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> setTargetPlayer(context))))
                .then(Commands.literal("timer")
                        .then(Commands.literal("off").executes(context -> setTimer(context, 0)))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 86400))
                                .executes(context -> setTimer(context, IntegerArgumentType.getInteger(context, "seconds")))))
                .then(Commands.literal("respawn")
                        .executes(context -> spawn(context, 1))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 32))
                                .executes(context -> spawn(context, IntegerArgumentType.getInteger(context, "count")))))
                .then(Commands.literal("speed")
                        .then(Commands.argument("multiplier", DoubleArgumentType.doubleArg(0.5D, 8.0D))
                                .executes(context -> setSpeed(context, DoubleArgumentType.getDouble(context, "multiplier")))))
                .then(Commands.literal("chunks")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 2))
                                .executes(context -> setChunks(context, IntegerArgumentType.getInteger(context, "radius")))))
                .then(Commands.literal("radar").executes(TerminatorCommands::radar))
                .then(Commands.literal("remove").executes(TerminatorCommands::removeAll))
                .then(Commands.literal("status").executes(TerminatorCommands::status)));
    }

    private static int spawn(CommandContext<CommandSourceStack> context, int amount) throws Exception {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        Vec3 origin = source.getPosition();
        int spawned = 0;
        for (int i = 0; i < amount; i++) {
            TerminatorEntity entity = ModEntityTypes.TERMINATOR.create(level);
            if (entity == null) continue;
            double angle = Math.PI * 2.0D * i / Math.max(1, amount);
            double offset = 2.0D + i * 0.5D;
            entity.moveTo(origin.x + Math.cos(angle) * offset, origin.y, origin.z + Math.sin(angle) * offset,
                    source.getRotation().y, 0.0F);
            if (level.addFreshEntity(entity)) spawned++;
        }
        int result = spawned;
        source.sendSuccess(() -> Component.literal("Spawned " + result + " Terminator(s). Start the hunt with /terminator start."), true);
        return spawned;
    }

    private static int start(CommandContext<CommandSourceStack> context, int delay) {
        TerminatorRuntime.start(context.getSource().getServer(), delay);
        context.getSource().sendSuccess(() -> Component.literal("Hunt scheduled. Delay: " + delay + " seconds."), true);
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> context) {
        TerminatorRuntime.stop(context.getSource().getServer());
        return 1;
    }

    private static int setTargetAll(CommandContext<CommandSourceStack> context) {
        TerminatorRuntime.setTarget(null);
        context.getSource().sendSuccess(() -> Component.literal("Target mode: every player."), true);
        return 1;
    }

    private static int setTargetPlayer(CommandContext<CommandSourceStack> context) throws Exception {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        TerminatorRuntime.setTarget(player.getUUID());
        context.getSource().sendSuccess(() -> Component.literal("Target mode: " + player.getGameProfile().getName()), true);
        return 1;
    }

    private static int setTimer(CommandContext<CommandSourceStack> context, int seconds) {
        TerminatorRuntime.setTimer(seconds);
        context.getSource().sendSuccess(() -> Component.literal(seconds == 0 ? "Survival timer disabled." : "Survival timer set to " + seconds + " seconds."), true);
        return 1;
    }

    private static int removeAll(CommandContext<CommandSourceStack> context) {
        int removed = 0;
        for (ServerLevel level : context.getSource().getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof TerminatorEntity) {
                    entity.discard();
                    removed++;
                }
            }
        }
        int result = removed;
        context.getSource().sendSuccess(() -> Component.literal("Removed " + result + " loaded Terminator(s)."), true);
        return removed;
    }


    private static int setSpeed(CommandContext<CommandSourceStack> context, double multiplier) {
        TerminatorRuntime.setMovementMultiplier(multiplier);
        context.getSource().sendSuccess(() -> Component.literal("Terminator movement multiplier set to " + multiplier + "x."), true);
        return 1;
    }

    private static int setChunks(CommandContext<CommandSourceStack> context, int radius) {
        TerminatorRuntime.setChunkRadius(radius);
        context.getSource().sendSuccess(() -> Component.literal("Chunk loading radius set to " + radius + " chunks. Existing bots update within 2 seconds."), true);
        return 1;
    }

    private static int radar(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Radar must be used by a player."));
            return 0;
        }
        TerminatorEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (Entity entity : source.getLevel().getAllEntities()) {
            if (entity instanceof TerminatorEntity bot) {
                double distance = player.distanceToSqr(bot);
                if (distance < best) { best = distance; nearest = bot; }
            }
        }
        if (nearest == null) {
            source.sendFailure(Component.literal("No loaded Terminator found in this dimension."));
            return 0;
        }
        double distance = Math.sqrt(best);
        double dx = nearest.getX() - player.getX();
        double dz = nearest.getZ() - player.getZ();
        double bearing = (Math.toDegrees(Math.atan2(-dx, dz)) + 360.0D) % 360.0D;
        String direction = bearing < 22.5 || bearing >= 337.5 ? "North"
                : bearing < 67.5 ? "North-West" : bearing < 112.5 ? "West"
                : bearing < 157.5 ? "South-West" : bearing < 202.5 ? "South"
                : bearing < 247.5 ? "South-East" : bearing < 292.5 ? "East" : "North-East";
        final TerminatorEntity found = nearest;
        int meters = (int) Math.round(distance);
        int heat = found.getHeatSeconds();
        int stun = found.getStunSeconds();
        source.sendSuccess(() -> Component.literal("[RADAR] Terminator: " + meters + " blocks, " + direction
                + " | XYZ: " + found.blockPosition().toShortString()
                + " | Heat: " + heat + "/100s | Stun: " + stun + "s"), false);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        int count = 0;
        for (ServerLevel level : context.getSource().getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) if (entity instanceof TerminatorEntity) count++;
        }
        int result = count;
        context.getSource().sendSuccess(() -> Component.literal("Loaded bots: " + result
                + " | Hunting: " + TerminatorRuntime.isHunting()
                + " | Speed: " + TerminatorRuntime.getMovementMultiplier() + "x"
                + " | Chunk radius: " + TerminatorRuntime.getChunkRadius()
                + " | Timer: " + TerminatorRuntime.timerDisplay()
                + " | Target: " + (TerminatorRuntime.getSelectedTarget() == null ? "all players" : "specific player")), false);
        return count;
    }
}
