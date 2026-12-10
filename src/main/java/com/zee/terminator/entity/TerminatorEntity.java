package com.zee.terminator.entity;

import com.zee.terminator.TerminatorRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Persistent 200-HP hunter. Navigation, circling, chunk tickets and basic obstacle mining. */
public class TerminatorEntity extends Zombie {
    private int activePursuitTicks;
    private int stunTicks;
    private int digCooldown;
    private int orbitDirection = 1;
    private int orbitChangeTicks;
    private int chunkRefreshTicks;
    private int portalBuildCooldown;
    private BlockPos builtPortalPos;
    private boolean huntPaused;
    private final Set<Long> forcedChunks = new HashSet<>();
    private ServerLevel forcedChunkLevel;
    private UUID rememberedTarget;

    public TerminatorEntity(EntityType<? extends Zombie> entityType, Level level) {
        super(entityType, level);
        if (getAttribute(Attributes.MAX_HEALTH) != null) getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0D);
        if (getAttribute(Attributes.MOVEMENT_SPEED) != null) getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.30D);
        if (getAttribute(Attributes.FOLLOW_RANGE) != null) getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(2048.0D);
        if (getAttribute(Attributes.ARMOR) != null) getAttribute(Attributes.ARMOR).setBaseValue(0.0D);
        if (getAttribute(Attributes.ATTACK_DAMAGE) != null) getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0.0D);
        setHealth(200.0F);
        setPersistenceRequired();
        setCanPickUpLoot(false);
        setSilent(false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new HuntAndOrbitGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !(level() instanceof ServerLevel serverLevel)) return;
        clearFire();
        if (!TerminatorRuntime.isHunting() || huntPaused) {
            releaseAllForcedChunks();
            return;
        }

        if (++chunkRefreshTicks >= 40) {
            chunkRefreshTicks = 0;
            refreshForcedChunks(serverLevel);
        }

        if (stunTicks > 0) {
            stunTicks--;
            setNoAi(true);
            getNavigation().stop();
            if (stunTicks == 0) {
                setNoAi(false);
                activePursuitTicks = 0;
                TerminatorRuntime.broadcast(serverLevel.getServer(), "A Terminator has cooled down and resumed pursuit.");
            }
            return;
        }

        if (!TerminatorRuntime.isHunting() || huntPaused) return;
        if (digCooldown > 0) digCooldown--;
        if (portalBuildCooldown > 0) portalBuildCooldown--;

        // The heat clock measures continuous active hunting, not just the final few blocks.
        if (getTarget() != null && getTarget().isAlive()) {
            activePursuitTicks++;
            if (activePursuitTicks >= 20 * 100) {
                stunTicks = 20 * 10;
                setNoAi(true);
                getNavigation().stop();
                TerminatorRuntime.broadcast(serverLevel.getServer(), "A Terminator overheated! It is stunned for 10 seconds.");
            }
        }
    }

    private void refreshForcedChunks(ServerLevel level) {
        if (forcedChunkLevel != null && forcedChunkLevel != level) releaseAllForcedChunks();
        forcedChunkLevel = level;
        int cx = this.chunkPosition().x;
        int cz = this.chunkPosition().z;
        int radius = TerminatorRuntime.getChunkRadius();
        Set<Long> desired = new HashSet<>();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                int chunkX = cx + x;
                int chunkZ = cz + z;
                long key = ChunkPos.asLong(chunkX, chunkZ);
                desired.add(key);
                if (!forcedChunks.contains(key)) TerminatorRuntime.acquireChunk(level, chunkX, chunkZ);
            }
        }
        for (long old : new HashSet<>(forcedChunks)) {
            if (!desired.contains(old)) TerminatorRuntime.releaseChunk(level, ChunkPos.getX(old), ChunkPos.getZ(old));
        }
        forcedChunks.clear();
        forcedChunks.addAll(desired);
    }

    public void releaseAllForcedChunks() {
        if (forcedChunkLevel == null) return;
        for (long key : new HashSet<>(forcedChunks)) {
            TerminatorRuntime.releaseChunk(forcedChunkLevel, ChunkPos.getX(key), ChunkPos.getZ(key));
        }
        forcedChunks.clear();
        forcedChunkLevel = null;
    }

    @Override
    public void remove(RemovalReason reason) {
        releaseAllForcedChunks();
        super.remove(reason);
    }

    public void setHuntPaused(boolean paused) {
        this.huntPaused = paused;
        if (paused) { getNavigation().stop(); releaseAllForcedChunks(); }
    }

    public int getStunSeconds() { return Math.max(0, (stunTicks + 19) / 20); }
    public int getHeatSeconds() { return Math.min(100, activePursuitTicks / 20); }
    public UUID getRememberedTarget() { return rememberedTarget; }

    private static final class HuntAndOrbitGoal extends Goal {
        private final TerminatorEntity mob;
        private int repathTicks;

        private HuntAndOrbitGoal(TerminatorEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return TerminatorRuntime.isHunting() && !mob.huntPaused && mob.stunTicks <= 0 && findTarget() != null;
        }

        @Override
        public boolean canContinueToUse() { return canUse(); }

        @Override
        public void start() { repathTicks = 0; }

        @Override
        public void tick() {
            ServerPlayer target = findTarget();
            if (target == null) {
                mob.setTarget(null);
                mob.getNavigation().stop();
                return;
            }
            mob.rememberedTarget = target.getUUID();
            if (target.level() != mob.level()) {
                mob.setTarget(null);
                pursueOtherDimension(target);
                return;
            }
            mob.setTarget(target);
            mob.getLookControl().setLookAt(target, 35.0F, 35.0F);
            double verticalGap = target.getY() - mob.getY();
            if (target.isFallFlying() || Math.abs(verticalGap) > 9.0D) {
                // Lightweight flight-style pursuit approximation; it does not equip/render Elytra.
                mob.setNoGravity(true);
                Vec3 direction = target.position().subtract(mob.position()).normalize();
                mob.setDeltaMovement(direction.scale(0.42D * TerminatorRuntime.getMovementMultiplier()));
                if (mob.distanceToSqr(target) < 16.0D) mob.setNoGravity(false);
                return;
            } else if (mob.isNoGravity()) {
                mob.setNoGravity(false);
            }
            double dx = target.getX() - mob.getX();
            double dz = target.getZ() - mob.getZ();
            double distanceSquared = dx * dx + dz * dz;
            double speed = TerminatorRuntime.getMovementMultiplier();

            // Long-distance waypoint pursuit: the destination is kept near the loaded area,
            // then recalculated as the bot advances and forces the next surrounding chunks.
            if (distanceSquared > 900.0D) {
                double distance = Math.sqrt(distanceSquared);
                double waypointDistance = Math.min(24.0D, distance - 8.0D);
                double wx = mob.getX() + dx / distance * waypointDistance;
                double wz = mob.getZ() + dz / distance * waypointDistance;
                if (repathTicks-- <= 0) {
                    mob.getNavigation().moveTo(wx, target.getY(), wz, speed);
                    repathTicks = 10;
                }
                if (mob.horizontalCollision) tryDigToward(target);
                return;
            }

            // Close-range orbiting keeps the entity moving around its target rather than
            // repeatedly walking straight into the player.
            if (distanceSquared > 20.0D) {
                if (repathTicks-- <= 0) {
                    if (mob.orbitChangeTicks-- <= 0) {
                        if (mob.getRandom().nextInt(4) == 0) mob.orbitDirection *= -1;
                        mob.orbitChangeTicks = 30 + mob.getRandom().nextInt(40);
                    }
                    double angle = Math.atan2(-dz, -dx) + mob.orbitDirection * 0.85D;
                    double radius = 3.2D;
                    double x = target.getX() + Math.cos(angle) * radius;
                    double z = target.getZ() + Math.sin(angle) * radius;
                    mob.getNavigation().moveTo(x, target.getY(), z, speed);
                    repathTicks = 5;
                }
            } else {
                mob.getNavigation().stop();
                if (mob.getRandom().nextInt(8) == 0) mob.getJumpControl().jump();
            }
            if (mob.horizontalCollision) tryDigToward(target);
        }

        private ServerPlayer findTarget() {
            if (!(mob.level() instanceof ServerLevel level)) return null;
            ServerPlayer best = null;
            double bestDistance = Double.MAX_VALUE;
            ServerPlayer otherDimension = null;
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                if (!TerminatorRuntime.isValidTarget(player)) continue;
                if (player.level() != mob.level()) {
                    if (otherDimension == null) otherDimension = player;
                    continue;
                }
                double distance = mob.distanceToSqr(player);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = player;
                }
            }
            return best != null ? best : otherDimension;
        }

        private void pursueOtherDimension(ServerPlayer target) {
            if (!(mob.level() instanceof ServerLevel level)) return;
            if (mob.builtPortalPos == null || mob.portalBuildCooldown <= 0) {
                BlockPos base = mob.blockPosition().below();
                if (target.level().dimension() == Level.END || level.dimension() == Level.END) {
                    mob.builtPortalPos = buildEndPortal(level, base);
                } else {
                    mob.builtPortalPos = buildNetherPortal(level, base);
                }
                mob.portalBuildCooldown = 200;
            }
            BlockPos portalCenter = mob.builtPortalPos;
            mob.getNavigation().moveTo(portalCenter.getX() + 0.5D, portalCenter.getY(),
                    portalCenter.getZ() + 0.5D, TerminatorRuntime.getMovementMultiplier());
        }

        private BlockPos buildNetherPortal(ServerLevel level, BlockPos base) {
            // Pre-supplied materials: construct a compact 2x3 portal at the bot's current location.
            int x = base.getX();
            int y = base.getY();
            int z = base.getZ();
            for (int xx = -1; xx <= 2; xx++) {
                level.setBlockAndUpdate(new BlockPos(x + xx, y, z), Blocks.OBSIDIAN.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x + xx, y + 4, z), Blocks.OBSIDIAN.defaultBlockState());
            }
            for (int yy = 1; yy <= 3; yy++) {
                level.setBlockAndUpdate(new BlockPos(x - 1, y + yy, z), Blocks.OBSIDIAN.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x + 2, y + yy, z), Blocks.OBSIDIAN.defaultBlockState());
                for (int xx = 0; xx <= 1; xx++) {
                    level.setBlockAndUpdate(new BlockPos(x + xx, y + yy, z),
                            Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, Direction.Axis.X));
                }
            }
            return new BlockPos(x, y + 1, z);
        }

        private BlockPos buildEndPortal(ServerLevel level, BlockPos base) {
            // A compact emergency End gateway approximation using pre-supplied portal blocks.
            // Vanilla destination behavior depends on the dimension and world spawn settings.
            int x = base.getX();
            int y = base.getY();
            int z = base.getZ();
            for (int xx = -1; xx <= 1; xx++) {
                for (int zz = -1; zz <= 1; zz++) {
                    level.setBlockAndUpdate(new BlockPos(x + xx, y + 1, z + zz), Blocks.END_PORTAL.defaultBlockState());
                }
            }
            return new BlockPos(x, y + 1, z);
        }

        private void tryDigToward(ServerPlayer target) {
            if (mob.digCooldown > 0 || !(mob.level() instanceof ServerLevel level)) return;
            double dx = target.getX() - mob.getX();
            double dz = target.getZ() - mob.getZ();
            double length = Math.max(0.001D, Math.sqrt(dx * dx + dz * dz));
            BlockPos base = BlockPos.containing(mob.getX() + dx / length * 1.1D, mob.getY() + 1.0D,
                    mob.getZ() + dz / length * 1.1D);
            BlockPos[] candidates = {base, base.above(), base.below()};
            for (BlockPos pos : candidates) {
                BlockState state = level.getBlockState(pos);
                float hardness = state.getDestroySpeed(level, pos);
                if (state.isAir() || hardness < 0.0F || state.getBlock() == Blocks.BEDROCK
                        || state.getBlock() == Blocks.END_PORTAL || state.getBlock() == Blocks.END_PORTAL_FRAME
                        || state.getBlock() == Blocks.NETHER_PORTAL || level.getBlockEntity(pos) != null) continue;
                // Approximation of a strong Efficiency-V diamond pick: one obstructing block
                // is cleared at a time, with a short cooldown to keep server load bounded.
                if (level.destroyBlock(pos, false, mob)) {
                    mob.digCooldown = 4;
                    return;
                }
            }
        }
    }
}
