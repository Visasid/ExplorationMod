package com.maxim.exploration.portal;

import com.maxim.exploration.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * Тушит (превращает в воздух) все связанные блоки портала, начиная с заданной
 * позиции — обходом в ширину по всем блокам ExplorerPortalBlock, соприкасающимся
 * гранями. Используется при разрушении рамки или самого блока портала, как в
 * ванильном портале в Нижний мир.
 */
public final class PortalExtinguisher {

    private static final int MAX_BLOCKS = 512;

    private PortalExtinguisher() {}

    public static void extinguish(Level level, BlockPos start) {
        if (!level.getBlockState(start).is(ModBlocks.EXPLORER_PORTAL.get())) {
            return;
        }

        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start.immutable());
        visited.add(start.immutable());

        int processed = 0;
        while (!queue.isEmpty() && processed < MAX_BLOCKS) {
            BlockPos pos = queue.poll();
            processed++;

            BlockState state = level.getBlockState(pos);
            if (!state.is(ModBlocks.EXPLORER_PORTAL.get())) {
                continue;
            }

            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);

            for (Direction dir : Direction.values()) {
                BlockPos neighbor = pos.relative(dir);
                if (visited.add(neighbor) && level.getBlockState(neighbor).is(ModBlocks.EXPLORER_PORTAL.get())) {
                    queue.add(neighbor);
                }
            }
        }
    }

    /** Тушит портал во всех соседних клетках вокруг pos (используется при разрушении рамки). */
    public static void extinguishNeighboring(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.relative(dir);
            if (level.getBlockState(neighbor).is(ModBlocks.EXPLORER_PORTAL.get())) {
                extinguish(level, neighbor);
            }
        }
    }
}
