package com.nocodecrafter.mi_mod.dungeon;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import com.nocodecrafter.mi_mod.mixin.MobTargetSelectorAccessor;
import net.minecraft.world.entity.player.Player;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Applies the dedicated Mine dungeon balance.
 * The manager is deliberately scoped to the mi_mod:dungeons dimension.
 */
public final class DungeonMineMobManager {
    private static final String APPLIED_TAG = "mi_mod_mine_dungeon_profile";
    /** Runtime-only identity set: a reloaded entity object needs its AI goal reattached. */
    private static final Set<Mob> AGGRESSIVE_SPIDERS = Collections.newSetFromMap(new WeakHashMap<>());

    private static final List<MineDrop> MINE_DROPS = List.of(
            new MineDrop(Items.RAW_IRON, 1, 2, 25.0),
            new MineDrop(Items.IRON_INGOT, 1, 1, 5.0),
            new MineDrop(Items.RAW_GOLD, 1, 2, 15.0),
            new MineDrop(Items.GOLD_INGOT, 1, 1, 3.0),
            new MineDrop(Items.RAW_COPPER, 2, 4, 25.0),
            new MineDrop(Items.COPPER_INGOT, 1, 2, 5.0),
            new MineDrop(Items.COAL, 1, 3, 30.0),
            new MineDrop(Items.DIAMOND, 1, 1, 0.5),
            new MineDrop(Items.AMETHYST_SHARD, 1, 2, 2.0),
            new MineDrop(Items.REDSTONE, 2, 4, 3.0),
            new MineDrop(Items.LAPIS_LAZULI, 2, 4, 3.0),
            new MineDrop(Items.EMERALD, 1, 1, 0.8),
            new MineDrop(Items.NETHERITE_SCRAP, 1, 1, 0.05)
    );

    private DungeonMineMobManager() {}

