package com.nocodecrafter.mi_mod.mechanics;

import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.config.LevelConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Applies the cumulative difficulty snapshot to hostile mobs. */
public final class MobMechanics {
    public static final String TAG_SCALED = "mi_mod_scaled";
    public static final String TAG_EXTRA = "mi_mod_extra";
    private static final ResourceLocation HEALTH_ID = MiModMod.id("level_health");
    private static final ResourceLocation DAMAGE_ID = MiModMod.id("level_damage");
    private static final ResourceLocation SPEED_ID = MiModMod.id("level_speed");
    private static final List<Mob> PENDING_EXTRAS = new ArrayList<>();

    private MobMechanics() {}

    public static void init() {
        ServerEntityEvents.ENTITY_LOAD.register(MobMechanics::onLoad);
        ServerTickEvents.END_SERVER_TICK.register(server -> spawnExtras());
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof Mob mob) || !(mob instanceof Enemy)) return;
        if (mob.getTags().contains(TAG_SCALED)) return;
        String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        if (ConfigManager.general().excludedMobs.contains(typeId)) return;

        boolean isExtra = mob.getTags().contains(TAG_EXTRA);
        mob.addTag(TAG_SCALED);
        applyScaling(mob, com.nocodecrafter.mi_mod.progression.ProgressionManager.currentLevel(level.getServer()), !isExtra);
    }

    /** Recalculates already loaded mobs when the world enters a new difficulty level. */
    public static void refreshAll(MinecraftServer server, LevelConfig levelConfig) {
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof Mob mob) || !(mob instanceof Enemy) || !mob.getTags().contains(TAG_SCALED)) continue;
                String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
                if (ConfigManager.general().excludedMobs.contains(typeId)) continue;
                applyScaling(mob, levelConfig, false);
            }
        }
    }

    private static void applyScaling(Mob mob, LevelConfig lvl, boolean allowExtraSpawn) {
        GeneralConfig cfg = ConfigManager.general();
        GeneralConfig.Mechanics mechanics = cfg.mechanics;
        double oldMaxHealth = mob.getMaxHealth();
        float oldHealth = mob.getHealth();

        String mobId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        LevelConfig.MobOverride override = lvl.mobOverrides == null ? null : lvl.mobOverrides.get(mobId);
        double healthMultiplier = override == null ? lvl.mobHealthMultiplier : override.healthMultiplier;
        double damageMultiplier = override == null ? lvl.mobDamageMultiplier : override.damageMultiplier;
        double speedMultiplier = override == null ? lvl.mobSpeedMultiplier : override.speedMultiplier;
        applyModifier(mob, Attributes.MAX_HEALTH, HEALTH_ID,
                mechanics.mobHealth ? healthMultiplier : 1.0);
        double newMaxHealth = mob.getMaxHealth();
        if (mechanics.mobHealth && oldMaxHealth > 0 && newMaxHealth > oldMaxHealth) {
            mob.setHealth((float) Math.min(newMaxHealth, oldHealth * newMaxHealth / oldMaxHealth));
        } else if (oldHealth > newMaxHealth) {
            mob.setHealth((float) newMaxHealth);
        }
        applyModifier(mob, Attributes.ATTACK_DAMAGE, DAMAGE_ID,
                mechanics.mobDamage ? damageMultiplier : 1.0);
        applyModifier(mob, Attributes.MOVEMENT_SPEED, SPEED_ID,
                mechanics.mobSpeed ? speedMultiplier : 1.0);

        if (mechanics.mobEffects && lvl.mobEffects != null) {
            for (LevelConfig.EffectEntry effect : lvl.mobEffects) {
                if (effect == null || effect.effect == null) continue;
                ResourceLocation id = ResourceLocation.tryParse(effect.effect);
                if (id == null) continue;
                Optional<Holder.Reference<MobEffect>> holder = BuiltInRegistries.MOB_EFFECT.getHolder(id);
                holder.ifPresent(h -> {
                    MobEffectInstance current = mob.getEffect(h);
                    int amplifier = Math.max(0, effect.amplifier);
                    if (current == null || current.getAmplifier() < amplifier
                            || (current.getAmplifier() == amplifier
                            && current.getDuration() != MobEffectInstance.INFINITE_DURATION)) {
                        mob.addEffect(new MobEffectInstance(h, MobEffectInstance.INFINITE_DURATION,
                                amplifier, false, false));
                    }
                });
            }
        }

        if (allowExtraSpawn && mechanics.extraMobs && !mob.getTags().contains(TAG_EXTRA)
                && lvl.extraMobChance > 0 && mob.getRandom().nextDouble() < lvl.extraMobChance) {
            PENDING_EXTRAS.add(mob);
        }
    }

    private static void applyModifier(Mob mob, Holder<Attribute> attribute, ResourceLocation id, double multiplier) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (Math.abs(multiplier - 1.0) < 1.0e-4) return;
        instance.addPermanentModifier(new AttributeModifier(id, multiplier - 1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    private static void spawnExtras() {
        if (PENDING_EXTRAS.isEmpty()) return;
        List<Mob> list = new ArrayList<>(PENDING_EXTRAS);
        PENDING_EXTRAS.clear();
        for (Mob source : list) {
            if (!source.isAlive() || source.isRemoved() || !(source.level() instanceof ServerLevel level)) continue;
            Entity created = source.getType().create(level);
            if (!(created instanceof Mob copy)) continue;
            copy.addTag(TAG_EXTRA);
            copy.moveTo(source.getX(), source.getY(), source.getZ(), source.getYRot(), 0f);
            copy.finalizeSpawn(level, level.getCurrentDifficultyAt(source.blockPosition()), MobSpawnType.REINFORCEMENT, null);
            level.addFreshEntity(copy);
        }
    }
}
