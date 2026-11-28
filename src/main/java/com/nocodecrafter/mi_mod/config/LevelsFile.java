package com.nocodecrafter.mi_mod.config;

import java.util.ArrayList;
import java.util.List;

/** levels.json: the ordered list of difficulty levels. */
public class LevelsFile {
    public String _info = "Lista de niveles de dificultad. Añade, quita o edita niveles libremente. Cada nivel empieza en 'startDay'. Lee LEEME.txt.";
    public List<LevelConfig> levels = new ArrayList<>();
    /** Migration marker for the first built-in special-creature unlocks. */
    public int creatureUnlocksVersion = 1;

    public static LevelsFile defaults() {
        LevelsFile f = new LevelsFile();
        f.levels.add(LevelConfig.of("Calma", "El mundo aún es amable.", 0, "GREEN",
                1.0, 1.0, 1.0, 0.0, 20, true, ""));
        LevelConfig inquietud = LevelConfig.of("Inquietud", "Los monstruos se vuelven más resistentes.", 10, "YELLOW",
                1.25, 1.2, 1.0, 0.1, 20, true, "NORMAL");
        inquietud.unlockedCreatures.add("stalker");
        f.levels.add(inquietud);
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
}
