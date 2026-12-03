package com.nocodecrafter.mi_mod.mechanics;

import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import com.nocodecrafter.mi_mod.dungeon.DungeonMineMobManager;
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
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.monster.Enemy;
import com.nocodecrafter.mi_mod.mixin.MobTargetSelectorAccessor;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Optional;

/** Applies the cumulative difficulty snapshot to hostile mobs. */
public final class MobMechanics {
    public static final String TAG_SCALED = "mi_mod_scaled";
    public static final String TAG_EXTRA = "mi_mod_extra";
    private static final ResourceLocation HEALTH_ID = MiModMod.id("level_health");
    private static final ResourceLocation DAMAGE_ID = MiModMod.id("level_damage");
    private static final ResourceLocation SPEED_ID = MiModMod.id("level_speed");
    private static final List<Mob> PENDING_EXTRAS = new ArrayList<>();
    private static int scheduleTickCounter;
    private static final Set<String> KNOWN_SCHEDULE_IDS = new HashSet<>();
    private static final String VARIATION_TAG_PREFIX = "mi_mod_variation_";
    private static final String PASSIVE_TAG = "mi_mod_aggression_passive";

    private MobMechanics() {}

    public static void init() {
        ServerEntityEvents.ENTITY_LOAD.register(MobMechanics::onLoad);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            spawnExtras();
            if (++scheduleTickCounter >= 20) {
                scheduleTickCounter = 0;
                if (!ConfigManager.general().scheduledMobModifiers.isEmpty() || !KNOWN_SCHEDULE_IDS.isEmpty()) {
                    long day = com.nocodecrafter.mi_mod.progression.ProgressionManager.currentDay(server);
                    refreshScheduled(server, day);
                }
            }
        });
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof Mob mob)) return;
        // The dungeon dimension has its own balance. Do not mix in overworld stages or overrides.
        if (level.dimension().equals(DungeonManager.DUNGEONS)) {
            if (!DungeonMineMobManager.isAllowedDungeonMob(mob)) {
                // All other mob types are rejected in the Mine dungeon, including command-spawned mobs.
                mob.discard();
                return;
            }
            DungeonMineMobManager.apply(mob);
            return;
        }
        applyConfiguredAttributes(mob);
        applyConfiguredEffects(mob);
        applyConfiguredAggression(mob);
        applyScheduledModifiers(mob, com.nocodecrafter.mi_mod.progression.ProgressionManager.currentDay(level.getServer()));
        if (!(mob instanceof Enemy) || mob.getTags().contains(TAG_SCALED)) return;
        String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        if (ConfigManager.general().excludedMobs.contains(typeId)) return;

        boolean isExtra = mob.getTags().contains(TAG_EXTRA);
        mob.addTag(TAG_SCALED);
        LevelConfig activeLevel = com.nocodecrafter.mi_mod.progression.ProgressionManager.currentLevel(level.getServer());
        applySpawnModifiers(mob, activeLevel);
        applyScaling(mob, activeLevel, !isExtra);
    }

    /** Rolls one mutually exclusive spawn variant for the mob, with invisible potion particles and infinite duration. */
    private static void applySpawnModifiers(Mob mob, LevelConfig level) {
        if (level.spawnModifiers == null || level.spawnModifiers.isEmpty()) return;
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        double roll = mob.getRandom().nextDouble();
        double cumulativeChance = 0.0;
        for (LevelConfig.SpawnModifier modifier : level.spawnModifiers) {
            if (modifier == null || !entityId.equals(modifier.entity)) continue;
            double chance = Math.max(0.0, Math.min(1.0, modifier.chance));
            if (chance <= 0.0) continue;
            if (roll < cumulativeChance + chance) {
                applySpawnModifier(mob, modifier);
                return;
            }
            cumulativeChance += chance;
        }
    }

    private static void applySpawnModifier(Mob mob, LevelConfig.SpawnModifier modifier) {
        if (modifier.effect != null && !modifier.effect.isBlank()) {
            ResourceLocation effectId = ResourceLocation.tryParse(modifier.effect);
            if (effectId != null) {
                BuiltInRegistries.MOB_EFFECT.getHolder(effectId).ifPresent(holder ->
                        mob.addEffect(new MobEffectInstance(holder, MobEffectInstance.INFINITE_DURATION,
                                Math.max(0, modifier.amplifier), false, false)));
            }
        }

    
    }

    /** Stable per-instance config key: a named variant has its own overrides, otherwise use its base entity ID. */
    public static String configurationId(Mob mob) {
        if (mob != null) {
            for (String tag : mob.getTags()) {
                if (!tag.startsWith(VARIATION_TAG_PREFIX)) continue;
                try {
                    String id = new String(Base64.getUrlDecoder().decode(tag.substring(VARIATION_TAG_PREFIX.length())),
                            StandardCharsets.UTF_8);
                    if (id.startsWith(MiModMod.MOD_ID + ":variant_")) return id;
                } catch (IllegalArgumentException ignored) {
                    // Ignore malformed variation tags.
                }
            }
            return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        }
        return "";
    }

    public static String variationTag(String variationId) {
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(
                variationId.getBytes(StandardCharsets.UTF_8));
        return VARIATION_TAG_PREFIX + encoded;
    }

    public static boolean isVariation(Mob mob) {
        return mob != null && !configurationId(mob).equals(
                BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
    }

    /** Called only by Mob.finalizeSpawn, so loading a saved chunk never rolls a new variant. */
    public static void applySpawnVariation(Mob mob) {
        if (mob == null || isVariation(mob)) return;
        List<GeneralConfig.MobVariationEntry> variations = ConfigManager.general().mobVariations;
        if (variations == null || variations.isEmpty()) return;
        String baseId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        double totalChance = variations.stream()
                .filter(entry -> entry != null && baseId.equals(entry.baseMob))
                .mapToDouble(entry -> Math.max(0.0, Math.min(100.0, entry.chancePercent))).sum();
        if (totalChance <= 0.0) return;
        double roll = mob.getRandom().nextDouble() * 100.0;
        double cumulative = 0.0;
        for (GeneralConfig.MobVariationEntry entry : variations) {
            if (entry == null || !baseId.equals(entry.baseMob) || entry.id == null || entry.id.isBlank()) continue;
            cumulative += Math.max(0.0, Math.min(100.0, entry.chancePercent));
            if (roll >= cumulative) continue;
            mob.addTag(variationTag(entry.id));
            if (entry.name != null && !entry.name.isBlank()) {
                mob.setCustomName(Component.literal(entry.name));
                mob.setCustomNameVisible(true);
            }
            return;
        }
    }

    /** Apply neutral/aggressive/passive without replacing the mob's vanilla AI permanently. */
    public static void applyConfiguredAggression(Mob mob) {
        if (mob == null) return;
        String id = configurationId(mob);
        String aggression = ConfigManager.general().mobAggressionOverrides.getOrDefault(id, "neutral")
                .toLowerCase(java.util.Locale.ROOT);
        MobTargetSelectorAccessor access = (MobTargetSelectorAccessor) (Object) mob;
        GoalSelector targets = access.mi_mod$getTargetSelector();
        GoalSelector goals = access.mi_mod$getGoalSelector();
        targets.removeAllGoals(goal -> goal instanceof ConfiguredNearestPlayerGoal);
        goals.removeAllGoals(goal -> goal instanceof ConfiguredMeleeAttackGoal);
        mob.removeTag(PASSIVE_TAG);
        switch (aggression) {
            case "passive" -> mob.addTag(PASSIVE_TAG);
            case "aggressive" -> {
                if (mob instanceof PathfinderMob pathfinder) {
                    targets.addGoal(2, new ConfiguredNearestPlayerGoal(pathfinder));
                    goals.addGoal(2, new ConfiguredMeleeAttackGoal(pathfinder));
                }
            }
            default -> { /* Neutral retains the entity's vanilla target and attack goals. */ }
        }
    }

    public static boolean isPassive(Mob mob) {
        return mob != null && mob.getTags().contains(PASSIVE_TAG);
    }

    /** Gradual exponential multiplier: value 1 preserves vanilla power, value 50 reaches the x256 cap. */
    public static double explosionPowerScale(double value) {
        if (!Double.isFinite(value) || value <= 0.0) return 0.0;
        return Math.min(256.0, Math.pow(1.12, Math.max(0.0, value - 1.0)));
    }

    /** Gradual exponential knockback multiplier: value 1 is vanilla, value 100 is about x78. */
    public static double explosionKnockbackScale(double value) {
        if (!Double.isFinite(value) || value <= 0.0) return 0.0;
        return Math.min(128.0, Math.pow(1.045, Math.max(0.0, value - 1.0)));
    }

    /** Removes a deleted variation tag from already loaded instances and restores its base name/attributes. */
    public static int removeVariationFromLoaded(MinecraftServer server, String variationId,
                                                 String displayName, String baseId) {
        String tag = variationTag(variationId);
        int changed = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof Mob mob) || !mob.removeTag(tag)) continue;
                if (mob.getCustomName() != null && displayName != null
                        && mob.getCustomName().getString().equals(displayName)) {
                    mob.setCustomName(null);
                    mob.setCustomNameVisible(false);
                }
                Entity sampleEntity = mob.getType().create(level);
                if (sampleEntity instanceof Mob sample) {
                    for (ResourceLocation attributeId : BuiltInRegistries.ATTRIBUTE.keySet()) {
                        var holder = BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).orElse(null);
                        if (holder == null) continue;
                        AttributeInstance defaults = sample.getAttribute(holder);
                        AttributeInstance current = mob.getAttribute(holder);
                        if (defaults != null && current != null) current.setBaseValue(defaults.getBaseValue());
                    }
                    sample.discard();
                }
                if (level.dimension().equals(DungeonManager.DUNGEONS)) {
                    if (DungeonMineMobManager.isAllowedDungeonMob(mob)) DungeonMineMobManager.apply(mob);
                } else {
                    applyConfiguredAttributes(mob);
                    applyConfiguredEffects(mob);
                    applyConfiguredAggression(mob);
                }
                changed++;
            }
        }
        return changed;
    }

    private static final class ConfiguredMeleeAttackGoal extends MeleeAttackGoal {
        private ConfiguredMeleeAttackGoal(PathfinderMob mob) { super(mob, 1.0, true); }
    }

    private static final class ConfiguredNearestPlayerGoal extends NearestAttackableTargetGoal<Player> {
        private ConfiguredNearestPlayerGoal(PathfinderMob mob) { super(mob, Player.class, true); }
    }

    /** Applies administrator-configured base values to a mob as it loads/spawns. */
    public static void applyConfiguredAttributes(Mob mob) {
        String entityId = configurationId(mob);
        var overrides = ConfigManager.general().mobAttributeOverrides.get(entityId);
        if (overrides == null || overrides.isEmpty()) return;

        double oldMaxHealth = mob.getMaxHealth();
        float oldHealth = mob.getHealth();
        for (var entry : overrides.entrySet()) {
            ResourceLocation attributeId = ResourceLocation.tryParse(entry.getKey());
            if (attributeId == null || entry.getValue() == null) continue;
            BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).ifPresent(holder -> {
                AttributeInstance instance = mob.getAttribute(holder);
                if (instance != null) instance.setBaseValue(entry.getValue());
            });
        }

        // Minecraft does not refill current health after MAX_HEALTH changes.
        // Preserve the health fraction; newly created (100%) mobs start at the new maximum.
        double newMaxHealth = mob.getMaxHealth();
        if (oldMaxHealth > 0.0 && Math.abs(newMaxHealth - oldMaxHealth) > 1.0E-4) {
            double ratio = Math.max(0.0, Math.min(1.0, oldHealth / oldMaxHealth));
            mob.setHealth((float) Math.min(newMaxHealth, newMaxHealth * ratio));
        }
    }

    private static final String CUSTOM_EFFECT_TAG_PREFIX = "mi_mod_custom_effect_";

    /** Replaces effects previously assigned by this system, then independently rolls every configured effect. */
    public static void applyConfiguredEffects(Mob mob) {
        for (String tag : new java.util.ArrayList<>(mob.getTags())) {
            if (!tag.startsWith(CUSTOM_EFFECT_TAG_PREFIX)) continue;
            try {
                String encoded = tag.substring(CUSTOM_EFFECT_TAG_PREFIX.length());
                String effectName = new String(java.util.Base64.getUrlDecoder().decode(encoded),
                        java.nio.charset.StandardCharsets.UTF_8);
                ResourceLocation oldEffect = ResourceLocation.tryParse(effectName);
                if (oldEffect != null) {
                    BuiltInRegistries.MOB_EFFECT.getHolder(oldEffect).ifPresent(mob::removeEffect);
                }
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed tracking tags, but remove them so they cannot accumulate.
            }
            mob.removeTag(tag);
        }

        String entityId = configurationId(mob);
        List<GeneralConfig.MobEffectOverride> configured = ConfigManager.general().mobEffectOverrides.get(entityId);
        if (configured == null) return;
        for (GeneralConfig.MobEffectOverride entry : configured) {
            if (entry == null || entry.effect == null || entry.effect.isBlank()) continue;
            double chance = Math.max(0.0, Math.min(100.0, entry.chance));
            if (chance <= 0.0 || mob.getRandom().nextDouble() * 100.0 >= chance) continue;
            ResourceLocation effectId = ResourceLocation.tryParse(entry.effect);
            if (effectId == null) continue;
            BuiltInRegistries.MOB_EFFECT.getHolder(effectId).ifPresent(holder -> {
                mob.addEffect(new MobEffectInstance(holder, MobEffectInstance.INFINITE_DURATION,
                        Math.max(0, entry.amplifier), false, false));
                String encoded = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                        effectId.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                mob.addTag(CUSTOM_EFFECT_TAG_PREFIX + encoded);
            });
        }
    }

    /** Reloads custom attributes and configured effects on currently loaded mobs. */
    public static int reloadConfiguredAttributes(MinecraftServer server) {
        return reloadConfiguredAttributes(server, null);
    }

    /** Reloads custom attributes/effects on loaded mobs, optionally restricted to one entity type ID. */
    public static int reloadConfiguredAttributes(MinecraftServer server, String entityId) {
        int updated = 0;
        LevelConfig activeLevel = com.nocodecrafter.mi_mod.progression.ProgressionManager.currentLevel(server);
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().equals(DungeonManager.DUNGEONS)) continue;
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof Mob mob)) continue;
                String currentId = configurationId(mob);
                if (entityId != null && !entityId.equals(currentId)) continue;
                applyConfiguredAttributes(mob);
                applyConfiguredEffects(mob);
                applyConfiguredAggression(mob);
                if (mob instanceof Enemy && mob.getTags().contains(TAG_SCALED)
                        && !ConfigManager.general().excludedMobs.contains(currentId)) {
                    applyScaling(mob, activeLevel, false);
                }
                updated++;
            }
        }
        return updated;
    }

    /** Recalculates already loaded mobs when the world enters a new difficulty level. */
    public static void refreshAll(MinecraftServer server, LevelConfig levelConfig) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().equals(DungeonManager.DUNGEONS)) continue;
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof Mob mob) || !(mob instanceof Enemy) || !mob.getTags().contains(TAG_SCALED)) continue;
                String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
                if (ConfigManager.general().excludedMobs.contains(typeId)) continue;
                applyScaling(mob, levelConfig, false);
            }
        }
    }

    /** Re-evaluates scheduled changes on every loaded mob when the world day changes. */
    public static void refreshScheduled(MinecraftServer server, long day) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().equals(DungeonManager.DUNGEONS)) continue;
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof Mob mob) applyScheduledModifiers(mob, day);
            }
        }
    }

    private static void applyScheduledModifiers(Mob mob, long day) {
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        double oldMaxHealth = mob.getMaxHealth();
        float oldHealth = mob.getHealth();
        double healthMultiplier = 1.0;
        double damageMultiplier = 1.0;
        double speedMultiplier = 1.0;
        AttributeInstance healthAttribute = mob.getAttribute(Attributes.MAX_HEALTH);
        AttributeInstance damageAttribute = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        AttributeInstance speedAttribute = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        for (String knownId : KNOWN_SCHEDULE_IDS) {
            if (healthAttribute != null) healthAttribute.removeModifier(MiModMod.id("schedule_" + knownId + "_health"));
            if (damageAttribute != null) damageAttribute.removeModifier(MiModMod.id("schedule_" + knownId + "_damage"));
            if (speedAttribute != null) speedAttribute.removeModifier(MiModMod.id("schedule_" + knownId + "_speed"));
        }
        for (var scheduled : ConfigManager.general().scheduledMobModifiers) {
            String safeId = scheduled.id.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
            KNOWN_SCHEDULE_IDS.add(safeId);
            ResourceLocation healthId = MiModMod.id("schedule_" + safeId + "_health");
            ResourceLocation damageId = MiModMod.id("schedule_" + safeId + "_damage");
            ResourceLocation speedId = MiModMod.id("schedule_" + safeId + "_speed");
            boolean active = scheduled.isActive(day) && scheduled.affects(entityId);
            if (!active) continue;
            healthMultiplier *= Math.max(0.1, scheduled.healthMultiplier);
            damageMultiplier *= Math.max(0.1, scheduled.damageMultiplier);
            speedMultiplier *= Math.max(0.1, scheduled.speedMultiplier);
            applyScheduledModifier(mob, Attributes.MAX_HEALTH, healthId, scheduled.healthMultiplier);
            applyScheduledModifier(mob, Attributes.ATTACK_DAMAGE, damageId, scheduled.damageMultiplier);
            applyScheduledModifier(mob, Attributes.MOVEMENT_SPEED, speedId, scheduled.speedMultiplier);
            if (scheduled.effect != null && !scheduled.effect.equalsIgnoreCase("none")) {
                ResourceLocation effectId = ResourceLocation.tryParse(scheduled.effect);
                if (effectId != null) {
                    BuiltInRegistries.MOB_EFFECT.getHolder(effectId).ifPresent(holder -> {
                        MobEffectInstance current = mob.getEffect(holder);
                        int amplifier = Math.max(0, scheduled.amplifier);
                        if (current == null || current.getAmplifier() < amplifier || current.getDuration() < 100) {
                            mob.addEffect(new MobEffectInstance(holder, 220, amplifier, false, false));
                        }
                    });
                }
            }
        }
        double newMaxHealth = mob.getMaxHealth();
        if (oldMaxHealth > 0 && Math.abs(newMaxHealth - oldMaxHealth) > 0.001) {
            mob.setHealth((float) Math.min(newMaxHealth, oldHealth * newMaxHealth / oldMaxHealth));
        }
    }

    private static void applyScaling(Mob mob, LevelConfig lvl, boolean allowExtraSpawn) {
        GeneralConfig cfg = ConfigManager.general();
        GeneralConfig.Mechanics mechanics = cfg.mechanics;
        double oldMaxHealth = mob.getMaxHealth();
        float oldHealth = mob.getHealth();

        String mobId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        LevelConfig.MobOverride override = lvl.mobOverrides == null ? null : lvl.mobOverrides.get(mobId);
        double healthMultiplier = lvl.mobHealthMultiplier * (override == null ? 1.0 : override.healthMultiplier);
        double damageMultiplier = lvl.mobDamageMultiplier * (override == null ? 1.0 : override.damageMultiplier);
        double speedMultiplier = lvl.mobSpeedMultiplier * (override == null ? 1.0 : override.speedMultiplier);
        healthMultiplier = preserveHigherManualValue(mob, Attributes.MAX_HEALTH, "minecraft:generic.max_health", healthMultiplier);
        damageMultiplier = preserveHigherManualValue(mob, Attributes.ATTACK_DAMAGE, "minecraft:generic.attack_damage", damageMultiplier);
        speedMultiplier = preserveHigherManualValue(mob, Attributes.MOVEMENT_SPEED, "minecraft:generic.movement_speed", speedMultiplier);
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

    /**
     * Stage multipliers are treated as minimum target values. A manually configured higher
     * base attribute remains unchanged; a later stage only raises it if its target exceeds it.
     */
    private static double preserveHigherManualValue(Mob mob, Holder<Attribute> attribute,
                                                      String attributeId, double stageMultiplier) {
        AttributeInstance current = mob.getAttribute(attribute);
        if (current == null || stageMultiplier <= 1.0) return stageMultiplier;
        Entity vanillaEntity = mob.getType().create(mob.level());
        if (!(vanillaEntity instanceof Mob vanillaMob)) return stageMultiplier;
        AttributeInstance vanillaAttribute = vanillaMob.getAttribute(attribute);
        if (vanillaAttribute == null) return stageMultiplier;
        double vanillaBase = vanillaAttribute.getBaseValue();
        double configuredBase = current.getBaseValue();
        if (vanillaBase <= 0.0 || configuredBase <= 0.0) return stageMultiplier;
        double stageTarget = vanillaBase * stageMultiplier;
        double finalTarget = Math.max(configuredBase, stageTarget);
        return finalTarget / configuredBase;
    }

    /** Scheduled values multiply the already-applied stage difficulty instead of replacing it. */
    private static void applyScheduledModifier(Mob mob, Holder<Attribute> attribute, ResourceLocation id, double multiplier) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (Math.abs(multiplier - 1.0) < 1.0e-4) return;
        instance.addPermanentModifier(new AttributeModifier(id, multiplier - 1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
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
