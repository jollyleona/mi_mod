package com.nocodecrafter.mi_mod.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Frameless, walk-through dungeon gate surface. */
public final class DungeonGateBlock extends Block {
    public DungeonGateBlock(Properties properties) { super(properties); }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide) DungeonManager.onGateTouched(level, pos, entity);
        super.entityInside(state, level, pos, entity);
    }
}