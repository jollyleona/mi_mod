package com.nocodecrafter.mi_mod.config;

import java.util.ArrayList;
import java.util.List;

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
