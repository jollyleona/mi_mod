package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow @Final private Level level;
    @Shadow public abstract void clearToBlow();

    @Inject(method = "finalizeExplosion", at = @At("HEAD"))
    private void mi_mod$keepDungeonBlocksIntact(boolean particles, CallbackInfo ci) {
        if (level.dimension().equals(DungeonManager.DUNGEONS)) {
            clearToBlow();
        }
    }
}
