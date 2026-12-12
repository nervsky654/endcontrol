package ru.endcontrol;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Защита №2: никто не может попасть в Энд, а игрок отскакивает от портала. */
final class TravelBlocker {
    private static final int SEARCH_RADIUS = 8;
    /** На каком расстоянии от центра портала стараемся приземлить игрока. */
    private static final double LANDING_DISTANCE = 3.5;
    /** Сколько тиков даём на то, чтобы клиент получил толчок (запас на пинг). */
    private static final int GRACE_TICKS = 10;
    private static final int MAX_FLIGHT_TICKS = 60;

    /** Кто сейчас летит после отскока. */
    private static final Map<UUID, Bounce> FLYING = new HashMap<>();

    private record Bounce(ResourceKey<Level> dimension, long startTime, Vec3 target, double portalY) {
    }

    static void onTravelToDimension(EntityTravelToDimensionEvent event) {
        Entity entity = event.getEntity();
        // Выход из Энда и перемещения внутри Энда не трогаем.
        if (!event.getDimension().equals(Level.END) || entity.level().dimension().equals(Level.END)) {
            return;
        }
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (EndState.get(level.getServer()).isEnabled()) {
            return;
        }

        event.setCanceled(true);

        // Игрок мог въехать в портал верхом или в лодке.
        for (Entity passenger : entity.getIndirectPassengers()) {
            if (passenger instanceof ServerPlayer rider) {
                rider.stopRiding();
                bounce(level, rider);
            }
        }
        if (entity instanceof ServerPlayer player) {
            bounce(level, player);
        }
    }

    /**
     * Отбрасывает игрока от портала дугой на твёрдый блок.
     * Под порталом в крепости лава, поэтому за полётом потом следит onPlayerTick.
     */
    private static void bounce(ServerLevel level, ServerPlayer player) {
        player.displayClientMessage(Component.literal("Портал в Энд отключён"), true);

        // Пока срабатывает портал, падающий игрок мог уже пролететь ниже него,
        // поэтому ищем с запасом по высоте.
        BlockPos portal = BlockPos.betweenClosedStream(player.getBoundingBox().inflate(0, 4, 0))
                .filter(pos -> level.getBlockState(pos).is(Blocks.END_PORTAL))
                .map(BlockPos::immutable)
                .findFirst()
                .orElse(null);
        if (portal == null) {
            return; // телепортацию запустил не портал - достаточно отмены
        }

        player.stopRiding();
        player.stopFallFlying();
        player.clearFire();
        player.fallDistance = 0;

        Vec3 target = findSafeSpot(level, player, portal);
        if (target == null) {
            sendToSpawn(level, player); // рядом вообще некуда встать
            return;
        }

        Vec3 from = player.position();
        Trajectory jump = Trajectory.to(target.x - from.x, target.y - from.y, target.z - from.z);
        player.setDeltaMovement(jump.vx, jump.vy, jump.vz);
        // Движением игрока управляет клиент, поэтому скорость надо отправить ему.
        player.connection.send(new ClientboundSetEntityMotionPacket(player));

        level.playSound(null, portal, SoundEvents.SLIME_BLOCK_FALL, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 0.5, from.z,
                30, 0.3, 0.3, 0.3, 0.05);

        FLYING.put(player.getUUID(),
                new Bounce(level.dimension(), level.getGameTime(), target, portal.getY()));
    }

    /** Страховка: если отскок не удался (пинг, препятствие), переносим на то же место. */
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Bounce bounce = FLYING.get(player.getUUID());
        if (bounce == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long age = level.getGameTime() - bounce.startTime();
        if (!player.isAlive() || !level.dimension().equals(bounce.dimension())
                || age < 0 || age > MAX_FLIGHT_TICKS + 20) {
            FLYING.remove(player.getUUID());
            return;
        }
        player.fallDistance = 0; // за отскок урон от падения не наносим

        boolean overPortal = BlockPos.betweenClosedStream(player.getBoundingBox().inflate(0, 4, 0))
                .anyMatch(pos -> level.getBlockState(pos).is(Blocks.END_PORTAL));
        boolean failed = player.isInLava()
                || (age > GRACE_TICKS && player.getY() < bounce.portalY() && overPortal)
                || (age >= MAX_FLIGHT_TICKS && overPortal);

        if (failed) {
            Vec3 target = bounce.target();
            player.teleportTo(target.x, target.y, target.z);
            player.setDeltaMovement(Vec3.ZERO);
            player.clearFire();
            FLYING.remove(player.getUUID());
        } else if (age >= MAX_FLIGHT_TICKS || (age > GRACE_TICKS && player.onGround() && !overPortal)) {
            FLYING.remove(player.getUUID());
        }
    }

