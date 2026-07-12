package com.maxim.exploration.event;

import com.maxim.exploration.block.ExplorerFrameBlock;
import com.maxim.exploration.block.ExplorerPortalBlock;
import com.maxim.exploration.portal.ExplorerTeleporter;
import com.maxim.exploration.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Обрабатывает:
 * 1. Правый клик огнивом внутри рамки -> ищет валидный прямоугольник ExplorerFrameBlock
 *    и заполняет внутренность блоками портала.
 * 2. Общий тик сервера -> уменьшает кулдауны телепортации.
 */
public class PortalActivationHandler {

    private static final int MIN_WIDTH = 2;
    private static final int MAX_WIDTH = 21;
    private static final int MIN_HEIGHT = 3;
    private static final int MAX_HEIGHT = 21;

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        if (level.isClientSide) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.FLINT_AND_STEEL)) return;

        BlockPos clicked = event.getPos();
        BlockPos insidePos = clicked.relative(event.getFace());

        if (!level.getBlockState(insidePos).isAir()) return;

        boolean activated = tryActivatePortal((ServerLevel) level, insidePos);
        if (activated) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        ExplorerTeleporter.tickPortalExitCheck(event.getServer());
    }

    /**
     * Пытается найти прямоугольную рамку из ExplorerFrameBlock вокруг insidePos
     * (по оси X или Z) и, если находит, заполняет внутренность блоками портала.
     */
    private boolean tryActivatePortal(ServerLevel level, BlockPos insidePos) {
        return tryAxis(level, insidePos, Direction.Axis.X) || tryAxis(level, insidePos, Direction.Axis.Z);
    }

    private boolean tryAxis(ServerLevel level, BlockPos insidePos, Direction.Axis axis) {
        Direction widthDir = axis == Direction.Axis.X ? Direction.EAST : Direction.NORTH;

        // Найти левую границу проёма (идём влево, пока воздух)
        BlockPos left = insidePos;
        int guard = 0;
        while (isAirColumnCandidate(level, left.relative(widthDir.getOpposite())) && guard < MAX_WIDTH) {
            left = left.relative(widthDir.getOpposite());
            guard++;
        }

        // Ширина проёма (воздух вправо от left)
        int width = 0;
        BlockPos cursor = left;
        while (isAirColumnCandidate(level, cursor) && width < MAX_WIDTH) {
            cursor = cursor.relative(widthDir);
            width++;
        }
        if (width < MIN_WIDTH || width > MAX_WIDTH) return false;

        // Найти низ проёма
        BlockPos bottom = left;
        guard = 0;
        while (level.getBlockState(bottom.below()).isAir() && guard < MAX_HEIGHT) {
            bottom = bottom.below();
            guard++;
        }

        // Высота проёма
        int height = 0;
        BlockPos vCursor = bottom;
        while (level.getBlockState(vCursor).isAir() && height < MAX_HEIGHT) {
            vCursor = vCursor.above();
            height++;
        }
        if (height < MIN_HEIGHT || height > MAX_HEIGHT) return false;

        // Проверяем, что весь прямоугольник bottom..bottom+width,height обведён рамкой
        if (!isFrameComplete(level, bottom, width, height, widthDir)) return false;

        // Заполняем внутренность портальными блоками
        BlockState portalState = ModBlocks.EXPLORER_PORTAL.get().defaultBlockState()
                .setValue(ExplorerPortalBlock.AXIS,
                        axis == Direction.Axis.X ? ExplorerPortalBlock.Axis.X : ExplorerPortalBlock.Axis.Z);

        for (int w = 0; w < width; w++) {
            for (int h = 0; h < height; h++) {
                BlockPos p = bottom.relative(widthDir, w).above(h);
                level.setBlock(p, portalState, 3);
            }
        }
        return true;
    }

    private boolean isAirColumnCandidate(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir();
    }

    private boolean isFrameComplete(ServerLevel level, BlockPos bottomLeft, int width, int height, Direction widthDir) {
        var frameBlock = ModBlocks.EXPLORER_FRAME.get();

        for (int w = -1; w <= width; w++) {
            for (int h = -1; h <= height; h++) {
                boolean onWEdge = (w == -1 || w == width);
                boolean onHEdge = (h == -1 || h == height);
                if (!onWEdge && !onHEdge) continue; // внутренность проёма — не проверяем
                if (onWEdge && onHEdge) continue; // угол — как в ванильном портале, не требуется
                BlockPos p = bottomLeft.relative(widthDir, w).above(h);
                if (!level.getBlockState(p).is(frameBlock)) {
                    return false;
                }
            }
        }
        return true;
    }
}
