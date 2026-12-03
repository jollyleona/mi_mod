package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes passive-configured mobs unable to select or attack targets, without changing neutral mobs. */
@Mixin(LivingEntity.class)
public abstract class MobAggressionMixin {
    @Inject(method = "canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z",
            at = @At("HEAD"), cancellable = true)
    private void mi_mod$disablePassiveAttacks(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Mob mob && MobMechanics.isPassive(mob))
            cir.setReturnValue(false);
    }

    @Inject(method = "canAttack(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/ai/targeting/TargetingConditions;)Z",
            at = @At("HEAD"), cancellable = true)
    private void mi_mod$disablePassiveTargeting(LivingEntity target, TargetingConditions conditions,
                                                 CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Mob mob && MobMechanics.isPassive(mob))
            cir.setReturnValue(false);
    }
}
