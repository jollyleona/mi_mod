package com.nocodecrafter.mi_mod.config;

import java.util.ArrayList;
import java.util.List;

/** levels.json: the ordered list of difficulty levels. */
public class LevelsFile {
    public String _info = "Lista de niveles de dificultad. Añade, quita o edita niveles libremente. Cada nivel empieza en 'startDay'. Lee LEEME.txt.";
    public List<LevelConfig> levels = new ArrayList<>();
    /** Migration marker for the first built-in special-creature unlocks. */
    public int creatureUnlocksVersion = 1;
    /** Version of the built-in Calma/Inicio stage preset. */
    public int stageSettingsVersion = 1;

    public static LevelsFile defaults() {
        LevelsFile f = new LevelsFile();
        f.levels.add(LevelConfig.of("Calma", "El mundo aún es amable; no se aplican modificaciones.", 0, "GREEN",
                1.0, 1.0, 1.0, 0.0, 20, true, ""));
        LevelConfig inicio = LevelConfig.of("Inicio", "Los primeros monstruos comienzan a presentar variaciones.", 10, "YELLOW",
                1.0, 1.0, 1.0, 0.0, 20, true, "");
        inicio.mobOverrides.put("minecraft:zombie", new LevelConfig.MobOverride(1.25, 1.0, 1.0));

        addSpawnEffect(inicio, "minecraft:zombie", 0.05, "minecraft:strength", 1);
        addSpawnEnchantment(inicio, "minecraft:skeleton", 0.20, "minecraft:bow", "minecraft:power", 1);
        addSpawnEnchantment(inicio, "minecraft:skeleton", 0.05, "minecraft:bow", "minecraft:power", 2);
        addSpawnItem(inicio, "minecraft:vindicator", 0.02, "minecraft:diamond_axe");
        addSpawnEffect(inicio, "minecraft:spider", 0.40, "minecraft:speed", 0);
        addSpawnEffect(inicio, "minecraft:cave_spider", 0.40, "minecraft:speed", 0);
        addSpawnEffect(inicio, "minecraft:enderman", 0.01, "minecraft:invisibility", 0);
        addSpawnEffect(inicio, "minecraft:creeper", 0.005, "minecraft:speed", 2);
        f.levels.add(inicio);

        LevelConfig peligro = LevelConfig.of("Peligro", "Las hordas crecen y golpean más fuerte.", 25, "PINK",
                1.5, 1.5, 1.1, 0.2, 20, true, "HARD",
                new LevelConfig.EffectEntry("minecraft:speed", 0));
        peligro.unlockedCreatures.addAll(List.of("armored", "infected"));
        f.levels.add(peligro);
        LevelConfig pesadilla = LevelConfig.of("Pesadilla", "Sin regeneración natural y con menos vida.", 40, "RED",
                2.0, 2.0, 1.15, 0.35, 16, false, "HARD",
                new LevelConfig.EffectEntry("minecraft:speed", 0),
                new LevelConfig.EffectEntry("minecraft:strength", 0));
        pesadilla.unlockedCreatures.add("frenzied");
        f.levels.add(pesadilla);
        f.levels.add(LevelConfig.of("Apocalipsis", "Solo los más preparados sobreviven.", 60, "PURPLE",
                3.0, 2.5, 1.25, 0.5, 12, false, "HARD",
                new LevelConfig.EffectEntry("minecraft:speed", 1),
                new LevelConfig.EffectEntry("minecraft:strength", 1),
                new LevelConfig.EffectEntry("minecraft:fire_resistance", 0)));
        return f;
    }

    private static void addSpawnEffect(LevelConfig level, String entity, double chance, String effect, int amplifier) {
        LevelConfig.SpawnModifier modifier = new LevelConfig.SpawnModifier();
        modifier.entity = entity;
        modifier.chance = chance;
        modifier.effect = effect;
        modifier.amplifier = amplifier;
        level.spawnModifiers.add(modifier);
    }

    private static void addSpawnItem(LevelConfig level, String entity, double chance, String item) {
        LevelConfig.SpawnModifier modifier = new LevelConfig.SpawnModifier();
        modifier.entity = entity;
        modifier.chance = chance;
        modifier.item = item;
        level.spawnModifiers.add(modifier);
    }

    private static void addSpawnEnchantment(LevelConfig level, String entity, double chance, String item,
                                             String enchantment, int enchantmentLevel) {
        LevelConfig.SpawnModifier modifier = new LevelConfig.SpawnModifier();
        modifier.entity = entity;
        modifier.chance = chance;
        modifier.item = item;
        modifier.enchantment = enchantment;
        modifier.enchantmentLevel = enchantmentLevel;
        level.spawnModifiers.add(modifier);
    }
}
