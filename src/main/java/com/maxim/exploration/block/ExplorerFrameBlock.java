package com.maxim.exploration.block;

import com.maxim.exploration.portal.PortalExtinguisher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/**
 * Декоративный блок для рамки портала в измерение исследования.
 * Аналог обсидиановой рамки Нижнего мира, но с уникальной текстурой,
 * чтобы игроки не путали с ванильным портальным блоком.
 */
public class ExplorerFrameBlock extends Block {

    public ExplorerFrameBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_PURPLE)
                .requiresCorrectToolForDrops()
                .strength(5.0F, 1200.0F)
                .sound(SoundType.AMETHYST)
                .lightLevel(state -> 3));
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            // Рамку сломали/заменили — гасим портал, который она держала.
            PortalExtinguisher.extinguishNeighboring(level, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
