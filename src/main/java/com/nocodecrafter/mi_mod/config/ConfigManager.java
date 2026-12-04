package com.nocodecrafter.mi_mod.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nocodecrafter.mi_mod.MiModMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Loads config/mi_mod/general.json and levels.json (server config).
 * A world can override them with <world>/mi_mod/general.json or levels.json (world config, read only).
 */
public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static GeneralConfig general = new GeneralConfig();
    private static List<LevelConfig> levels = LevelsFile.defaults().levels;
    private static String levelsSource = "global";
    private static String generalSource = "global";
    private static Path activeLevelsPath;
    private static Path activeGeneralPath;
    private static List<SpecialCreatureConfig> specialCreatures = SpecialCreaturesFile.defaults().creatures;
    private static Path activeSpecialCreaturesPath;

    private ConfigManager() {}

    public static GeneralConfig general() { return general; }
    public static List<LevelConfig> levels() { return levels; }
    public static String levelsSource() { return levelsSource; }
    public static String generalSource() { return generalSource; }
    public static List<SpecialCreatureConfig> specialCreatures() { return specialCreatures; }

    public static Path globalDir() {
        return FabricLoader.getInstance().getConfigDir().resolve(MiModMod.MOD_ID);
    }

    public static void loadGlobal() {
        Path dir = globalDir();
        try {
            Files.createDirectories(dir);
        } catch (Exception e) {
            MiModMod.LOGGER.warn("[mi_mod] could not create config dir: {}", e.toString());
        }
        writeReadmeIfMissing(dir.resolve("LEEME.txt"));

        Path generalPath = dir.resolve("general.json");
        activeGeneralPath = generalPath;
        GeneralConfig g = read(generalPath, GeneralConfig.class);
        if (g == null) {
            g = new GeneralConfig();
            if (!Files.exists(generalPath)) write(generalPath, g);
        }
        general = sanitize(g);
        generalSource = "global";

        Path levelsPath = dir.resolve("levels.json");
        activeLevelsPath = levelsPath;
        LevelsFile lf = read(levelsPath, LevelsFile.class);
        if (lf == null) {
            lf = LevelsFile.defaults();
            if (!Files.exists(levelsPath)) write(levelsPath, lf);
        }
        boolean migrateCreatureUnlocks = lf.creatureUnlocksVersion < 1;
        boolean migrateStageSettings = lf.stageSettingsVersion < 1;
        if (migrateStageSettings) applyInitialStagePreset(lf);
        if (migrateStageSettings) {
            lf.stageSettingsVersion = 1;
            write(levelsPath, lf);
        }
        levels = sanitize(lf);
        if (migrateCreatureUnlocks) {
            applyDefaultCreatureUnlocks(levels);
            saveLevels();
        }
        levelsSource = "global";

        Path creaturesPath = dir.resolve("special_creatures.json");
        activeSpecialCreaturesPath = creaturesPath;
        SpecialCreaturesFile creaturesFile = read(creaturesPath, SpecialCreaturesFile.class);
        if (creaturesFile == null) {
            creaturesFile = SpecialCreaturesFile.defaults();
            if (!Files.exists(creaturesPath)) write(creaturesPath, creaturesFile);
        }
        specialCreatures = sanitizeCreatures(creaturesFile);
    }

    /** Global config plus per-world overrides. */
    public static void load(MinecraftServer server) {
        loadGlobal();
        Path worldDir = server.getWorldPath(LevelResource.ROOT).resolve(MiModMod.MOD_ID);
        Path wg = worldDir.resolve("general.json");
        if (Files.exists(wg)) {
            GeneralConfig g = read(wg, GeneralConfig.class);
            if (g != null) {
                general = sanitize(g);
                generalSource = "mundo";
                activeGeneralPath = wg;
            }
        }
        Path wc = worldDir.resolve("special_creatures.json");
        if (Files.exists(wc)) {
            SpecialCreaturesFile cf = read(wc, SpecialCreaturesFile.class);
            if (cf != null) { specialCreatures = sanitizeCreatures(cf); activeSpecialCreaturesPath = wc; }
        }
        Path wl = worldDir.resolve("levels.json");
        if (Files.exists(wl)) {
            LevelsFile lf = read(wl, LevelsFile.class);
            if (lf != null) {
                boolean migrateCreatureUnlocks = lf.creatureUnlocksVersion < 1;
                boolean migrateStageSettings = lf.stageSettingsVersion < 1;
                if (migrateStageSettings) applyInitialStagePreset(lf);
                if (migrateStageSettings) {
                    lf.stageSettingsVersion = 1;
                    write(wl, lf);
                }
                levels = sanitize(lf);
                levelsSource = "mundo";
                activeLevelsPath = wl;
                if (migrateCreatureUnlocks) {
                    applyDefaultCreatureUnlocks(levels);
                    saveLevels();
                }
            }
        }
        MiModMod.LOGGER.info("[mi_mod] config loaded: {} levels ({}), general ({})", levels.size(), levelsSource, generalSource);
    }

    /** Returns active and global Mine room bounds before their registrations are deleted. */
    public static List<GeneralConfig.DungeonRoomPoolEntry> getMineDungeonRoomTemplatesForReset() {
        List<GeneralConfig.DungeonRoomPoolEntry> result = new ArrayList<>();
        collectMineRoomEntries(general, result);

        Path globalPath = globalDir().resolve("general.json");
        if (activeGeneralPath == null || !activeGeneralPath.equals(globalPath)) {
            GeneralConfig globalConfig = read(globalPath, GeneralConfig.class);
            collectMineRoomEntries(globalConfig, result);
        }
        return List.copyOf(result);
    }

    /** Deletes Mine room registrations from the active config and global fallback, but not gate templates. */
    public static void clearMineDungeonRoomPools() {
        removeMineRoomEntries(general);
        saveGeneral();

        Path globalPath = globalDir().resolve("general.json");
        if (activeGeneralPath == null || !activeGeneralPath.equals(globalPath)) {
            GeneralConfig globalConfig = read(globalPath, GeneralConfig.class);
            if (globalConfig != null) {
                removeMineRoomEntries(globalConfig);
                write(globalPath, globalConfig);
            }
        }
    }

    private static void collectMineRoomEntries(GeneralConfig config,
                                               List<GeneralConfig.DungeonRoomPoolEntry> target) {
        if (config == null || config.dungeonRoomPools == null) return;
        for (Map.Entry<String, List<GeneralConfig.DungeonRoomPoolEntry>> entry :
                config.dungeonRoomPools.entrySet()) {
            if (!"mines".equalsIgnoreCase(entry.getKey()) || entry.getValue() == null) continue;
            for (GeneralConfig.DungeonRoomPoolEntry room : entry.getValue()) {
                if (room != null) target.add(room);
            }
        }
    }

    private static void removeMineRoomEntries(GeneralConfig config) {
        if (config == null || config.dungeonRoomPools == null) return;
        List<String> keys = config.dungeonRoomPools.keySet().stream()
                .filter(key -> "mines".equalsIgnoreCase(key)).toList();
        for (String key : keys) config.dungeonRoomPools.remove(key);
    }

    /** Saves the in-memory general config to the global file (used by admin commands). */
    public static void saveGeneral() {
        if (activeGeneralPath == null) activeGeneralPath = globalDir().resolve("general.json");
        write(activeGeneralPath, general);
    }

    public static void addSpecialCreature(SpecialCreatureConfig creature) {
        specialCreatures = new ArrayList<>(specialCreatures);
        specialCreatures.removeIf(existing -> existing.id.equalsIgnoreCase(creature.id));
        specialCreatures.add(creature);
        saveSpecialCreatures();
    }

    public static void saveSpecialCreatures() {
        if (activeSpecialCreaturesPath == null) activeSpecialCreaturesPath = globalDir().resolve("special_creatures.json");
        SpecialCreaturesFile file = new SpecialCreaturesFile();
        file.creatures = new ArrayList<>(specialCreatures);
        write(activeSpecialCreaturesPath, file);
    }

    /** Migrates existing worlds to the user-defined Calma and Inicio presets once. */
    private static void applyInitialStagePreset(LevelsFile file) {
        if (file.levels == null || file.levels.size() < 2) return;
        LevelConfig calma = file.levels.get(0);
        calma.name = "Calma";
        calma.startDay = 0;
        calma.mobHealthMultiplier = 1.0;
        calma.mobDamageMultiplier = 1.0;
        calma.mobSpeedMultiplier = 1.0;
        calma.extraMobChance = 0.0;
        if (calma.mobEffects == null) calma.mobEffects = new ArrayList<>();
        if (calma.mobOverrides == null) calma.mobOverrides = new java.util.LinkedHashMap<>();
        if (calma.spawnModifiers == null) calma.spawnModifiers = new ArrayList<>();
        calma.mobEffects.clear();
        calma.mobOverrides.clear();
        calma.spawnModifiers.clear();
        calma.worldDifficulty = "";

        LevelConfig inicio = file.levels.get(1);
        inicio.name = "Inicio";
        inicio.mobHealthMultiplier = 1.0;
        inicio.mobDamageMultiplier = 1.0;
        inicio.mobSpeedMultiplier = 1.0;
        inicio.extraMobChance = 0.0;
        if (inicio.mobEffects == null) inicio.mobEffects = new ArrayList<>();
        if (inicio.mobOverrides == null) inicio.mobOverrides = new java.util.LinkedHashMap<>();
        if (inicio.spawnModifiers == null) inicio.spawnModifiers = new ArrayList<>();
        inicio.mobEffects.clear();
        inicio.mobOverrides.clear();
        inicio.spawnModifiers.clear();
        inicio.worldDifficulty = "";
        inicio.mobOverrides.put("minecraft:zombie", new LevelConfig.MobOverride(1.25, 1.0, 1.0));
        addSpawnEffect(inicio, "minecraft:zombie", 0.05, "minecraft:strength", 1);
        addSpawnEffect(inicio, "minecraft:spider", 0.40, "minecraft:speed", 0);
        addSpawnEffect(inicio, "minecraft:cave_spider", 0.40, "minecraft:speed", 0);
        addSpawnEffect(inicio, "minecraft:enderman", 0.01, "minecraft:invisibility", 0);
        addSpawnEffect(inicio, "minecraft:creeper", 0.005, "minecraft:speed", 2);
    }

    private static void addSpawnEffect(LevelConfig level, String entity, double chance, String effect, int amplifier) {
        LevelConfig.SpawnModifier modifier = new LevelConfig.SpawnModifier();
        modifier.entity = entity;
        modifier.chance = chance;
        modifier.effect = effect;
        modifier.amplifier = amplifier;
        level.spawnModifiers.add(modifier);
    }

    private static void applyDefaultCreatureUnlocks(List<LevelConfig> levels) {
        for (LevelConfig level : levels) {
            if (!level.unlockedCreatures.isEmpty()) continue;
            if (level.startDay >= 40) level.unlockedCreatures.add("frenzied");
            else if (level.startDay >= 25) level.unlockedCreatures.addAll(List.of("armored", "infected"));
            else if (level.startDay >= 10) level.unlockedCreatures.add("stalker");
        }
    }

    private static List<SpecialCreatureConfig> sanitizeCreatures(SpecialCreaturesFile file) {
        List<SpecialCreatureConfig> result = new ArrayList<>();
        if (file.creatures != null) for (SpecialCreatureConfig c : file.creatures) {
            if (c == null || c.id == null || c.id.isBlank()) continue;
            if (c.displayName == null) c.displayName = c.id;
            if (c.baseEntities == null) c.baseEntities = new ArrayList<>();
            if (c.effects == null) c.effects = new ArrayList<>();
            if (c.ability == null) c.ability = "none";
            c.weight = Math.max(0.0, c.weight);
            c.healthMultiplier = Math.max(0.1, c.healthMultiplier);
            c.damageMultiplier = Math.max(0.1, c.damageMultiplier);
            c.speedMultiplier = Math.max(0.1, c.speedMultiplier);
            c.knockbackResistance = Math.max(0.0, Math.min(1.0, c.knockbackResistance));
            result.add(c);
        }
        return result.isEmpty() ? SpecialCreaturesFile.defaults().creatures : List.copyOf(result);
    }

    /** Replaces the active level definitions after validating and sorting them. */
    public static void replaceLevels(List<LevelConfig> newLevels) {
        LevelsFile file = new LevelsFile();
        file.levels = new ArrayList<>(newLevels);
        levels = sanitize(file);
    }

    /** Saves levels to the same file from which the active server configuration was loaded. */
    public static void saveLevels() {
        if (activeLevelsPath == null) activeLevelsPath = globalDir().resolve("levels.json");
        LevelsFile file = new LevelsFile();
        file.levels = new ArrayList<>(levels);
        levels = sanitize(file);
        file.levels = new ArrayList<>(levels);
        write(activeLevelsPath, file);
    }

    private static GeneralConfig sanitize(GeneralConfig g) {
        if (g.mechanics == null) g.mechanics = new GeneralConfig.Mechanics();
        if (g.permadeath == null) g.permadeath = new GeneralConfig.Permadeath();

        Map<String, Double> spawnChances = new LinkedHashMap<>();
        if (g.dungeonSpawnChancePercents != null) {
            for (var entry : g.dungeonSpawnChancePercents.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null
                        || !Double.isFinite(entry.getValue())) continue;
                spawnChances.put(entry.getKey().toLowerCase(Locale.ROOT),
                        Math.max(0.0, Math.min(100.0, entry.getValue())));
            }
        }
        spawnChances.putIfAbsent("mines", 25.0);
        g.dungeonSpawnChancePercents = spawnChances;

        Map<String, Integer> spawnRates = new LinkedHashMap<>();
        if (g.dungeonSpawnRatesMinutes != null) {
            for (var entry : g.dungeonSpawnRatesMinutes.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) continue;
                spawnRates.put(entry.getKey().toLowerCase(Locale.ROOT),
                        Math.max(1, Math.min(1440, entry.getValue())));
            }
        }
        spawnRates.putIfAbsent("mines", 10);
        g.dungeonSpawnRatesMinutes = spawnRates;
        if (g.excludedMobs == null) g.excludedMobs = new ArrayList<>();
        if (g.disabledMobSpawns == null) g.disabledMobSpawns = new ArrayList<>();
        if (g.scheduledMobModifiers == null) g.scheduledMobModifiers = new ArrayList<>();
        if (g.mobAttributeOverrides == null) g.mobAttributeOverrides = new java.util.LinkedHashMap<>();
        if (g.playerAttributeOverrides == null) g.playerAttributeOverrides = new java.util.LinkedHashMap<>();
        g.playerAttributeOverrides.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null);
        for (var overrides : g.playerAttributeOverrides.values()) overrides.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null || !Double.isFinite(entry.getValue()));
        g.mobAttributeOverrides.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null);
        for (var overrides : g.mobAttributeOverrides.values()) overrides.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null || !Double.isFinite(entry.getValue()));
        g.scheduledMobModifiers.removeIf(m -> m == null || m.id == null || m.id.isBlank() || m.mobs == null || m.mobs.isEmpty());
        for (var m : g.scheduledMobModifiers) {
            m.startDay = Math.max(0, m.startDay);
            if (m.endDay < -1) m.endDay = -1;
            m.healthMultiplier = Math.max(0.1, m.healthMultiplier);
            m.damageMultiplier = Math.max(0.1, m.damageMultiplier);
            m.speedMultiplier = Math.max(0.1, m.speedMultiplier);
            if (m.effect == null || m.effect.isBlank()) m.effect = "none";
            m.amplifier = Math.max(0, Math.min(10, m.amplifier));
        }
        if (g.progressionSpeed < 0) g.progressionSpeed = 0;
        if (g.permadeath.livesPerPlayer < 1) g.permadeath.livesPerPlayer = 1;
        if (g.permadeath.mode == null) g.permadeath.mode = "SPECTATOR";
        if (g.permadeath.eliminationMessage == null) g.permadeath.eliminationMessage = "{player} ha sido eliminado.";
        if (g.permadeath.lifeLostMessage == null) g.permadeath.lifeLostMessage = "Te quedan {lives} vidas.";
        return g;
    }

    private static List<LevelConfig> sanitize(LevelsFile lf) {
        List<LevelConfig> list = new ArrayList<>();
        if (lf.levels != null) {
            for (LevelConfig l : lf.levels) {
                if (l == null) continue;
                if (l.name == null) l.name = "Nivel " + (list.size() + 1);
                if (l.description == null) l.description = "";
                if (l.color == null) l.color = "WHITE";
                if (l.worldDifficulty == null) l.worldDifficulty = "";
                if (l.mobEffects == null) l.mobEffects = new ArrayList<>();
                if (l.mobOverrides == null) l.mobOverrides = new java.util.LinkedHashMap<>();
                if (l.spawnModifiers == null) l.spawnModifiers = new ArrayList<>();
                if (l.unlockedMechanics == null) l.unlockedMechanics = new ArrayList<>();
                if (l.unlockedCreatures == null) l.unlockedCreatures = new ArrayList<>();
                if (l.unlockedEvents == null) l.unlockedEvents = new ArrayList<>();
                if (l.startDay < 0) l.startDay = 0;
                list.add(l);
            }
        }
        if (list.isEmpty()) {
            MiModMod.LOGGER.warn("[mi_mod] levels.json has no levels, using defaults");
            list = LevelsFile.defaults().levels;
        }
        list.sort(Comparator.comparingInt(l -> l.startDay));
        return List.copyOf(list);
    }

    private static <T> T read(Path path, Class<T> cls) {
        if (!Files.exists(path)) return null;
        try {
            T value = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), cls);
            if (value == null) throw new IllegalStateException("empty file");
            return value;
        } catch (Exception e) {
            MiModMod.LOGGER.warn("[mi_mod] could not read {} ({}), using defaults", path.getFileName(), e.getMessage());
            return null;
        }
    }

    private static void write(Path path, Object value) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(value), StandardCharsets.UTF_8);
        } catch (Exception e) {
            MiModMod.LOGGER.warn("[mi_mod] could not write {}: {}", path.getFileName(), e.toString());
        }
    }

    private static void writeReadmeIfMissing(Path path) {
        if (Files.exists(path)) return;
        String text = """
                MI MOD - DIFICULTAD PROGRESIVA
                ==============================
                Archivos de esta carpeta (configuración del SERVIDOR, válida para todos sus mundos):
                  general.json  -> reglas globales, mecánicas activas y Permadeath
                  levels.json   -> lista de niveles de dificultad

                Configuración específica de un MUNDO: copia general.json y/o levels.json a
                  <carpeta del mundo>/mi_mod/
                y ese mundo usará esas copias en lugar de las de aquí.

                Tras editar, usa /dificultad recargar (o reinicia el mundo).

                general.json
                ------------
                progressionSpeed     Multiplicador de velocidad de los días (1.0 normal, 2.0 = cada día cuenta doble).
                announceLevelChange  Muestra título y mensaje al subir de nivel.
                showBossBar          Barra superior con el nivel y el día (cada jugador puede ocultarla con /dificultad hud).
                excludedMobs         Mobs a los que nunca se aplican cambios (ids como "minecraft:warden").
                mechanics            Interruptores de cada mecánica (true/false):
                  mobHealth            Multiplica la vida de los monstruos.
                  mobDamage            Multiplica el daño cuerpo a cuerpo de los monstruos.
                  mobSpeed             Multiplica la velocidad de los monstruos.
                  mobEffects           Efectos permanentes en los monstruos.
                  extraMobs            Probabilidad de que aparezca un monstruo extra junto a otro.
                  playerMaxHealth      Vida máxima de los jugadores según el nivel.
                  naturalRegeneration  Controla la regla de regeneración natural.
                  worldDifficulty      Cambia la dificultad del mundo (PEACEFUL, EASY, NORMAL, HARD).
                permadeath
                  enabled              true/false. Desactivado no afecta al resto del mod.
                  mode                 SPECTATOR (el eliminado pasa a espectador) o BAN (expulsado y vetado;
                                       en un mundo individual se usa SPECTATOR).
                  livesPerPlayer       Vidas antes de ser eliminado.
                  minLevelToActivate   Índice del nivel (0 = primero) desde el que cuentan las muertes.
                  broadcastDeath       Anuncia la eliminación a todos.
                  lightningOnDeath     Rayo decorativo al morir.
                  eliminationMessage   Texto; {player} se sustituye por el nombre.
                  lifeLostMessage      Texto; {lives} se sustituye por las vidas restantes.

                levels.json
                -----------
                Cada entrada de "levels" es un nivel. Puedes añadir o quitar los que quieras.
                  name                 Nombre del nivel.
                  description          Texto que se muestra al alcanzarlo.
                  startDay             Día en que empieza (se ordenan solos).
                  color                Color de la barra: PINK, BLUE, RED, GREEN, YELLOW, PURPLE, WHITE.
                  mobHealthMultiplier  Ej. 1.5 = +50 % de vida.
                  mobDamageMultiplier  Ej. 2.0 = doble de daño.
                  mobSpeedMultiplier   Ej. 1.1 = +10 % de velocidad.
                  extraMobChance       0.0 a 1.0, probabilidad de un monstruo extra.
                  mobEffects           Lista de {"effect": "minecraft:strength", "amplifier": 0}.
                  playerMaxHealth      Vida máxima de los jugadores (20 = 10 corazones).
                  naturalRegeneration  true/false.
                  worldDifficulty      "" (no cambiar), EASY, NORMAL o HARD.
                  unlockedMechanics    Identificadores de mecánicas nuevas que se desbloquean aquí.
                  unlockedCreatures    Identificadores de criaturas o familias que se desbloquean aquí.
                  unlockedEvents       Identificadores de eventos que se desbloquean aquí.

                ACUMULACIÓN:
                  Los multiplicadores son valores finales (no se multiplican entre niveles).
                  Se conserva el mayor multiplicador y la mayor probabilidad extra alcanzados.
                  Los efectos se acumulan; si se repite uno, prevalece su amplificador más alto.
                  La vida máxima del jugador conserva el valor más bajo alcanzado.
                  La regeneración natural permanece desactivada si algún nivel anterior la desactiva.
                  Los desbloqueos de mecánicas, criaturas y eventos se conservan en niveles posteriores.

                Comandos: /dificultad info | niveles | hud
                Administrador: /dificultad recargar | dia <n> | velocidad <x> | mecanica <nombre> <true/false>
                               /dificultad permadeath on|off|vidas <n>|modo <SPECTATOR/BAN> | revivir <jugador>
                """;
        try {
            Files.writeString(path, text, StandardCharsets.UTF_8);
        } catch (Exception e) {
            MiModMod.LOGGER.warn("[mi_mod] could not write LEEME.txt: {}", e.toString());
        }
    }
}
