package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
    private void mi_mod$preventFireDamage(Level level, BlockPos pos, int spreadFactor,
                                          RandomSource random, int currentAge, CallbackInfo ci) {
        if (level.dimension().equals(DungeonManager.DUNGEONS)) {
            ci.cancel();
        }
    }
}
