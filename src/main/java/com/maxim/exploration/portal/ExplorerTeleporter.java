package com.maxim.exploration.portal;

import com.maxim.exploration.block.ExplorerPortalBlock;
import com.maxim.exploration.registry.ModBlocks;
import com.maxim.exploration.registry.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Отвечает за:
 * 1. Защиту от повторного срабатывания портала — так же, как в ванильном Нижнем мире:
 *    после телепортации сущность помечается как "внутри портала" и повторно не
 *    телепортируется, пока физически не покинет блок портала.
 * 2. Небольшой льготный период (GRACE_TICKS) после подтверждённого выхода — страховка
 *    от случая, когда инерция движения тут же заносит сущность обратно в портал.
 * 3. Поиск/постройку портала на другой стороне (без сканирования всей округи —
 *    портал всегда строится по тем же x,z, что и точка входа, т.к. coordinate_scale = 1.0).
 * 4. Приземление рядом с порталом (не внутри) + обнуление скорости, чтобы инерция
 *    не протащила игрока обратно в портал по прибытии.
 */
public class ExplorerTeleporter {

    /** Сущности, которые прямо сейчас стоят внутри портала и ждут выхода из него. */
    private static final Set<UUID> IN_PORTAL = new HashSet<>();

    /** Льготный период (в тиках) после подтверждённого выхода, прежде чем портал снова может сработать. */
    private static final int GRACE_TICKS = 10;
    private static final Map<UUID, Integer> EXIT_GRACE = new HashMap<>();

    public static void onEntityTouchPortal(Level level, BlockPos pos, Entity entity) {
        if (!(level instanceof ServerLevel serverLevel)) return;

        if (EXIT_GRACE.getOrDefault(entity.getUUID(), 0) > 0) {
            return; // недавно вышли — не даём тут же засосать обратно
        }

        // Если сущность уже отмечена как "внутри портала" — ничего не делаем,
        // ждём, пока tickPortalExitCheck() не снимет флаг после физического выхода.
        if (!IN_PORTAL.add(entity.getUUID())) {
            return;
        }

        ServerLevel targetLevel = resolveTargetLevel(serverLevel);
        if (targetLevel == null) return;

        PortalSpot spot = findOrCreatePortal(targetLevel, pos);

        double x = spot.landingPos().getX() + 0.5;
        double y = spot.landingPos().getY();
        double z = spot.landingPos().getZ() + 0.5;

        EnumSet<RelativeMovement> none = EnumSet.noneOf(RelativeMovement.class);

        // Обнуляем скорость ДО телепортации — иначе инерция (например, игрок шёл
        // вперёд прямо в портал) тут же пронесёт его в портал на новой стороне,
        // и получится бесконечный пинг-понг.
        entity.setDeltaMovement(0.0, 0.0, 0.0);

        if (entity instanceof ServerPlayer player) {
            player.teleportTo(targetLevel, x, y, z, none, entity.getYRot(), entity.getXRot());
            player.setDeltaMovement(0.0, 0.0, 0.0);
            player.hurtMarked = true;
        } else {
            entity.teleportTo(targetLevel, x, y, z, none, entity.getYRot(), entity.getXRot());
            entity.setDeltaMovement(0.0, 0.0, 0.0);
        }
    }

    /**
     * Вызывается каждый серверный тик. Проверяет всех сущностей, отмеченных как
     * "внутри портала", и снимает флаг + запускает льготный период, если они физически
     * больше не стоят на блоке портала.
     */
    public static void tickPortalExitCheck(MinecraftServer server) {
        if (!IN_PORTAL.isEmpty()) {
            IN_PORTAL.removeIf(uuid -> {
                Entity entity = findEntity(server, uuid);
                if (entity == null || entity.isRemoved()) {
                    return true;
                }
                boolean stillInPortal = isStandingInPortal(entity);
                if (!stillInPortal) {
                    EXIT_GRACE.put(uuid, GRACE_TICKS);
                }
                return !stillInPortal;
            });
        }

        if (!EXIT_GRACE.isEmpty()) {
            EXIT_GRACE.replaceAll((uuid, ticks) -> ticks - 1);
            EXIT_GRACE.values().removeIf(ticks -> ticks <= 0);
        }
    }

    private static boolean isStandingInPortal(Entity entity) {
        Level level = entity.level();
        BlockPos feet = entity.blockPosition();
        if (level.getBlockState(feet).is(ModBlocks.EXPLORER_PORTAL.get())) return true;
        // Проверяем также блок на уровне "головы", т.к. портал занимает несколько
        // блоков по высоте, а сущность могла зацепить его верхней частью хитбокса.
        BlockPos head = feet.above();
        return level.getBlockState(head).is(ModBlocks.EXPLORER_PORTAL.get());
    }

