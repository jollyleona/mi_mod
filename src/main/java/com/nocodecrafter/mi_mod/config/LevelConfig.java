package com.nocodecrafter.mi_mod.config;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/** One difficulty level inside levels.json. */
public class LevelConfig {
    public String name = "Nivel";
    public String description = "";
    public int startDay = 0;
    public String color = "WHITE";
    public double mobHealthMultiplier = 1.0;
    public double mobDamageMultiplier = 1.0;
    public double mobSpeedMultiplier = 1.0;
    public double extraMobChance = 0.0;
    public List<EffectEntry> mobEffects = new ArrayList<>();
    /** Per-entity multipliers; absent entries use the stage-wide values above. */
    public Map<String, MobOverride> mobOverrides = new LinkedHashMap<>();
    /** Mutually exclusive random modifiers rolled when a hostile mob first loads. */
    public List<SpawnModifier> spawnModifiers = new ArrayList<>();

    public static class MobOverride {
        public double healthMultiplier = 1.0;
        public double damageMultiplier = 1.0;
        public double speedMultiplier = 1.0;
        public MobOverride() {}
        public MobOverride(double health, double damage, double speed) {
            this.healthMultiplier = health; this.damageMultiplier = damage; this.speedMultiplier = speed;
        }
    }

    public static class SpawnModifier {
        public String entity = "";
        public double chance = 0.0;
        /** Optional potion effect, using a Minecraft registry ID. */
        public String effect = "";
        /** Minecraft amplifier: 0 = level I, 1 = level II, etc. */
        public int amplifier = 0;
        /** Optional equipment item registry ID. */
        public String item = "";
        /** Optional enchantment registry ID for the equipped item. */
        public String enchantment = "";
        public int enchantmentLevel = 0;
    }

    public int playerMaxHealth = 20;
    public boolean naturalRegeneration = true;
    public String worldDifficulty = "";

    /** Feature identifiers permanently unlocked at this level and all later levels. */
    public List<String> unlockedMechanics = new ArrayList<>();
    /** Entity identifiers or logical creature families unlocked at this level. */
    public List<String> unlockedCreatures = new ArrayList<>();
    /** Event identifiers unlocked at this level. */
    public List<String> unlockedEvents = new ArrayList<>();

    public static class EffectEntry {
        public String effect = "minecraft:speed";
        public int amplifier = 0;
        public EffectEntry() {}
        public EffectEntry(String effect, int amplifier) {
            this.effect = effect;
            this.amplifier = amplifier;
        }
    }

    public static LevelConfig of(String name, String description, int startDay, String color, double health, double damage,
                                 double speed, double extra, int playerHealth, boolean regen, String difficulty,
                                 EffectEntry... effects) {
        LevelConfig l = new LevelConfig();
        l.name = name;
        l.description = description;
        l.startDay = startDay;
        l.color = color;
        l.mobHealthMultiplier = health;
        l.mobDamageMultiplier = damage;
        l.mobSpeedMultiplier = speed;
        l.extraMobChance = extra;
        l.playerMaxHealth = playerHealth;
        l.naturalRegeneration = regen;
        l.worldDifficulty = difficulty;
        l.mobEffects = new ArrayList<>(List.of(effects));
        return l;
    }
}
