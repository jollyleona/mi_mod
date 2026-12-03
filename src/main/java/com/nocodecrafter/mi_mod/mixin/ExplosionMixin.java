package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow @Final private Level level;
    @Shadow @Final private Entity source;
    @Shadow @Final private boolean fire;
    @Shadow public abstract void clearToBlow();

    private GeneralConfig.MobExplosionSettings mi_mod$settings() {
        if (source instanceof Mob mob) {
            String id = MobMechanics.configurationId(mob);
            return ConfigManager.general().mobExplosionOverrides.get(id);
        }
        if (source instanceof FallingBlockEntity falling
                && falling.getBlockState().is(com.nocodecrafter.mi_mod.MiModMod.METEORITE_BLOCK)
                && falling.blockData != null) {
            var data = falling.blockData;
            GeneralConfig.MobExplosionSettings settings = new GeneralConfig.MobExplosionSettings();
            settings.blockDamage = !data.contains("mi_mod_meteorite_block_damage")
                    || data.getBoolean("mi_mod_meteorite_block_damage");
            settings.entityDamage = !data.contains("mi_mod_meteorite_entity_damage")
                    || data.getBoolean("mi_mod_meteorite_entity_damage");
            settings.knockback = data.contains("mi_mod_meteorite_knockback")
                    ? data.getDouble("mi_mod_meteorite_knockback") : 1.0;
            settings.fire = data.contains("mi_mod_meteorite_fire")
                    && data.getBoolean("mi_mod_meteorite_fire");
            return settings;
        }
        return null;
    }

    @Inject(method = "finalizeExplosion", at = @At("HEAD"))
    private void mi_mod$configureBlockDamage(boolean particles, CallbackInfo ci) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        if (level.dimension().equals(DungeonManager.DUNGEONS)
                || (settings != null && !settings.blockDamage)) clearToBlow();
    }

    /**
     * Minecraft 1.21.1 checks entity damage through ExplosionDamageCalculator;
     * cancelling Explosion.explode() itself would also stop block destruction.
     */
    @Redirect(method = "explode",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/ExplosionDamageCalculator;shouldDamageEntity(Lnet/minecraft/world/level/Explosion;Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean mi_mod$configuredEntityDamage(ExplosionDamageCalculator calculator,
                                                    Explosion explosion, Entity entity) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        return (settings == null || settings.entityDamage)
                && calculator.shouldDamageEntity(explosion, entity);
    }

    @Redirect(method = "finalizeExplosion",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/Explosion;fire:Z"))
    private boolean mi_mod$configuredFire(Explosion instance) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        return settings == null ? fire : settings.fire;
    }

    @Redirect(method = "explode",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/ExplosionDamageCalculator;getKnockbackMultiplier(Lnet/minecraft/world/entity/Entity;)F"))
    private float mi_mod$knockbackMultiplier(ExplosionDamageCalculator calculator, Entity entity) {
        float vanilla = calculator.getKnockbackMultiplier(entity);
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        return settings == null ? vanilla
                : vanilla * (float) MobMechanics.explosionKnockbackScale(settings.knockback);
    }
}
