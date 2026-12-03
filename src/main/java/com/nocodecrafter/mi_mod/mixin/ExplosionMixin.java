package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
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
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
            return ConfigManager.general().mobExplosionOverrides.get(id);
        }
        if (source instanceof net.minecraft.world.entity.item.FallingBlockEntity falling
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

    @Inject(method = "hurtEntities", at = @At("HEAD"), cancellable = true)
    private void mi_mod$configureEntityDamage(CallbackInfo ci) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        if (settings != null && !settings.entityDamage) ci.cancel();
    }

    @Redirect(method = "finalizeExplosion",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/Explosion;fire:Z"))
    private boolean mi_mod$configuredFire(Explosion instance) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        return settings == null ? fire : settings.fire;
    }

    @ModifyArg(method = "hurtEntities",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"), index = 0)
    private double mi_mod$knockbackX(double value) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        return settings == null ? value : value * settings.knockback;
    }

    @ModifyArg(method = "hurtEntities",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"), index = 1)
    private double mi_mod$knockbackY(double value) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        return settings == null ? value : value * settings.knockback;
    }

    @ModifyArg(method = "hurtEntities",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"), index = 2)
    private double mi_mod$knockbackZ(double value) {
        GeneralConfig.MobExplosionSettings settings = mi_mod$settings();
        return settings == null ? value : value * settings.knockback;
    }
}
