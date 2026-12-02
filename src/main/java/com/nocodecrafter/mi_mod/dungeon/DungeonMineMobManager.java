package com.nocodecrafter.mi_mod.dungeon;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies the dedicated Mine dungeon balance.
 * The manager is deliberately scoped to the mi_mod:dungeons dimension.
 */
public final class DungeonMineMobManager {
    private static final String APPLIED_TAG = "mi_mod_mine_dungeon_profile";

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
        LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
            var entity = context.getParamOrNull(LootContextParams.THIS_ENTITY);
            if (!(entity instanceof Mob mob) || !isMineDungeonMob(mob)) return;

            // Replace vanilla drops only for the four configured mobs inside the dungeon dimension.
            drops.clear();
            for (MineDrop entry : MINE_DROPS) {
                if (context.getRandom().nextDouble() * 100.0 >= entry.chancePercent()) continue;
                int count = entry.minCount()
                        + context.getRandom().nextInt(entry.maxCount() - entry.minCount() + 1);
                drops.add(new ItemStack(entry.item(), count));
            }
        });
    }

    /**
     * Called on entity load and immediately before the dungeon's own spawner inserts a mob.
     * The persistent scoreboard tag prevents reapplying multipliers when chunks reload.
     */
    public static void apply(Mob mob) {
        if (!mob.level().dimension().equals(DungeonManager.DUNGEONS)
                || mob.getTags().contains(APPLIED_TAG)) return;

        double baseHealth = baseHealth(mob);
        if (baseHealth <= 0.0) return;

        mob.addTag(APPLIED_TAG);
        var config = com.nocodecrafter.mi_mod.config.ConfigManager.general();
        double healthMultiplier = Math.max(0.1, config.dungeonMineHealthMultiplier);
        double damageMultiplier = Math.max(0.1, config.dungeonMineDamageMultiplier);
        double speedMultiplier = Math.max(0.1, config.dungeonMineSpeedMultiplier);

        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            double target = baseHealth * healthMultiplier;
            health.setBaseValue(target);
            mob.setHealth((float) target);
        }

        AttributeInstance damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) {
            double targetDamage = mob.getType() == EntityType.CAVE_SPIDER
                    ? 10.0 : damage.getBaseValue();
            damage.setBaseValue(targetDamage * damageMultiplier);
        }

        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(speed.getBaseValue() * speedMultiplier);

        if (mob.getType() == EntityType.ZOMBIE || mob.getType() == EntityType.SKELETON) {
            applyArmor(mob);
        } else if (mob.getType() == EntityType.SPIDER) {
            applySpiderEffects(mob);
        }
    }

    private static double baseHealth(Mob mob) {
        if (mob.getType() == EntityType.ZOMBIE || mob.getType() == EntityType.SKELETON) return 24.0;
        if (mob.getType() == EntityType.SPIDER) return 8.0;
        if (mob.getType() == EntityType.CAVE_SPIDER) return 2.0;
        return -1.0;
    }

    private static boolean isMineDungeonMob(Mob mob) {
        if (!mob.level().dimension().equals(DungeonManager.DUNGEONS)) return false;
        return mob.getType() == EntityType.ZOMBIE
                || mob.getType() == EntityType.SKELETON
                || mob.getType() == EntityType.SPIDER
                || mob.getType() == EntityType.CAVE_SPIDER;
    }

    private static void applyArmor(Mob mob) {
        // Do not allow default hand equipment to be carried over by naturally equipped spawns.
        mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        mob.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);

        int helmetRoll = mob.getRandom().nextInt(100);
        Item helmet = helmetRoll < 50 ? Items.LEATHER_HELMET
                : helmetRoll < 80 ? Items.CHAINMAIL_HELMET : Items.IRON_HELMET;
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(helmet));

        // 84% no chestplate, 15% iron, 1% diamond.
        int chestRoll = mob.getRandom().nextInt(100);
        ItemStack chest = ItemStack.EMPTY;
        if (chestRoll < 15) chest = new ItemStack(Items.IRON_CHESTPLATE);
        else if (chestRoll == 15) chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
        mob.setItemSlot(EquipmentSlot.CHEST, chest);

        mob.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        mob.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0F);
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
