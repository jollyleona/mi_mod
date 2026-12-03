package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import com.nocodecrafter.mi_mod.dungeon.DungeonMineMobManager;
import com.nocodecrafter.mi_mod.mechanics.MobLootManager;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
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
        if (!((Object) this instanceof Mob mob)) return;
        if (MobLootManager.replaceCustomVariationLoot(mob)) {
            ci.cancel();
            return;
        }
        if (!mob.level().dimension().equals(DungeonManager.DUNGEONS)) return;

        // The Mine dungeon's dedicated drops take priority over global/custom mob loot.
        if (DungeonMineMobManager.replaceDungeonLoot(mob)) {
            ci.cancel();
            return;
        }

        // Other mobs in the dungeon may still use the administrator's custom loot table.
        if (MobLootManager.replaceCustomDungeonLoot(mob)) ci.cancel();
    }
}