    private static Entity findEntity(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity != null) return entity;
        }
        return null;
    }

    private static ServerLevel resolveTargetLevel(ServerLevel current) {
        if (current.dimension().equals(ModDimensions.EXPLORATION_LEVEL_KEY)) {
            return current.getServer().overworld();
        }
        return current.getServer().getLevel(ModDimensions.EXPLORATION_LEVEL_KEY);
    }

    private record PortalSpot(BlockPos landingPos) {}

    /**
     * Портал на другой стороне всегда строится по тем же (x,z), что и точка входа.
     * Вместо сканирования радиуса в 128 блоков проверяем только эту колонку
     * по вертикали (±16 от поверхности), и если портала нет — строим новый.
     */
    private static PortalSpot findOrCreatePortal(ServerLevel targetLevel, BlockPos sourcePos) {
        // Форсируем полную генерацию чанка (включая рельеф/декорации) ПЕРЕД тем, как
        // спрашивать высоту поверхности — иначе для ещё не сгенерированных чанков
        // heightmap возвращает мусор (обычно около дна мира/бедрока).
        targetLevel.getChunk(sourcePos.getX() >> 4, sourcePos.getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);

        int surfaceY = targetLevel.getHeight(Heightmap.Types.MOTION_BLOCKING, sourcePos.getX(), sourcePos.getZ());
        if (surfaceY <= targetLevel.getMinBuildHeight() + 4) {
            // Подозрительно низко (похоже на бедрок) — подстраховка на случай, если
            // heightmap всё же не успел посчитаться корректно.
            surfaceY = targetLevel.getSeaLevel();
        }
        int searchTop = Math.min(surfaceY + 16, targetLevel.getMaxBuildHeight() - 1);
        int searchBottom = Math.max(surfaceY - 16, targetLevel.getMinBuildHeight());

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(sourcePos.getX(), searchBottom, sourcePos.getZ());
        for (int y = searchBottom; y <= searchTop; y++) {
            cursor.setY(y);
            BlockState state = targetLevel.getBlockState(cursor);
            if (state.is(ModBlocks.EXPLORER_PORTAL.get())) {
                return new PortalSpot(landingSpotFor(targetLevel, cursor.immutable(), state));
            }
        }

        return buildNewPortal(targetLevel, sourcePos, surfaceY);
    }

    /**
     * Строит рамку 2(ширина)x3(высота) на поверхности целевого измерения и возвращает
     * безопасную точку приземления РЯДОМ с проёмом (не внутри портальных блоков).
     */
    private static PortalSpot buildNewPortal(ServerLevel targetLevel, BlockPos sourcePos, int surfaceY) {
        BlockPos base = new BlockPos(sourcePos.getX(), Math.min(surfaceY, targetLevel.getMaxBuildHeight() - 10), sourcePos.getZ());

        BlockState frameState = ModBlocks.EXPLORER_FRAME.get().defaultBlockState();
        BlockState portalStateX = ModBlocks.EXPLORER_PORTAL.get().defaultBlockState()
                .setValue(ExplorerPortalBlock.AXIS, ExplorerPortalBlock.Axis.X);

        int width = 2;
        int height = 3;

        for (int dx = -1; dx <= width; dx++) {
            for (int dy = -1; dy <= height; dy++) {
                BlockPos p = base.offset(dx, dy, 0);
                boolean isFrame = dx == -1 || dx == width || dy == -1 || dy == height;
                targetLevel.setBlock(p, isFrame ? frameState : portalStateX, 3);
            }
        }

        BlockPos landing = base.offset(0, 0, -1);
        ensureSolidFloor(targetLevel, landing);
        return new PortalSpot(landing);
    }

    /** Для уже существующего портала — определяем ось и ставим сущность сбоку от проёма. */
    private static BlockPos landingSpotFor(ServerLevel targetLevel, BlockPos portalBlockPos, BlockState state) {
        ExplorerPortalBlock.Axis axis = state.getValue(ExplorerPortalBlock.AXIS);
        BlockPos landing = axis == ExplorerPortalBlock.Axis.X
                ? portalBlockPos.offset(0, 0, -1)
                : portalBlockPos.offset(-1, 0, 0);
        ensureSolidFloor(targetLevel, landing);
        return landing;
    }

    /** Подстраховка: если под точкой приземления пусто, кладём платформу. */
    private static void ensureSolidFloor(ServerLevel targetLevel, BlockPos landing) {
        BlockPos below = landing.below();
        if (targetLevel.getBlockState(below).isAir()) {
            targetLevel.setBlock(below, ModBlocks.EXPLORER_FRAME.get().defaultBlockState(), 3);
        }
    }
}
