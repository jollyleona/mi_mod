package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.dungeon.DungeonMineMobManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityLootMixin {
    @Inject(method = "dropFromLootTable", at = @At("HEAD"), cancellable = true)
    private void mi_mod$replaceMineDungeonLoot(DamageSource source, boolean recentlyHit, CallbackInfo ci) {
        if ((Object) this instanceof Mob mob && DungeonMineMobManager.replaceDungeonLoot(mob)) {
            ci.cancel();
        }
    }
}
