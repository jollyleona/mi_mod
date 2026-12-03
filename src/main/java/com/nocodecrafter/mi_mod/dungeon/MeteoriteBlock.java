package com.nocodecrafter.mi_mod.dungeon;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A falling Meteorite Block that detonates using the power supplied by /dm meteorite. */
public final class MeteoriteBlock extends FallingBlock {
    private static final MapCodec<MeteoriteBlock> CODEC = simpleCodec(MeteoriteBlock::new);

    public MeteoriteBlock(Properties properties) { super(properties); }

    @Override
    protected MapCodec<? extends FallingBlock> codec() { return CODEC; }

    @Override
    public void onLand(Level level, BlockPos pos, BlockState fallingState,
                       BlockState currentState, FallingBlockEntity fallingEntity) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        float power = 4.0F;
        if (fallingEntity.blockData != null && fallingEntity.blockData.contains("mi_mod_meteorite_power"))
            power = fallingEntity.blockData.getFloat("mi_mod_meteorite_power");
        power = Math.max(1.0F, Math.min(12.0F, power));
        serverLevel.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                power, false, Level.ExplosionInteraction.TNT);
    }
}
