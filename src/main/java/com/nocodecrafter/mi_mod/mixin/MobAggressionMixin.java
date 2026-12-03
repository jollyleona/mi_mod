package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes passive-configured mobs unable to acquire or attack targets, without changing neutral mobs. */
@Mixin(Mob.class)
public abstract class MobAggressionMixin {
    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void mi_mod$disablePassiveAttacks(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (MobMechanics.isPassive((Mob) (Object) this)) cir.setReturnValue(false);
    }
}
