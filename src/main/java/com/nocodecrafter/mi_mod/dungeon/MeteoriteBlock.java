package com.nocodecrafter.mi_mod.dungeon;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A falling Meteorite Block with a harmless visual impact effect. */
public final class MeteoriteBlock extends FallingBlock {
    private static final MapCodec<MeteoriteBlock> CODEC = simpleCodec(MeteoriteBlock::new);

    public MeteoriteBlock(Properties properties) { super(properties); }

    @Override
    protected MapCodec<? extends FallingBlock> codec() { return CODEC; }

    @Override
    public void onLand(Level level, BlockPos pos, BlockState fallingState,
                       BlockState currentState, FallingBlockEntity fallingEntity) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        serverLevel.sendParticles(ParticleTypes.CLOUD, x, y, z, 18, 0.65, 0.25, 0.65, 0.035);
        serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.15, z, 8, 0.35, 0.20, 0.35, 0.015);
        serverLevel.sendParticles(ParticleTypes.FLAME, x, y, z, 5, 0.30, 0.15, 0.30, 0.01);

        net.minecraft.nbt.CompoundTag data = fallingEntity.blockData;
        int radius = data != null && data.contains("mi_mod_meteorite_radius")
                ? data.getInt("mi_mod_meteorite_radius") : 3;
        double power = data != null && data.contains("mi_mod_meteorite_power")
                ? data.getDouble("mi_mod_meteorite_power") : 1.0;
        boolean blockDamage = data == null || !data.contains("mi_mod_meteorite_block_damage")
                || data.getBoolean("mi_mod_meteorite_block_damage");
        boolean entityDamage = data == null || !data.contains("mi_mod_meteorite_entity_damage")
                || data.getBoolean("mi_mod_meteorite_entity_damage");
        double knockback = data != null && data.contains("mi_mod_meteorite_knockback")
                ? data.getDouble("mi_mod_meteorite_knockback") : 1.0;
        boolean fire = data != null && data.contains("mi_mod_meteorite_fire")
                && data.getBoolean("mi_mod_meteorite_fire");

        float strength = (float) Math.max(0.0, Math.min(256.0,
                radius * com.nocodecrafter.mi_mod.mechanics.MobMechanics.explosionPowerScale(power)));
        serverLevel.explode(fallingEntity, x, y, z, strength, fire,
                blockDamage ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        // Keep the meteorite block at the impact point even when the blast damages blocks.
        if (!serverLevel.getBlockState(pos).is(this)) serverLevel.setBlock(pos, defaultBlockState(), 3);
        serverLevel.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.85F, 0.70F);
    }
}
