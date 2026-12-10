package com.zee.terminator;

import com.zee.terminator.entity.TerminatorEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server-authoritative challenge state shared by single-player and LAN. */
public final class TerminatorRuntime {
    private static boolean hunting;
    private static int startDelayTicks;
    private static int timerSeconds = 900;
    private static int timerTicks;
    private static boolean timerEnabled = true;
    private static boolean timerRunning;
    private static UUID selectedTarget;
    private static boolean challengeWon;
    private static int chunkRadius = 1;
    private static double movementMultiplier = 3.0D;

    // Ref-count forced chunks so removing one bot does not unload a chunk another bot needs.
    private static final Map<ServerLevel, Map<Long, Integer>> FORCED_CHUNKS = new HashMap<>();

    private TerminatorRuntime() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(TerminatorRuntime::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof EnderDragon) {
                win(entity.level() instanceof ServerLevel level ? level.getServer() : null,
                        "The Ender Dragon was defeated. Players win!");
            } else if (entity instanceof TerminatorEntity terminator) {
                terminator.releaseAllForcedChunks();
                if (entity.level() instanceof ServerLevel level) {
                    boolean anotherAlive = false;
                    for (ServerLevel world : level.getServer().getAllLevels()) {
                        for (Entity candidate : world.getAllEntities()) {
                            if (candidate instanceof TerminatorEntity other && other != terminator && other.isAlive()) {
                                anotherAlive = true;
                                break;
                            }
                        }
                        if (anotherAlive) break;
                    }
                    if (!anotherAlive) win(level.getServer(), "The last Terminator was defeated. Players win!");
                }
            }
        });
    }

    private static void tick(MinecraftServer server) {
        if (startDelayTicks > 0) {
            startDelayTicks--;
            if (startDelayTicks == 0) beginHunt(server);
        }
        if (hunting && timerRunning && timerEnabled) {
            timerTicks--;
            if (timerTicks <= 0) win(server, "The survival timer expired. Players win!");
        }
    }

    public static void start(MinecraftServer server, int delaySeconds) {
        challengeWon = false;
        startDelayTicks = Math.max(0, delaySeconds) * 20;
        if (startDelayTicks == 0) beginHunt(server);
        else broadcast(server, "Terminator hunt begins in " + delaySeconds + " seconds.");
    }

    private static void beginHunt(MinecraftServer server) {
        hunting = true;
        timerRunning = timerEnabled;
        timerTicks = timerSeconds * 20;
        broadcast(server, "TERMINATOR HUNT STARTED. Survive the timer, defeat the Ender Dragon, or defeat a Terminator!");
    }

    public static void stop(MinecraftServer server) {
        hunting = false;
        timerRunning = false;
        startDelayTicks = 0;
        broadcast(server, "Terminator hunt stopped.");
    }

    public static void setTimer(int seconds) {
        if (seconds <= 0) {
            timerEnabled = false;
            timerRunning = false;
        } else {
            timerEnabled = true;
            timerSeconds = seconds;
            if (hunting) {
                timerTicks = seconds * 20;
                timerRunning = true;
            }
        }
    }

    public static void setTarget(UUID playerId) { selectedTarget = playerId; }
    public static UUID getSelectedTarget() { return selectedTarget; }
    public static boolean isHunting() { return hunting && !challengeWon; }
    public static boolean isChallengeWon() { return challengeWon; }

    public static boolean isValidTarget(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && (selectedTarget == null || selectedTarget.equals(player.getUUID()));
    }

    public static void win(MinecraftServer server, String message) {
        if (challengeWon) return;
        challengeWon = true;
        hunting = false;
        timerRunning = false;
        startDelayTicks = 0;
        if (server != null) broadcast(server, message);
        if (server != null) {
            for (ServerLevel level : server.getAllLevels()) {
                for (Entity entity : level.getAllEntities()) {
                    if (entity instanceof TerminatorEntity terminator) terminator.setHuntPaused(true);
                }
            }
        }
    }

    public static void broadcast(MinecraftServer server, String message) {
        if (server != null) server.getPlayerList().broadcastSystemMessage(Component.literal("[TERMINATOR] " + message), false);
    }

    public static String timerDisplay() {
        if (!timerEnabled) return "off";
        int seconds = Math.max(0, timerTicks / 20);
        return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
    }

    public static int getTimerSeconds() { return timerSeconds; }
    public static boolean isTimerEnabled() { return timerEnabled; }
    public static int getDelaySeconds() { return (startDelayTicks + 19) / 20; }
    public static int getChunkRadius() { return chunkRadius; }
    public static void setChunkRadius(int radius) { chunkRadius = Math.max(0, Math.min(2, radius)); }
    public static double getMovementMultiplier() { return movementMultiplier; }
    public static void setMovementMultiplier(double multiplier) { movementMultiplier = Math.max(0.5D, Math.min(8.0D, multiplier)); }

    public static synchronized void acquireChunk(ServerLevel level, int x, int z) {
        long key = net.minecraft.world.level.ChunkPos.asLong(x, z);
        Map<Long, Integer> refs = FORCED_CHUNKS.computeIfAbsent(level, ignored -> new HashMap<>());
        int count = refs.getOrDefault(key, 0);
        if (count == 0) level.setChunkForced(x, z, true);
        refs.put(key, count + 1);
    }

    public static synchronized void releaseChunk(ServerLevel level, int x, int z) {
        long key = net.minecraft.world.level.ChunkPos.asLong(x, z);
        Map<Long, Integer> refs = FORCED_CHUNKS.get(level);
        if (refs == null) return;
        int count = refs.getOrDefault(key, 0);
        if (count <= 1) {
            refs.remove(key);
            level.setChunkForced(x, z, false);
        } else refs.put(key, count - 1);
        if (refs.isEmpty()) FORCED_CHUNKS.remove(level);
    }
}
