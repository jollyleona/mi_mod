package com.nocodecrafter.mi_mod.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** general.json: server-wide rules. Field names are the keys of the JSON file. */
public class GeneralConfig {
    public String _info = "Configuración general de Mi Mod. Lee LEEME.txt en esta carpeta para la explicación de cada opción. Tras editar usa /dificultad recargar.";
    public double progressionSpeed = 1.0;
    public boolean announceLevelChange = true;
    public boolean showBossBar = true;
    /** Entity IDs removed from natural biome spawn lists. Existing entities are never removed. */
    public List<String> disabledMobSpawns = new ArrayList<>();
    /** Administrator-scheduled temporary or permanent mob modifiers. */
    public List<ScheduledMobModifier> scheduledMobModifiers = new ArrayList<>();
    /** Direct base-attribute values applied to newly spawned mobs; key = entity ID. */
    public java.util.Map<String, java.util.Map<String, Double>> mobAttributeOverrides = new java.util.LinkedHashMap<>();
    /** Per-mob effects rolled independently on spawn; chance is a percentage from 0 to 100. */
    public java.util.Map<String, List<MobEffectOverride>> mobEffectOverrides = new java.util.LinkedHashMap<>();
    /** Per-mob explosion behavior, applied when that mob creates a vanilla Explosion. */
    public java.util.Map<String, MobExplosionSettings> mobExplosionOverrides = new java.util.LinkedHashMap<>();
    /** Per-mob AI stance: neutral (vanilla), aggressive (targets players) or passive (cannot attack). */
    public java.util.Map<String, String> mobAggressionOverrides = new java.util.LinkedHashMap<>();
    /** Named spawn variants, each replacing a percentage of the matching base mob's spawns. */
    public List<MobVariationEntry> mobVariations = new ArrayList<>();
    /** Direct base-attribute values for players; keys are UUIDs or the global key "everyone". */
    public java.util.Map<String, java.util.Map<String, Double>> playerAttributeOverrides = new java.util.LinkedHashMap<>();
    public List<String> excludedMobs = new ArrayList<>(List.of(
            "minecraft:ender_dragon", "minecraft:wither", "minecraft:elder_guardian", "minecraft:warden"));
    public Mechanics mechanics = new Mechanics();
    public Permadeath permadeath = new Permadeath();
    /** Master switch for automatic public dungeon entrances. */
    public boolean dungeonRandomSpawnEnabled = true;
    /** Per-player spawn chance, rolled independently for each eligible player and dungeon. */
    public Map<String, Double> dungeonSpawnChancePercents = new LinkedHashMap<>(Map.of("mines", 25.0));
    /** Server-time interval between spawn attempts for each dungeon, in minutes. */
    public Map<String, Integer> dungeonSpawnRatesMinutes = new LinkedHashMap<>(Map.of("mines", 10));
    /** Epoch-millisecond cooldowns keyed by player UUID and item registry ID. */
    public Map<String, Long> dungeonItemSpawnCooldownsUntilEpochMillis = new LinkedHashMap<>();
    /** Legacy config value retained for backwards compatibility; there is no longer a global instance cap. */
    @Deprecated public int dungeonMaxActive = 3;
    /** If true, players are temporarily switched to Adventure inside dungeons. Default false preserves their entry game mode. */
    public boolean dungeonForceAdventureMode = false;
    /** Mine dungeon balance is independent of the overworld difficulty progression. */
    public double dungeonMineHealthMultiplier = 1.0;
    public double dungeonMineDamageMultiplier = 1.0;
    public double dungeonMineSpeedMultiplier = 1.0;
    public int dungeonMineMobCount = 1;
    /** Relative chance multiplier for Mine enemy drops: 0.8 turns 50% into 40%. */
    public double dungeonMineDropChanceMultiplier = 0.8;
    /** Per-dungeon generated room count range (inclusive). */
    public Map<String, Integer> dungeonRoomCountMin = new LinkedHashMap<>(Map.of("mines", 12));
    public Map<String, Integer> dungeonRoomCountMax = new LinkedHashMap<>(Map.of("mines", 20));
    /** Per-dungeon open corridor length range between room walls (inclusive). */
    public Map<String, Integer> dungeonCorridorLengthMin = new LinkedHashMap<>(Map.of("mines", 7));
    public Map<String, Integer> dungeonCorridorLengthMax = new LinkedHashMap<>(Map.of("mines", 22));
    /** Weighted room-template pools, keyed by dungeon id (e.g. "mines"). */
    public java.util.Map<String, List<DungeonRoomPoolEntry>> dungeonRoomPools = new java.util.LinkedHashMap<>();
    /** Weighted build templates for surface dungeon gates; entries are copied from the Mirror dimension. */
    public List<DungeonGatePoolEntry> dungeonGatePools = new ArrayList<>();
    /** Independent per-item chance tables for mine barrels and chests. */
    public List<DungeonLootEntry> dungeonMineBarrelLoot = new ArrayList<>(List.of(
            new DungeonLootEntry("minecraft:baked_potato", 2, 8, 40.0),
            new DungeonLootEntry("minecraft:raw_iron", 1, 4, 30.0),
            new DungeonLootEntry("minecraft:raw_gold", 1, 2, 20.0),
            new DungeonLootEntry("minecraft:diamond", 1, 1, 5.0),
            new DungeonLootEntry("minecraft:iron_pickaxe", 1, 1, 5.0),
            new DungeonLootEntry("minecraft:chicken", 2, 4, 30.0),
            new DungeonLootEntry("minecraft:string", 1, 3, 70.0),
            new DungeonLootEntry("minecraft:cobweb", 1, 3, 75.0),
            new DungeonLootEntry("minecraft:coal", 1, 5, 35.0),
            new DungeonLootEntry("minecraft:bread", 1, 6, 45.0),
            new DungeonLootEntry("minecraft:name_tag", 1, 1, 2.0),
            new DungeonLootEntry("minecraft:iron_nugget", 5, 16, 50.0),
            new DungeonLootEntry("minecraft:spider_eye", 2, 3, 30.0),
            new DungeonLootEntry("minecraft:experience_bottle", 1, 3, 15.0),
            new DungeonLootEntry("minecraft:amethyst_shard", 1, 4, 15.0),
            new DungeonLootEntry("minecraft:golden_carrot", 1, 2, 5.0),
            new DungeonLootEntry("minecraft:raw_copper", 3, 12, 50.0)
    ));
    public List<DungeonLootEntry> dungeonMineChestLoot = new ArrayList<>(List.of(
            new DungeonLootEntry("minecraft:baked_potato", 4, 15, 80.0),
            new DungeonLootEntry("minecraft:raw_iron", 1, 7, 40.0),
            new DungeonLootEntry("minecraft:iron_ingot", 1, 3, 15.0),
            new DungeonLootEntry("minecraft:raw_gold", 1, 4, 35.0),
            new DungeonLootEntry("minecraft:gold_ingot", 1, 2, 15.0),
            new DungeonLootEntry("minecraft:diamond", 1, 2, 10.0),
            new DungeonLootEntry("minecraft:iron_pickaxe", 1, 1, 1.0, "minecraft:efficiency:8"),
            new DungeonLootEntry("minecraft:string", 1, 5, 55.0),
            new DungeonLootEntry("minecraft:leather", 1, 5, 55.0),
            new DungeonLootEntry("minecraft:coal_block", 1, 2, 25.0),
            new DungeonLootEntry("minecraft:golden_apple", 1, 1, 15.0),
            new DungeonLootEntry("minecraft:name_tag", 1, 1, 5.0),
            new DungeonLootEntry("minecraft:enchanted_golden_apple", 1, 1, 2.5),
            new DungeonLootEntry("minecraft:spider_eye", 2, 5, 30.0),
            new DungeonLootEntry("minecraft:fermented_spider_eye", 1, 2, 5.0),
            new DungeonLootEntry("minecraft:experience_bottle", 1, 5, 20.0),
            new DungeonLootEntry("minecraft:amethyst_shard", 2, 8, 20.0),
            new DungeonLootEntry("minecraft:golden_carrot", 3, 6, 7.5),
            new DungeonLootEntry("minecraft:raw_copper", 5, 18, 60.0),
            new DungeonLootEntry("minecraft:copper_ingot", 1, 9, 30.0),
            new DungeonLootEntry("minecraft:emerald", 1, 2, 10.0),
            new DungeonLootEntry("minecraft:lapis_lazuli", 10, 25, 20.0),
            new DungeonLootEntry("minecraft:redstone", 6, 30, 20.0)
    ));

