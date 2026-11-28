package com.nocodecrafter.mi_mod.config;

import java.util.ArrayList;
import java.util.List;

/** Default catalogue of special vanilla-mob variants. */
public class SpecialCreaturesFile {
    public String _info = "Cada variante se desbloquea añadiendo su id a unlockedCreatures en levels.json. Los cambios requieren /dificultad recargar.";
    public List<SpecialCreatureConfig> creatures = new ArrayList<>();

    public static SpecialCreaturesFile defaults() {
        SpecialCreaturesFile file = new SpecialCreaturesFile();
        file.creatures.add(variant("stalker", "Acechador", List.of("minecraft:zombie", "minecraft:husk", "minecraft:drowned"), 0.12, 1.0, 1.0, 1.45, 0.0, "none"));
        file.creatures.add(variant("armored", "Blindado", List.of("minecraft:zombie", "minecraft:husk", "minecraft:skeleton"), 0.10, 2.0, 1.15, 0.85, 0.85, "none"));
        file.creatures.add(variant("infected", "Infectado", List.of("minecraft:zombie", "minecraft:drowned", "minecraft:cave_spider"), 0.10, 1.2, 1.0, 1.05, 0.0, "infected_aura"));
        file.creatures.add(variant("frenzied", "Frenético", List.of("minecraft:zombie", "minecraft:skeleton", "minecraft:spider"), 0.08, 1.25, 1.4, 1.3, 0.0, "low_health_rage"));
        return file;
    }

    private static SpecialCreatureConfig variant(String id, String name, List<String> entities, double weight,
                                                  double health, double damage, double speed, double knockback, String ability) {
        SpecialCreatureConfig c = new SpecialCreatureConfig();
        c.id = id; c.displayName = name; c.baseEntities = new ArrayList<>(entities); c.weight = weight;
        c.healthMultiplier = health; c.damageMultiplier = damage; c.speedMultiplier = speed;
        c.knockbackResistance = knockback; c.ability = ability;
        return c;
    }
}
