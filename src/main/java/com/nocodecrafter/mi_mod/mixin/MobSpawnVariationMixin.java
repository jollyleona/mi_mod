package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Assigns a named variation once, during spawn initialization rather than when a chunk is reloaded. */
@Mixin(Mob.class)
public abstract class MobSpawnVariationMixin {
    @Inject(method = "finalizeSpawn", at = @At("RETURN"))
    private void mi_mod$applySpawnVariation(ServerLevelAccessor level, DifficultyInstance difficulty,
            MobSpawnType spawnType, SpawnGroupData groupData, CompoundTag data,
            CallbackInfoReturnable<SpawnGroupData> cir) {
        MobMechanics.applySpawnVariation((Mob) (Object) this);
    }
}
