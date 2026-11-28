package com.nocodecrafter.mi_mod.config;

import java.util.ArrayList;
import java.util.List;

/** Data-driven definition for a special variant of an existing hostile mob. */
public class SpecialCreatureConfig {
    public String id = "stalker";
    public String displayName = "Acechador";
    public List<String> baseEntities = new ArrayList<>();
    public double weight = 1.0;
    public double healthMultiplier = 1.0;
    public double damageMultiplier = 1.0;
    public double speedMultiplier = 1.0;
    public double knockbackResistance = 0.0;
    public List<LevelConfig.EffectEntry> effects = new ArrayList<>();
    /** Optional built-in behavior: none, infected_aura, low_health_rage. */
    public String ability = "none";
}
