package com.nocodecrafter.mi_mod.mechanics;

import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.LevelConfig;
import com.nocodecrafter.mi_mod.config.SpecialCreatureConfig;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Applies unlocked special variants to newly loaded hostile mobs. Server-authoritative. */
public final class SpecialCreatureManager {
    private static final String VARIANT_PREFIX = "mi_mod_variant:";
    private static final ResourceLocation HEALTH_ID = MiModMod.id("variant_health");
    private static final ResourceLocation DAMAGE_ID = MiModMod.id("variant_damage");
    private static final ResourceLocation SPEED_ID = MiModMod.id("variant_speed");
    private static final ResourceLocation KNOCKBACK_ID = MiModMod.id("variant_knockback");
    private static int abilityTicker;

    private SpecialCreatureManager() {}

    public static void init() {
        ServerEntityEvents.ENTITY_LOAD.register(SpecialCreatureManager::onEntityLoad);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++abilityTicker >= 20) { abilityTicker = 0; tickAbilities(server); }
        });
    }

    private static void onEntityLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof Mob mob) || !(mob instanceof Enemy)) return;
        String existing = getVariantId(mob);
        if (existing != null) {
            find(existing).ifPresent(config -> applyVariant(mob, config));
            return;
        }
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        if (ConfigManager.general().excludedMobs.contains(entityId)) return;
        List<SpecialCreatureConfig> eligible = new ArrayList<>();
        LevelConfig progression = ProgressionManager.currentLevel(level.getServer());
        for (SpecialCreatureConfig config : ConfigManager.specialCreatures()) {
            if (!progression.unlockedCreatures.contains(config.id) || config.weight <= 0) continue;
            if (config.baseEntities.contains(entityId)) eligible.add(config);
        }
        if (eligible.isEmpty()) return;
        double total = eligible.stream().mapToDouble(c -> c.weight).sum();
        if (mob.getRandom().nextDouble() >= Math.min(1.0, total)) return;
        double roll = mob.getRandom().nextDouble() * total;
        for (SpecialCreatureConfig config : eligible) {
            roll -= config.weight;
            if (roll <= 0) {
                mob.addTag(VARIANT_PREFIX + config.id);
                applyVariant(mob, config);
                return;
            }
        }
    }

    private static Optional<SpecialCreatureConfig> find(String id) {
        return ConfigManager.specialCreatures().stream().filter(c -> c.id.equals(id)).findFirst();
    }

    private static String getVariantId(Mob mob) {
        for (String tag : mob.getTags()) if (tag.startsWith(VARIANT_PREFIX)) return tag.substring(VARIANT_PREFIX.length());
        return null;
    }

    private static void applyVariant(Mob mob, SpecialCreatureConfig config) {
        double oldMax = mob.getMaxHealth();
        float oldHealth = mob.getHealth();
        applyModifier(mob, Attributes.MAX_HEALTH, HEALTH_ID, config.healthMultiplier);
        applyModifier(mob, Attributes.ATTACK_DAMAGE, DAMAGE_ID, config.damageMultiplier);
        applyModifier(mob, Attributes.MOVEMENT_SPEED, SPEED_ID, config.speedMultiplier);
        AttributeInstance knockback = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (knockback != null) {
            knockback.removeModifier(KNOCKBACK_ID);
            if (config.knockbackResistance > 0) {
                knockback.addPermanentModifier(new AttributeModifier(KNOCKBACK_ID, config.knockbackResistance, AttributeModifier.Operation.ADD_VALUE));
            }
        }
        double newMax = mob.getMaxHealth();
        if (newMax > oldMax && oldMax > 0) mob.setHealth((float) Math.min(newMax, oldHealth * newMax / oldMax));
        else if (mob.getHealth() > newMax) mob.setHealth((float) newMax);
        mob.setCustomName(Component.literal(config.displayName));
        mob.setCustomNameVisible(true);
        for (LevelConfig.EffectEntry effect : config.effects) {
            if (effect == null || effect.effect == null) continue;
            ResourceLocation id = ResourceLocation.tryParse(effect.effect);
            if (id == null) continue;
            Optional<Holder.Reference<MobEffect>> holder = BuiltInRegistries.MOB_EFFECT.getHolder(id);
            holder.ifPresent(h -> mob.addEffect(new MobEffectInstance(h, MobEffectInstance.INFINITE_DURATION, Math.max(0, effect.amplifier), false, false)));
        }
    }

    private static void applyModifier(Mob mob, Holder<Attribute> attribute, ResourceLocation id, double multiplier) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        double amount = multiplier - 1.0;
        if (Math.abs(amount) < 1.0e-4) return;
        instance.addPermanentModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** Reapplies configured variant stats after a config reload or difficulty transition. */
    public static void refreshAll(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof Mob mob)) continue;
                String id = getVariantId(mob);
                if (id != null) find(id).ifPresent(config -> applyVariant(mob, config));
            }
        }
    }

    private static void tickAbilities(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof Mob mob) || !mob.isAlive()) continue;
                String id = getVariantId(mob);
                if (id == null) continue;
                SpecialCreatureConfig config = find(id).orElse(null);
                if (config == null) continue;
                if ("infected_aura".equals(config.ability)) {
                    for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, mob.getBoundingBox().inflate(3.0))) {
                        if (player.isAlive() && !player.isCreative() && !player.isSpectator()) {
                            player.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 40, 0, true, true));
                        }
                    }
                } else if ("low_health_rage".equals(config.ability) && mob.getHealth() <= mob.getMaxHealth() * 0.5f) {
                    mob.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 60, 1, true, false));
                }
            }
        }
    }
}
