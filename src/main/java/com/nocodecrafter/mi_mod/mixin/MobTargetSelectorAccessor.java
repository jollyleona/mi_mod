package com.nocodecrafter.mi_mod.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the mob target selector so Mine spiders can ignore vanilla daylight hostility. */
@Mixin(Mob.class)
public interface MobTargetSelectorAccessor {
    @Accessor("targetSelector")
    GoalSelector mi_mod$getTargetSelector();

    @Accessor("goalSelector")
    GoalSelector mi_mod$getGoalSelector();
}