    private static void sendToSpawn(ServerLevel level, ServerPlayer player) {
        ServerLevel overworld = level.getServer().overworld();
        BlockPos spawn = overworld.getHeightmapPos(
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, overworld.getSharedSpawnPos());
        player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                player.getYRot(), player.getXRot());
    }

    /**
     * Безопасное место для приземления со стороны, откуда пришёл игрок.
     * Предпочитаем место, до которого дуга полёта ничем не перекрыта.
     */
    private static Vec3 findSafeSpot(ServerLevel level, ServerPlayer player, BlockPos portal) {
        Vec3 center = portalCenter(level, portal);
        Vec3 away = new Vec3(player.getX() - center.x, 0, player.getZ() - center.z);
        if (away.lengthSqr() < 0.04) {
            // Игрок ровно в центре - отбрасываем назад относительно взгляда.
            Vec3 look = player.getLookAngle();
            away = new Vec3(-look.x, 0, -look.z);
        }
        if (away.lengthSqr() < 1.0E-4) {
            away = new Vec3(0, 0, 1);
        }
        Vec3 aim = center.add(away.normalize().scale(LANDING_DISTANCE));

        Vec3 bestClear = null;
        Vec3 bestAny = null;
        double clearDistance = Double.MAX_VALUE;
        double anyDistance = Double.MAX_VALUE;
        for (BlockPos ground : BlockPos.betweenClosed(
                portal.offset(-SEARCH_RADIUS, -4, -SEARCH_RADIUS),
                portal.offset(SEARCH_RADIUS, 4, SEARCH_RADIUS))) {
            BlockState state = level.getBlockState(ground);
            if (state.is(Blocks.END_PORTAL) || state.is(Blocks.END_PORTAL_FRAME)
                    || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
                    || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
                    || !state.getFluidState().isEmpty()) {
                continue;
            }
            VoxelShape shape = state.getCollisionShape(level, ground);
            if (shape.isEmpty()) {
                continue;
            }
            Vec3 spot = new Vec3(ground.getX() + 0.5,
                    ground.getY() + shape.max(Direction.Axis.Y),
                    ground.getZ() + 0.5);
            double distance = spot.distanceToSqr(aim);
            if (distance >= clearDistance) {
                continue;
            }
            AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(spot);
            boolean free = level.noCollision(player, box)
                    && !level.containsAnyLiquid(box)
                    && BlockPos.betweenClosedStream(box)
                            .noneMatch(pos -> level.getBlockState(pos).is(Blocks.END_PORTAL)
                                    || level.getBlockState(pos).is(Blocks.FIRE));
            if (!free) {
                continue;
            }
            if (distance < anyDistance) {
                bestAny = spot;
                anyDistance = distance;
            }
            if (isPathClear(level, player, spot)) {
                bestClear = spot;
                clearDistance = distance;
            }
        }
        return bestClear != null ? bestClear : bestAny;
    }

    private static boolean isPathClear(ServerLevel level, ServerPlayer player, Vec3 target) {
        Vec3 from = player.position();
        Trajectory jump = Trajectory.to(target.x - from.x, target.y - from.y, target.z - from.z);
        double[][] path = jump.path();
        // Последние тики пропускаем: там игрок уже касается пола.
        for (int i = 0; i < path.length - 2; i++) {
            Vec3 point = from.add(path[i][0], path[i][1], path[i][2]);
            AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(point).deflate(0.05);
            if (!level.noCollision(player, box)) {
                return false;
            }
        }
        return true;
    }

    /** Середина открытого портала (обычно это квадрат 3x3). */
    private static Vec3 portalCenter(ServerLevel level, BlockPos portal) {
        double x = 0;
        double z = 0;
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(portal.offset(-2, 0, -2), portal.offset(2, 0, 2))) {
            if (level.getBlockState(pos).is(Blocks.END_PORTAL)) {
                x += pos.getX() + 0.5;
                z += pos.getZ() + 0.5;
                count++;
            }
        }
        return new Vec3(x / count, portal.getY(), z / count);
    }
}
