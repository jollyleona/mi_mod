package com.nocodecrafter.mi_mod.progression;

import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.config.LevelConfig;
import com.nocodecrafter.mi_mod.mechanics.PlayerMechanics;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import com.nocodecrafter.mi_mod.mechanics.SpecialCreatureManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;

import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.Map;

/** Computes the shared world day and the active difficulty level, applies world rules and the boss bar. */
public final class ProgressionManager {
    private static ServerBossEvent bossBar;
    private static int counter;

    private ProgressionManager() {}

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTING.register(ConfigManager::load);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            bossBar = new ServerBossEvent(Component.literal("Dificultad"), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
            refresh(server, true);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (bossBar != null) bossBar.removeAllPlayers();
            bossBar = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++counter < 20) return;
            counter = 0;
            refresh(server, false);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (bossBar != null) bossBar.removePlayer(handler.getPlayer());
        });
    }

    /** Day number with the speed multiplier, without the admin offset. */
    public static long baseDay(MinecraftServer server) {
        double speed = ConfigManager.general().progressionSpeed;
        long ticks = ProgressData.get(server).progressionClock.equals("worldtime") ? server.overworld().getGameTime() : server.overworld().getDayTime();
        return (long) Math.floor(ticks / 24000.0 * speed);
    }

    public static long currentDay(MinecraftServer server) {
        return Math.max(0, baseDay(server) + ProgressData.get(server).dayOffset);
    }

    public static int currentIndex(MinecraftServer server) {
        ProgressData data = ProgressData.get(server);
        if (!data.automaticProgression) {
            return Math.max(0, Math.min(data.manualLevelIndex, ConfigManager.levels().size() - 1));
        }
        return levelIndexForDay(currentDay(server));
    }

    public static int levelIndexForDay(long day) {
        List<LevelConfig> levels = ConfigManager.levels();
        int idx = 0;
        for (int i = 0; i < levels.size(); i++) {
            if (levels.get(i).startDay <= day) idx = i;
        }
        return idx;
    }

    public static LevelConfig currentLevel(MinecraftServer server) {
        return effectiveLevel(currentIndex(server));
    }

    /** Builds a cumulative snapshot without mutating the user-authored level definitions. */
    public static LevelConfig effectiveLevel(int index) {
        List<LevelConfig> levels = ConfigManager.levels();
        int end = Math.max(0, Math.min(index, levels.size() - 1));
        LevelConfig active = levels.get(end);
        LevelConfig result = new LevelConfig();
        result.name = active.name;
        result.description = active.description;
        result.startDay = active.startDay;
        result.color = active.color;
        result.mobHealthMultiplier = 1.0;
        result.mobDamageMultiplier = 1.0;
        result.mobSpeedMultiplier = 1.0;
        result.extraMobChance = 0.0;
        result.playerMaxHealth = Integer.MAX_VALUE;
        result.naturalRegeneration = true;
        result.worldDifficulty = "";

        Map<String, LevelConfig.EffectEntry> effects = new LinkedHashMap<>();
        for (int i = 0; i <= end; i++) {
            LevelConfig level = levels.get(i);
            result.mobHealthMultiplier = Math.max(result.mobHealthMultiplier, Math.max(0.0, level.mobHealthMultiplier));
            result.mobDamageMultiplier = Math.max(result.mobDamageMultiplier, Math.max(0.0, level.mobDamageMultiplier));
            result.mobSpeedMultiplier = Math.max(result.mobSpeedMultiplier, Math.max(0.0, level.mobSpeedMultiplier));
            result.extraMobChance = Math.max(result.extraMobChance, Math.max(0.0, Math.min(1.0, level.extraMobChance)));
            result.playerMaxHealth = Math.min(result.playerMaxHealth, Math.max(2, level.playerMaxHealth));
            result.naturalRegeneration &= level.naturalRegeneration;
            if (level.worldDifficulty != null && !level.worldDifficulty.isBlank()) {
                result.worldDifficulty = strongerDifficulty(result.worldDifficulty, level.worldDifficulty);
            }
            if (level.mobEffects != null) {
                for (LevelConfig.EffectEntry effect : level.mobEffects) {
                    if (effect == null || effect.effect == null || effect.effect.isBlank()) continue;
                    String key = effect.effect.trim();
                    LevelConfig.EffectEntry previous = effects.get(key);
                    if (previous == null || effect.amplifier > previous.amplifier) {
                        effects.put(key, new LevelConfig.EffectEntry(key, Math.max(0, effect.amplifier)));
                    }
                }
            }
            if (level.mobOverrides != null) result.mobOverrides.putAll(level.mobOverrides);
            if (level.spawnModifiers != null) result.spawnModifiers.addAll(level.spawnModifiers);
            appendUnique(result.unlockedMechanics, level.unlockedMechanics);
            appendUnique(result.unlockedCreatures, level.unlockedCreatures);
            appendUnique(result.unlockedEvents, level.unlockedEvents);
        }
        result.mobEffects = new ArrayList<>(effects.values());
        return result;
    }

    /** Query methods for future creature, event and mechanic systems. */
    public static boolean isMechanicUnlocked(MinecraftServer server, String id) {
        return currentLevel(server).unlockedMechanics.contains(id);
    }

    public static boolean isCreatureUnlocked(MinecraftServer server, String id) {
        return currentLevel(server).unlockedCreatures.contains(id);
    }

    public static boolean isEventUnlocked(MinecraftServer server, String id) {
        return currentLevel(server).unlockedEvents.contains(id);
    }

    private static void appendUnique(List<String> target, List<String> source) {
        if (source == null) return;
        for (String value : source) {
            if (value != null && !value.isBlank() && !target.contains(value)) target.add(value);
        }
    }

    private static String strongerDifficulty(String current, String candidate) {
        return difficultyRank(candidate) > difficultyRank(current) ? candidate.trim().toUpperCase(Locale.ROOT) : current;
    }

    private static int difficultyRank(String value) {
        try {
            return switch (Difficulty.valueOf(value.trim().toUpperCase(Locale.ROOT))) {
                case PEACEFUL -> 0;
                case EASY -> 1;
                case NORMAL -> 2;
                case HARD -> 3;
            };
        } catch (IllegalArgumentException ignored) {
            return -1;
        }
    }

    public static void setDay(MinecraftServer server, long day) {
        ProgressData data = ProgressData.get(server);
        data.dayOffset = day - baseDay(server);
        data.setDirty();
        refresh(server, false);
    }

    /** Changes the speed keeping the current day unchanged. */
    public static void setSpeed(MinecraftServer server, double speed) {
        long day = currentDay(server);
        ConfigManager.general().progressionSpeed = speed;
        ConfigManager.saveGeneral();
        setDay(server, day);
    }

    public static void refresh(MinecraftServer server, boolean force) {
        ProgressData data = ProgressData.get(server);
        long day = currentDay(server);
        int idx = currentIndex(server);
        LevelConfig lvl = effectiveLevel(idx);
        if (idx != data.lastLevel || force) {
            boolean announce = data.lastLevel != -1 && idx != data.lastLevel && ConfigManager.general().announceLevelChange;
            boolean up = idx > data.lastLevel;
            data.lastLevel = idx;
            data.setDirty();
            applyWorldRules(server, lvl);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) PlayerMechanics.apply(p, lvl);
            MobMechanics.refreshAll(server, lvl);
            SpecialCreatureManager.refreshAll(server);
            if (announce) announce(server, lvl, idx, up);
        }
        updateBossBar(server, data, day, idx);
    }

    private static void applyWorldRules(MinecraftServer server, LevelConfig lvl) {
        GeneralConfig.Mechanics m = ConfigManager.general().mechanics;
        if (m.naturalRegeneration) {
            server.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(lvl.naturalRegeneration, server);
        }
        if (m.worldDifficulty && !lvl.worldDifficulty.isBlank()) {
            try {
                Difficulty d = Difficulty.valueOf(lvl.worldDifficulty.trim().toUpperCase(Locale.ROOT));
                if (server.getWorldData().getDifficulty() != d) server.setDifficulty(d, true);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private static void announce(MinecraftServer server, LevelConfig lvl, int idx, boolean up) {
        ChatFormatting color = chatColor(lvl.color);
        Component title = Component.literal(lvl.name).withStyle(color, ChatFormatting.BOLD);
        Component sub = Component.literal(lvl.description).withStyle(ChatFormatting.GRAY);
        Component chat = Component.literal((up ? "⚠ La dificultad aumenta: " : "La dificultad cambia: "))
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(lvl.name + " (nivel " + (idx + 1) + ")").withStyle(color, ChatFormatting.BOLD))
                .append(Component.literal(lvl.description.isBlank() ? "" : " - " + lvl.description).withStyle(ChatFormatting.GRAY));
        server.getPlayerList().broadcastSystemMessage(chat, false);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitleTextPacket(title));
            p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
            p.playNotifySound(up ? SoundEvents.WITHER_SPAWN : SoundEvents.BEACON_DEACTIVATE, SoundSource.MASTER, 0.6f, 1.0f);
        }
    }

    private static void updateBossBar(MinecraftServer server, ProgressData data, long day, int idx) {
        if (bossBar == null) return;
        List<LevelConfig> levels = ConfigManager.levels();
        LevelConfig lvl = levels.get(idx);
        LevelConfig next = idx + 1 < levels.size() ? levels.get(idx + 1) : null;
        String text = lvl.name + " · Día " + day + (next != null ? " · siguiente nivel: día " + next.startDay : " · nivel máximo");
        bossBar.setName(Component.literal(text).withStyle(chatColor(lvl.color)));
        bossBar.setColor(barColor(lvl.color));
        float progress = 1.0f;
        if (next != null && next.startDay > lvl.startDay) {
            progress = (float) (day - lvl.startDay) / (float) (next.startDay - lvl.startDay);
        }
        bossBar.setProgress(Math.max(0f, Math.min(1f, progress)));
        boolean globalShow = ConfigManager.general().showBossBar;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean show = globalShow && !data.hudHidden.contains(p.getUUID());
            boolean has = bossBar.getPlayers().contains(p);
            if (show && !has) bossBar.addPlayer(p);
            else if (!show && has) bossBar.removePlayer(p);
        }
    }

    public static BossEvent.BossBarColor barColor(String name) {
        try {
            return BossEvent.BossBarColor.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return BossEvent.BossBarColor.WHITE;
        }
    }

    public static ChatFormatting chatColor(String name) {
        return switch (barColor(name)) {
            case PINK -> ChatFormatting.LIGHT_PURPLE;
            case BLUE -> ChatFormatting.BLUE;
            case RED -> ChatFormatting.RED;
            case GREEN -> ChatFormatting.GREEN;
            case YELLOW -> ChatFormatting.YELLOW;
            case PURPLE -> ChatFormatting.DARK_PURPLE;
            default -> ChatFormatting.WHITE;
        };
    }
}
