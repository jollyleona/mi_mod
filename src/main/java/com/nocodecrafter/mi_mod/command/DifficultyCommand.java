package com.nocodecrafter.mi_mod.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.config.LevelConfig;
import com.nocodecrafter.mi_mod.permadeath.PermadeathManager;
import com.nocodecrafter.mi_mod.progression.ProgressData;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /mod: public player commands; /dm: operator-only administration. */
public final class DifficultyCommand {
    private DifficultyCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        // Public commands for regular players: read progression status and toggle their own HUD.
        d.register(Commands.literal("mod")
                .then(Commands.literal("stage").executes(DifficultyCommand::levels))
                .then(Commands.literal("hud").executes(DifficultyCommand::toggleHud)));

        // Administrative command tree: every /dm subcommand requires operator permission.
        d.register(Commands.literal("dm").requires(s -> s.hasPermission(2))
                .then(Commands.literal("stage").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("info").executes(ctx -> showStageInfo(ctx, ProgressionManager.currentIndex(ctx.getSource().getServer())))
                                .then(Commands.argument("indice", IntegerArgumentType.integer(0))
                                        .executes(ctx -> showStageInfo(ctx, IntegerArgumentType.getInteger(ctx, "indice")))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("indice", IntegerArgumentType.integer(0))
                                        .executes(DifficultyCommand::setStage)))
                        .then(Commands.literal("timelapse")
                                .then(Commands.literal("manual").executes(ctx -> setTimelapse(ctx, false, "days")))
                                .then(Commands.literal("automatic")
                                        .then(Commands.argument("clock", StringArgumentType.word())
                                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("days", "worldtime"), b))
                                                .executes(ctx -> {
                                                    String clock = StringArgumentType.getString(ctx, "clock").toLowerCase(Locale.ROOT);
                                                    if (!clock.equals("days") && !clock.equals("worldtime")) {
                                                        ctx.getSource().sendFailure(Component.literal("Opciones válidas: days, worldtime"));
                                                        return 0;
                                                    }
                                                    return setTimelapse(ctx, true, clock);
                                                })))))
                        .then(Commands.literal("settings")
                                .then(Commands.argument("indice", IntegerArgumentType.integer(0))
                                        .executes(ctx -> showStageInfo(ctx, IntegerArgumentType.getInteger(ctx, "indice")))
                                        .then(Commands.argument("campo", StringArgumentType.word())
                                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("nombre", "descripcion", "dia", "color", "vida", "danio", "velocidad", "extra", "vidaJugador", "regeneracion", "dificultad", "mecanicas", "criaturas", "eventos"), b))
                                                .then(Commands.argument("valor", StringArgumentType.word()).executes(DifficultyCommand::editLevel))))))
                .then(Commands.literal("recargar").requires(s -> s.hasPermission(2)).executes(DifficultyCommand::reload))
                .then(Commands.literal("reload").requires(s -> s.hasPermission(2)).executes(DifficultyCommand::reload))
                .then(Commands.literal("dia").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("dia", LongArgumentType.longArg(0)).executes(ctx -> {
                            long day = LongArgumentType.getLong(ctx, "dia");
                            ProgressionManager.setDay(ctx.getSource().getServer(), day);
                            ok(ctx, "Día de progresión fijado en " + day + ".");
                            return 1;
                        })))
                .then(Commands.literal("velocidad").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("valor", DoubleArgumentType.doubleArg(0, 100)).executes(ctx -> {
                            double v = DoubleArgumentType.getDouble(ctx, "valor");
                            ProgressionManager.setSpeed(ctx.getSource().getServer(), v);
                            ok(ctx, "Velocidad de progresión: x" + v + " (guardado en general.json).");
                            return 1;
                        })))
                .then(Commands.literal("mecanica").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("nombre", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(GeneralConfig.Mechanics.NAMES, b))
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "nombre");
                                    if (!GeneralConfig.Mechanics.NAMES.contains(name)) return unknownMechanic(ctx);
                                    ok(ctx, name + ": " + onOff(ConfigManager.general().mechanics.get(name)));
                                    return 1;
                                })
                                .then(Commands.argument("activa", BoolArgumentType.bool()).executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "nombre");
                                    boolean v = BoolArgumentType.getBool(ctx, "activa");
                                    if (!ConfigManager.general().mechanics.set(name, v)) return unknownMechanic(ctx);
                                    ConfigManager.saveGeneral();
                                    ProgressionManager.refresh(ctx.getSource().getServer(), true);
                                    ok(ctx, "Mecánica " + name + ": " + onOff(v) + " (guardado en general.json).");
                                    return 1;
                                }))))
                .then(Commands.literal("permadeath").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("on").executes(ctx -> setPermadeath(ctx, true)))
                        .then(Commands.literal("off").executes(ctx -> setPermadeath(ctx, false)))
                        .then(Commands.literal("vidas").then(Commands.argument("n", IntegerArgumentType.integer(1, 1000)).executes(ctx -> {
                            int n = IntegerArgumentType.getInteger(ctx, "n");
                            ConfigManager.general().permadeath.livesPerPlayer = n;
                            ConfigManager.saveGeneral();
                            ok(ctx, "Vidas por jugador: " + n + ".");
                            return 1;
                        })))
                        .then(Commands.literal("modo").then(Commands.argument("modo", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("SPECTATOR", "BAN"), b))
                                .executes(ctx -> {
                                    String mode = StringArgumentType.getString(ctx, "modo").toUpperCase(Locale.ROOT);
                                    if (!mode.equals("SPECTATOR") && !mode.equals("BAN")) {
                                        ctx.getSource().sendFailure(Component.literal("Modos válidos: SPECTATOR, BAN"));
                                        return 0;
                                    }
                                    ConfigManager.general().permadeath.mode = mode;
                                    ConfigManager.saveGeneral();
                                    ok(ctx, "Modo de Permadeath: " + mode + ".");
                                    return 1;
                                }))))
                .then(Commands.literal("revivir").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("jugadores", GameProfileArgument.gameProfile()).executes(ctx -> {
                            Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "jugadores");
                            for (GameProfile gp : profiles) PermadeathManager.revive(ctx.getSource().getServer(), gp);
                            ok(ctx, profiles.size() + " jugador(es) revivido(s).");
                            return profiles.size();
                        }))));
    }



    private static int setStage(CommandContext<CommandSourceStack> ctx) {
        int index = IntegerArgumentType.getInteger(ctx, "indice");
        List<LevelConfig> levels = ConfigManager.levels();
        if (index < 0 || index >= levels.size()) {
            ctx.getSource().sendFailure(Component.literal("Etapa fuera de rango. Usa un índice entre 0 y " + (levels.size() - 1) + "."));
            return 0;
        }
        ProgressData data = ProgressData.get(ctx.getSource().getServer());
        data.automaticProgression = false;
        data.manualLevelIndex = index;
        data.setDirty();
        ProgressionManager.refresh(ctx.getSource().getServer(), true);
        ok(ctx, "Etapa manual establecida: " + (index + 1) + " - " + levels.get(index).name + ".");
        return 1;
    }

    private static int setTimelapse(CommandContext<CommandSourceStack> ctx, boolean automatic, String clock) {
        ProgressData data = ProgressData.get(ctx.getSource().getServer());
        data.automaticProgression = automatic;
        if (automatic) data.progressionClock = clock;
        data.setDirty();
        ProgressionManager.refresh(ctx.getSource().getServer(), true);
        ok(ctx, automatic
                ? "Progresión automática activada. Reloj: " + (clock.equals("days") ? "días de Minecraft" : "tiempo total del mundo") + "."
                : "Progresión manual activada. Las etapas solo cambiarán con /dm stage set.");
        return 1;
    }

    private static int showStageInfo(CommandContext<CommandSourceStack> ctx, int index) {
        List<LevelConfig> levels = ConfigManager.levels();
        if (index < 0 || index >= levels.size()) {
            ctx.getSource().sendFailure(Component.literal("Etapa fuera de rango. Hay " + levels.size() + " etapas; usa índices de 0 a " + (levels.size() - 1) + "."));
            return 0;
        }
        LevelConfig l = levels.get(index);
        MutableComponent msg = Component.literal("=== Etapa " + (index + 1) + ": " + l.name + " ===\\n").withStyle(ChatFormatting.GOLD);
        msg.append(Component.literal("Descripción: " + l.description + "\\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Día de inicio: " + l.startDay + " · Color: " + l.color + "\\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal(String.format(Locale.ROOT, "Vida x%.2f · Daño x%.2f · Velocidad x%.2f · Extra %d%%\\n",
                l.mobHealthMultiplier, l.mobDamageMultiplier, l.mobSpeedMultiplier, Math.round(l.extraMobChance * 100))).withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Vida máxima jugador: " + l.playerMaxHealth + " · Regeneración: " + onOff(l.naturalRegeneration) + "\\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Dificultad: " + (l.worldDifficulty == null || l.worldDifficulty.isBlank() ? "sin cambios" : l.worldDifficulty) + "\\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Mecánicas: " + String.join(", ", l.unlockedMechanics) + "\\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Criaturas: " + String.join(", ", l.unlockedCreatures) + "\\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Eventos: " + String.join(", ", l.unlockedEvents)).withStyle(ChatFormatting.GRAY));
        ctx.getSource().sendSuccess(() -> msg, false);
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        ConfigManager.load(server);
        ProgressionManager.refresh(server, true);
        ok(ctx, "Configuración del mod recargada: " + ConfigManager.levels().size()
                + " niveles (niveles: " + ConfigManager.levelsSource()
                + ", general: " + ConfigManager.generalSource() + ").");
        return 1;
    }

    private static int resizeLevels(CommandContext<CommandSourceStack> ctx) {
        int requested = IntegerArgumentType.getInteger(ctx, "n");
        List<LevelConfig> levels = new java.util.ArrayList<>(ConfigManager.levels());
        int previous = levels.size();
        if (requested == previous) {
            ok(ctx, "La progresión ya tiene " + previous + " etapas.");
            return 1;
        }
        if (requested < previous) {
            levels.subList(requested, previous).clear();
        } else {
            while (levels.size() < requested) {
                LevelConfig previousLevel = levels.get(levels.size() - 1);
                LevelConfig next = copyLevel(previousLevel);
                int count = levels.size();
                int interval = count > 1
                        ? Math.max(5, previousLevel.startDay - levels.get(count - 2).startDay)
                        : 10;
                next.name = "Etapa " + (count + 1);
                next.description = "La amenaza aumenta.";
                next.startDay = previousLevel.startDay + interval;
                next.mobHealthMultiplier = Math.max(1.0, previousLevel.mobHealthMultiplier * 1.15);
                next.mobDamageMultiplier = Math.max(1.0, previousLevel.mobDamageMultiplier * 1.15);
                next.mobSpeedMultiplier = Math.max(1.0, previousLevel.mobSpeedMultiplier * 1.05);
                next.extraMobChance = Math.min(0.95, previousLevel.extraMobChance + 0.05);
                next.playerMaxHealth = Math.max(2, previousLevel.playerMaxHealth - 1);
                next.unlockedMechanics.clear();
                next.unlockedCreatures.clear();
                next.unlockedEvents.clear();
                levels.add(next);
            }
        }
        // Replace the active definitions and persist them.
        ConfigManager.replaceLevels(levels);
        ConfigManager.saveLevels();
        ProgressionManager.refresh(ctx.getSource().getServer(), true);
        ok(ctx, "Cantidad de etapas actualizada: " + requested + ". "
                + (requested > previous ? "Las nuevas etapas aumentan gradualmente la dificultad." : "Se han eliminado las últimas etapas."));
        return 1;
    }

    private static LevelConfig copyLevel(LevelConfig source) {
        LevelConfig copy = new LevelConfig();
        copy.name = source.name;
        copy.description = source.description;
        copy.startDay = source.startDay;
        copy.color = source.color;
        copy.mobHealthMultiplier = source.mobHealthMultiplier;
        copy.mobDamageMultiplier = source.mobDamageMultiplier;
        copy.mobSpeedMultiplier = source.mobSpeedMultiplier;
        copy.extraMobChance = source.extraMobChance;
        copy.playerMaxHealth = source.playerMaxHealth;
        copy.naturalRegeneration = source.naturalRegeneration;
        copy.worldDifficulty = source.worldDifficulty;
        if (source.mobEffects != null) {
            for (LevelConfig.EffectEntry effect : source.mobEffects) {
                if (effect != null) copy.mobEffects.add(new LevelConfig.EffectEntry(effect.effect, effect.amplifier));
            }
        }
        return copy;
    }

    private static int editLevel(CommandContext<CommandSourceStack> ctx) {
        int index = IntegerArgumentType.getInteger(ctx, "indice");
        String field = StringArgumentType.getString(ctx, "campo");
        String value = StringArgumentType.getString(ctx, "valor");
        List<LevelConfig> levels = ConfigManager.levels();
        if (index < 0 || index >= levels.size()) {
            ctx.getSource().sendFailure(Component.literal("Índice de nivel fuera de rango."));
            return 0;
        }
        LevelConfig level = levels.get(index);
        try {
            switch (field) {
                case "nombre" -> level.name = value.replace('_', ' ');
                case "descripcion" -> level.description = value.replace('_', ' ');
                case "dia" -> level.startDay = Math.max(0, Integer.parseInt(value));
                case "color" -> level.color = value.toUpperCase(Locale.ROOT);
                case "vida" -> level.mobHealthMultiplier = Math.max(0, Double.parseDouble(value));
                case "danio" -> level.mobDamageMultiplier = Math.max(0, Double.parseDouble(value));
                case "velocidad" -> level.mobSpeedMultiplier = Math.max(0, Double.parseDouble(value));
                case "extra" -> level.extraMobChance = Math.max(0, Math.min(1, Double.parseDouble(value)));
                case "vidaJugador" -> level.playerMaxHealth = Math.max(2, Integer.parseInt(value));
                case "regeneracion" -> level.naturalRegeneration = Boolean.parseBoolean(value);
                case "dificultad" -> level.worldDifficulty = value.equalsIgnoreCase("ninguna") ? "" : value.toUpperCase(Locale.ROOT);
                case "mecanicas" -> level.unlockedMechanics = parseIds(value);
                case "criaturas" -> level.unlockedCreatures = parseIds(value);
                case "eventos" -> level.unlockedEvents = parseIds(value);
                default -> {
                    ctx.getSource().sendFailure(Component.literal("Campo de nivel desconocido."));
                    return 0;
                }
            }
        } catch (NumberFormatException ex) {
            ctx.getSource().sendFailure(Component.literal("Valor numérico no válido."));
            return 0;
        }
        ConfigManager.saveLevels();
        ProgressionManager.refresh(ctx.getSource().getServer(), true);
        ok(ctx, "Nivel " + (index + 1) + " actualizado: " + field + ".");
        return 1;
    }

    private static List<String> parseIds(String value) {
        if (value.equals("-")) return new java.util.ArrayList<>();
        return new java.util.ArrayList<>(java.util.Arrays.stream(value.split(","))
                .map(String::trim).filter(v -> !v.isBlank()).distinct().toList());
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        long day = ProgressionManager.currentDay(server);
        int idx = ProgressionManager.levelIndexForDay(day);
        List<LevelConfig> levels = ConfigManager.levels();
        LevelConfig lvl = ProgressionManager.effectiveLevel(idx);
        GeneralConfig g = ConfigManager.general();
        MutableComponent msg = Component.literal("=== Dificultad progresiva ===\n").withStyle(ChatFormatting.GOLD);
        msg.append(Component.literal("Día: " + day + " (velocidad x" + g.progressionSpeed + ")\n").withStyle(ChatFormatting.WHITE));
        msg.append(Component.literal("Nivel " + (idx + 1) + "/" + levels.size() + ": ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(lvl.name).withStyle(ProgressionManager.chatColor(lvl.color), ChatFormatting.BOLD))
                .append(Component.literal(lvl.description.isBlank() ? "\n" : " - " + lvl.description + "\n").withStyle(ChatFormatting.GRAY));
        if (idx + 1 < levels.size()) {
            LevelConfig next = levels.get(idx + 1);
            msg.append(Component.literal("Siguiente: " + next.name + " en el día " + next.startDay
                    + " (faltan " + Math.max(0, next.startDay - day) + ")\n").withStyle(ChatFormatting.GRAY));
        }
        msg.append(Component.literal(String.format(Locale.ROOT, "Monstruos: vida x%.2f, daño x%.2f, velocidad x%.2f, extra %d%%\n",
                lvl.mobHealthMultiplier, lvl.mobDamageMultiplier, lvl.mobSpeedMultiplier, Math.round(lvl.extraMobChance * 100)))
                .withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Vida máxima de jugadores: " + lvl.playerMaxHealth + " · regeneración natural: "
                + onOff(lvl.naturalRegeneration) + "\n").withStyle(ChatFormatting.GRAY));
        GeneralConfig.Permadeath pd = g.permadeath;
        String pdText = "Permadeath: " + onOff(pd.enabled);
        if (pd.enabled) {
            pdText += " (" + pd.mode + ", " + pd.livesPerPlayer + " vida(s), desde el nivel " + (pd.minLevelToActivate + 1) + ")";
            ServerPlayer p = ctx.getSource().getPlayer();
            if (p != null) pdText += " · tus vidas: " + PermadeathManager.livesLeft(server, p.getUUID());
        }
        msg.append(Component.literal(pdText).withStyle(pd.enabled ? ChatFormatting.DARK_RED : ChatFormatting.GRAY));
        ctx.getSource().sendSuccess(() -> msg, false);
        return 1;
    }

    private static int levels(CommandContext<CommandSourceStack> ctx) {
        int current = ProgressionManager.currentIndex(ctx.getSource().getServer());
        List<LevelConfig> levels = ConfigManager.levels();
        MutableComponent msg = Component.literal("=== Niveles de dificultad ===").withStyle(ChatFormatting.GOLD);
        for (int i = 0; i < levels.size(); i++) {
            LevelConfig l = ProgressionManager.effectiveLevel(i);
            msg.append(Component.literal("\n" + (i == current ? "▶ " : "  ") + (i + 1) + ". ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(l.name).withStyle(ProgressionManager.chatColor(l.color)))
                    .append(Component.literal(" (día " + l.startDay + ")").withStyle(ChatFormatting.GRAY));
        }
        ctx.getSource().sendSuccess(() -> msg, false);
        return 1;
    }

    private static int toggleHud(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        MinecraftServer server = ctx.getSource().getServer();
        ProgressData data = ProgressData.get(server);
        UUID id = p.getUUID();
        boolean hidden = !data.hudHidden.remove(id);
        if (hidden) data.hudHidden.add(id);
        data.setDirty();
        ProgressionManager.refresh(server, false);
        ok(ctx, hidden ? "Barra de dificultad oculta." : "Barra de dificultad visible.");
        return 1;
    }

    private static int setPermadeath(CommandContext<CommandSourceStack> ctx, boolean on) {
        ConfigManager.general().permadeath.enabled = on;
        ConfigManager.saveGeneral();
        ok(ctx, "Permadeath " + onOff(on) + " (guardado en general.json).");
        return 1;
    }

    private static int unknownMechanic(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().sendFailure(Component.literal("Mecánica desconocida. Válidas: " + String.join(", ", GeneralConfig.Mechanics.NAMES)));
        return 0;
    }

    private static String onOff(boolean b) {
        return b ? "activado" : "desactivado";
    }

    private static void ok(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GREEN), true);
    }
}
