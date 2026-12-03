package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import com.nocodecrafter.mi_mod.dungeon.DungeonMineMobManager;
import com.nocodecrafter.mi_mod.mechanics.MobLootManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Routes dungeon mob loot through the mod's configured tables before vanilla loot is evaluated.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityLootMixin {
    @Inject(method = "dropFromLootTable", at = @At("HEAD"), cancellable = true)
    private void mi_mod$replaceDungeonLoot(DamageSource damageSource, boolean recentlyHit, CallbackInfo ci) {
        if (!((Object) this instanceof Mob mob)
                || !mob.level().dimension().equals(DungeonManager.DUNGEONS)) return;

        // A GUI-edited loot table has priority, including an intentionally empty table.
        if (MobLootManager.replaceCustomDungeonLoot(mob)) {
            ci.cancel();
            return;
        }

        // If the administrator has not customized this mob, keep the dedicated mine drops
        // for the four standard mine enemies instead of falling back to their vanilla loot.
        if (DungeonMineMobManager.replaceDungeonLoot(mob)) ci.cancel();
    }
}