    /** Weighted conversion table for the creative-only mine ore marker block. Weights are percentages. */
    public List<OreConversionEntry> dungeonMineOreConversions = new ArrayList<>(List.of(
            new OreConversionEntry("minecraft:coal_ore", 25.0),
            new OreConversionEntry("minecraft:copper_ore", 22.0),
            new OreConversionEntry("minecraft:iron_ore", 15.0),
            new OreConversionEntry("minecraft:lapis_ore", 10.0),
            new OreConversionEntry("minecraft:redstone_ore", 10.0),
            new OreConversionEntry("minecraft:gold_ore", 8.0),
            new OreConversionEntry("minecraft:emerald_ore", 5.0),
            new OreConversionEntry("minecraft:diamond_ore", 4.0),
            new OreConversionEntry("minecraft:ancient_debris", 1.0)
    ));

    public static class OreConversionEntry {
        public String block = "minecraft:coal_ore";
        public double chancePercent = 0.0;
        public OreConversionEntry() {}
        public OreConversionEntry(String block, double chancePercent) {
            this.block = block;
            this.chancePercent = chancePercent;
        }
    }

    /** One editable room template inside a dungeon's weighted generation pool. */
    public static class DungeonRoomPoolEntry {
        public String id = "";
        public String displayName = "";
        /** enemy, crossroads, corridor, parkour, ore or custom. */
        public String category = "custom";
        public int minX, minY, minZ, maxX, maxY, maxZ;
        /** Relative selection weight; 0 disables this room. Higher values are selected more often. */
        public double weight = -1.0;
        /** Legacy JSON alias retained so existing world configs migrate without losing their values. */
        @Deprecated public double chancePercent = -1.0;