    public static void init() {
        // Entity goals are rebuilt when chunks load, so reattach the custom goal on every load.
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof Mob mob && isMineDungeonMob(mob)) ensureSpiderHostility(mob);
        });
    }

    /**
     * Replaces the vanilla loot table for the configured Mine mobs, but only in the
     * dungeon dimension. Called by the LivingEntity loot mixin at the exact drop point.
     *
     * @return true when vanilla loot should be cancelled.
     */
    public static boolean replaceDungeonLoot(Mob mob) {
        if (!isMineDungeonMob(mob)) return false;
        if (!(mob.level() instanceof ServerLevel level)) return true;

        var random = mob.getRandom();
        double dropMultiplier = Math.max(0.0, Math.min(1.0,
                com.nocodecrafter.mi_mod.config.ConfigManager.general().dungeonMineDropChanceMultiplier));
        for (MineDrop entry : MINE_DROPS) {
            if (random.nextDouble() * 100.0 >= entry.chancePercent() * dropMultiplier) continue;
            int count = entry.minCount()
                    + random.nextInt(entry.maxCount() - entry.minCount() + 1);
            ItemEntity drop = new ItemEntity(level, mob.getX(), mob.getY(), mob.getZ(),
                    new ItemStack(entry.item(), count));
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
        }
        return true;
    }

    /**
     * Called on entity load and immediately before the dungeon's own spawner inserts a mob.
     * The persistent scoreboard tag prevents reapplying multipliers when chunks reload.
     */
    public static void apply(Mob mob) {
        if (!mob.level().dimension().equals(DungeonManager.DUNGEONS)) return;
        ensureSpiderHostility(mob);
        var config = com.nocodecrafter.mi_mod.config.ConfigManager.general();
        double speedMultiplier = Math.max(0.1, config.dungeonMineSpeedMultiplier);
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(mineMovementSpeed(mob) * speedMultiplier);
        AttributeInstance followRange = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (followRange != null) followRange.setBaseValue(mineFollowRange(mob));

        if (mob.getTags().contains(APPLIED_TAG)) return;
        double baseHealth = baseHealth(mob);
        if (baseHealth <= 0.0) return;
        mob.addTag(APPLIED_TAG);

        double healthMultiplier = Math.max(0.1, config.dungeonMineHealthMultiplier);
        double damageMultiplier = Math.max(0.1, config.dungeonMineDamageMultiplier);
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            double target = baseHealth * healthMultiplier;
            health.setBaseValue(target);
            mob.setHealth((float) target);
        }
        AttributeInstance damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) {
            double targetDamage = mob.getType() == EntityType.CAVE_SPIDER ? 10.0 : damage.getBaseValue();
            damage.setBaseValue(targetDamage * damageMultiplier);
        }
        if (mob.getType() == EntityType.ZOMBIE || mob.getType() == EntityType.SKELETON) applyArmor(mob);
        else if (mob.getType() == EntityType.SPIDER) applySpiderEffects(mob);
    }

    private static void ensureSpiderHostility(Mob mob) {
        if (mob.getType() != EntityType.SPIDER && mob.getType() != EntityType.CAVE_SPIDER) return;
        if (!AGGRESSIVE_SPIDERS.add(mob)) return;
        // Priority 0 overrides the vanilla spider daylight check and acquires players at any light level.
        ((MobTargetSelectorAccessor) (Object) mob).mi_mod$getTargetSelector()
                .addGoal(0, new NearestAttackableTargetGoal<>(mob, Player.class, false));
    }

    private static double mineMovementSpeed(Mob mob) {
        if (mob.getType() == EntityType.ZOMBIE) return 0.18;
        if (mob.getType() == EntityType.SKELETON) return 0.32;
        if (mob.getType() == EntityType.CAVE_SPIDER) return 0.32;
        if (mob.getType() == EntityType.SPIDER) return 0.28;
        return mob.getAttribute(Attributes.MOVEMENT_SPEED) == null ? 0.1
                : mob.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue();
    }

    private static double mineFollowRange(Mob mob) {
        if (mob.getType() == EntityType.ZOMBIE) return 75.0;
        if (mob.getType() == EntityType.SKELETON) return 12.0;
        if (mob.getType() == EntityType.CAVE_SPIDER) return 25.0;
        if (mob.getType() == EntityType.SPIDER) return 20.0;
        return 16.0;
    }

    private static double baseHealth(Mob mob) {
        if (mob.getType() == EntityType.ZOMBIE || mob.getType() == EntityType.SKELETON) return 24.0;
        if (mob.getType() == EntityType.SPIDER) return 8.0;
        if (mob.getType() == EntityType.CAVE_SPIDER) return 2.0;
        return -1.0;
    }

    public static boolean isAllowedDungeonMob(Mob mob) {
        return mob.getType() == EntityType.ZOMBIE
                || mob.getType() == EntityType.SKELETON
                || mob.getType() == EntityType.SPIDER
                || mob.getType() == EntityType.CAVE_SPIDER;
    }

    private static boolean isMineDungeonMob(Mob mob) {
        return mob.level().dimension().equals(DungeonManager.DUNGEONS) && isAllowedDungeonMob(mob);
    }

    private static void applyArmor(Mob mob) {
        // Every zombie and skeleton in the Mine dungeon carries one of the specified pickaxes.
        Item pickaxe;
        int pickaxeRoll = mob.getRandom().nextInt(100);
        if (pickaxeRoll < 60) pickaxe = Items.WOODEN_PICKAXE;
        else if (pickaxeRoll < 90) pickaxe = Items.STONE_PICKAXE;
        else pickaxe = Items.IRON_PICKAXE;

        ItemStack tool = new ItemStack(pickaxe);
        int enchantRoll = mob.getRandom().nextInt(100);
        int sharpnessLevel = enchantRoll < 60 ? 0
                : enchantRoll < 85 ? 1
                : enchantRoll < 95 ? 2 : 3;
        if (sharpnessLevel > 0) applyEnchantment(mob, tool, "minecraft:sharpness", sharpnessLevel);
        mob.setItemSlot(EquipmentSlot.MAINHAND, tool);
        mob.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);

        // Helmet: leather 50%, chainmail 30%, iron 20%.
        int helmetRoll = mob.getRandom().nextInt(100);
        Item helmet = helmetRoll < 50 ? Items.LEATHER_HELMET
                : helmetRoll < 80 ? Items.CHAINMAIL_HELMET : Items.IRON_HELMET;
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(helmet));

        // Chestplate: none 84%, iron 15%, diamond with Thorns V 1%.
        int chestRoll = mob.getRandom().nextInt(100);
        ItemStack chest = ItemStack.EMPTY;
        if (chestRoll < 15) {
            chest = new ItemStack(Items.IRON_CHESTPLATE);
        } else if (chestRoll == 15) {
            chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
            applyEnchantment(mob, chest, "minecraft:thorns", 5);
        }
        mob.setItemSlot(EquipmentSlot.CHEST, chest);

        mob.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        mob.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0F);
    }

    private static void applyEnchantment(Mob mob, ItemStack stack, String enchantmentId, int level) {
        if (!(mob.level() instanceof ServerLevel serverLevel)) return;
        ResourceLocation id = ResourceLocation.tryParse(enchantmentId);
        if (id == null) return;
        var key = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.ENCHANTMENT, id);
        serverLevel.registryAccess().lookupOrThrow(
                net.minecraft.core.registries.Registries.ENCHANTMENT)
                .get(key).ifPresent(holder -> stack.enchant(holder, level));
    }

    /**
     * Each spider roll has a 70% stop chance and a 30% chance to add one random effect.
     * Speed, Resistance, and Strength remain in the pool and stack by amplifier.
     * Invisibility is removed from the pool after its first selection.
     */
    private static void applySpiderEffects(Mob mob) {
        List<String> available = new ArrayList<>(List.of(
                "speed", "invisibility", "resistance", "strength"));
        Map<String, Integer> levels = new HashMap<>();

        while (!available.isEmpty()) {
            if (mob.getRandom().nextDouble() < 0.70) break;

            int selectedIndex = mob.getRandom().nextInt(available.size());
            String selected = available.get(selectedIndex);
            levels.merge(selected, 1, Integer::sum);
            if ("invisibility".equals(selected)) available.remove(selectedIndex);
        }

        for (Map.Entry<String, Integer> effect : levels.entrySet()) {
            ResourceLocation id = ResourceLocation.withDefaultNamespace(effect.getKey());
            BuiltInRegistries.MOB_EFFECT.getHolder(id).ifPresent(holder ->
                    mob.addEffect(new MobEffectInstance(holder, MobEffectInstance.INFINITE_DURATION,
                            effect.getValue() - 1, false, false, false)));
        }
    }

    private record MineDrop(Item item, int minCount, int maxCount, double chancePercent) {}
}
