package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Creeper.class)
public abstract class CreeperExplosionMixin {
    @Shadow private int maxSwell;
    @Shadow private int explosionRadius;

    private GeneralConfig.MobExplosionSettings mi_mod$settings() {
        String id = MobMechanics.configurationId((Creeper) (Object) this);
        return ConfigManager.general().mobExplosionOverrides.get(id);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void mi_mod$configureFuseAndRadius(CallbackInfo ci) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        if (settings == null) return;
        maxSwell = settings.fuse;
        explosionRadius = settings.radius;
    }

    @ModifyArg(method = "explodeCreeper",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
            index = 4)
    private float mi_mod$configureExplosionPower(float vanillaPower) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        return settings == null ? vanillaPower
                : (float) Math.min(256.0, vanillaPower * MobMechanics.explosionPowerScale(settings.power));
    }
}