        public DungeonRoomPoolEntry() {}
        public DungeonRoomPoolEntry(String id, String displayName, String category,
                                    int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                                    double weight) {
            this.id=id; this.displayName=displayName; this.category=category;
            this.minX=minX; this.minY=minY; this.minZ=minZ;
            this.maxX=maxX; this.maxY=maxY; this.maxZ=maxZ;
            this.weight=weight; this.chancePercent=weight;
        }
    }

    /** One independently editable portal-gate template copied from the Mirror dimension. */
    public static class DungeonGatePoolEntry {
        public String id = "";
        public String displayName = "";
        public int minX, minY, minZ, maxX, maxY, maxZ;
        /** Absolute selection probability for this gate, from 0 to 100. */
        public double chancePercent = -1.0;
        /** Legacy relative weight retained only to migrate existing config files. */
        @Deprecated public double weight = -1.0;
        /** Block registry ID whose positions act as the touch/teleport trigger in the copied gate. */
        public String teleportBlock = "minecraft:sea_lantern";

        public DungeonGatePoolEntry() {}
        public DungeonGatePoolEntry(String id, String displayName,
                                    int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                                    double weight, String teleportBlock) {
            this.id=id; this.displayName=displayName;
            this.minX=minX; this.minY=minY; this.minZ=minZ;
            this.maxX=maxX; this.maxY=maxY; this.maxZ=maxZ;
            this.chancePercent=weight; this.weight=weight; this.teleportBlock=teleportBlock;
        }
    }

    /** One independently rolled entry in a dungeon container loot table. */
    public static class DungeonLootEntry {
        public String item = "minecraft:coal";
        public int minCount = 1;
        public int maxCount = 1;
        /** Percentage chance for this entry to appear, independently of other entries. */
        public double chancePercent = 0.0;
        /** Optional enchantment in the form minecraft:efficiency:8. */
        public String enchantment = "";

        public DungeonLootEntry() {}
        public DungeonLootEntry(String item, int minCount, int maxCount, double chancePercent) {
            this(item, minCount, maxCount, chancePercent, "");
        }
        public DungeonLootEntry(String item, int minCount, int maxCount, double chancePercent, String enchantment) {
            this.item = item;
            this.minCount = minCount;
            this.maxCount = maxCount;
            this.chancePercent = chancePercent;
            this.enchantment = enchantment;
        }
    }


    public static class MobEffectOverride {
        public String effect = "";
        /** Potion amplifier: 0 = level I, 1 = level II, etc. */
        public int amplifier = 0;
        /** Independent spawn probability, from 0 to 100. */
        public double chance = 0.0;

        public MobEffectOverride() {}
        public MobEffectOverride(String effect, int amplifier, double chance) {
            this.effect = effect;
            this.amplifier = amplifier;
            this.chance = chance;
        }
    }

    /** A named appearance/configuration of an existing mob type. */
    public static class MobVariationEntry {
        public String id = "";
        public String baseMob = "minecraft:zombie";
        public String name = "";
        /** Short command alias, e.g. creeper_infernal. */
        public String shortcut = "";
        /** Percentage of the base mob's spawns assigned to this variant. All variants for a base mob total at most 100. */
        public double chancePercent = 0.0;
        public MobVariationEntry() {}
        public MobVariationEntry(String id, String baseMob, String name, double chancePercent) {
            this.id=id; this.baseMob=baseMob; this.name=name; this.chancePercent=chancePercent;
        }
    }

    public static class MobExplosionSettings {
        public int radius = 3;
        public double power = 1.0;
        public int fuse = 30;
        public boolean blockDamage = true;
        public boolean entityDamage = true;
        public double knockback = 1.0;
        public boolean fire = false;
    }

    public static class Mechanics {
        public static final List<String> NAMES = List.of(
                "mobHealth", "mobDamage", "mobSpeed", "mobEffects", "extraMobs",
                "playerMaxHealth", "naturalRegeneration", "worldDifficulty");

        public boolean mobHealth = true;
        public boolean mobDamage = true;
        public boolean mobSpeed = true;
        public boolean mobEffects = true;
        public boolean extraMobs = true;
        public boolean playerMaxHealth = true;
        public boolean naturalRegeneration = true;
        public boolean worldDifficulty = true;

        public boolean set(String name, boolean value) {
            switch (name) {
                case "mobHealth" -> mobHealth = value;
                case "mobDamage" -> mobDamage = value;
                case "mobSpeed" -> mobSpeed = value;
                case "mobEffects" -> mobEffects = value;
                case "extraMobs" -> extraMobs = value;
                case "playerMaxHealth" -> playerMaxHealth = value;
                case "naturalRegeneration" -> naturalRegeneration = value;
                case "worldDifficulty" -> worldDifficulty = value;
                default -> { return false; }
            }
            return true;
        }

        public boolean get(String name) {
            return switch (name) {
                case "mobHealth" -> mobHealth;
                case "mobDamage" -> mobDamage;
                case "mobSpeed" -> mobSpeed;
                case "mobEffects" -> mobEffects;
                case "extraMobs" -> extraMobs;
                case "playerMaxHealth" -> playerMaxHealth;
                case "naturalRegeneration" -> naturalRegeneration;
                case "worldDifficulty" -> worldDifficulty;
                default -> false;
            };
        }
    }

    public static class Permadeath {
        public boolean enabled = false;
        public String mode = "SPECTATOR";
        public int livesPerPlayer = 1;
        public int minLevelToActivate = 0;
        public boolean broadcastDeath = true;
        public boolean lightningOnDeath = true;
        public String eliminationMessage = "☠ {player} ha sido eliminado para siempre.";
        public String lifeLostMessage = "Has perdido una vida. Te quedan {lives}.";
    }
}
