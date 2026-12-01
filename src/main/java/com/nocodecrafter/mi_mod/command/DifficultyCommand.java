package com.nocodecrafter.mi_mod.command;

import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.config.LevelConfig;
import com.nocodecrafter.mi_mod.config.SpecialCreatureConfig;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import com.nocodecrafter.mi_mod.permadeath.PermadeathManager;
import com.nocodecrafter.mi_mod.progression.ProgressData;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import com.nocodecrafter.mi_mod.network.StageEditorPayload;
import com.nocodecrafter.mi_mod.network.MobSelectorPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;
import java.util.UUID;

/** /mod: public player commands; /dm: operator-only administration. */
public final class DifficultyCommand {
    private static final Map<UUID, String> SELECTED_MOBS = new HashMap<>();
    private DifficultyCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("mod").then(Commands.literal("stage")
                .executes(DifficultyCommand::levels)
                .then(Commands.argument("index", IntegerArgumentType.integer(0)).executes(ctx -> {
                    int index = IntegerArgumentType.getInteger(ctx, "index");
                    int current = ProgressionManager.currentIndex(ctx.getSource().getServer());
                    if (index > current) {
                        ctx.getSource().sendFailure(Component.literal("That stage has not been unlocked yet."));
                        return 0;
                    }
                    return showStageInfo(ctx, index);
                })))
                .then(Commands.literal("hud").executes(DifficultyCommand::toggleHud)));
        d.register(Commands.literal("dm").requires(s -> s.hasPermission(2))
                .then(stageCommand())
                .then(mobsCommand())
                .then(mobCommand())
                .then(creatureCommand())
                .then(scheduleCommand())
                .then(Commands.literal("day")
                    .then(Commands.literal("set").then(Commands.argument("day", LongArgumentType.longArg(0)).executes(ctx -> {
                        long day = LongArgumentType.getLong(ctx, "day"); ProgressionManager.setDay(ctx.getSource().getServer(), day);
                        ok(ctx, "Progression day set to " + day + "."); return 1;
                    })))
                    .then(Commands.literal("progress")
                        .then(Commands.literal("add").then(Commands.argument("amount", LongArgumentType.longArg(0)).executes(ctx -> {
                            long day = ProgressionManager.currentDay(ctx.getSource().getServer()) + LongArgumentType.getLong(ctx, "amount");
                            ProgressionManager.setDay(ctx.getSource().getServer(), day); ok(ctx, "Current day: " + day + "."); return 1;
                        })))
                        .then(Commands.literal("remove").then(Commands.argument("amount", LongArgumentType.longArg(0)).executes(ctx -> {
                            long day = Math.max(0, ProgressionManager.currentDay(ctx.getSource().getServer()) - LongArgumentType.getLong(ctx, "amount"));
                            ProgressionManager.setDay(ctx.getSource().getServer(), day); ok(ctx, "Current day: " + day + "."); return 1;
                        }))))
                    .then(Commands.literal("check").executes(ctx -> {
                        ok(ctx, "Current progression day: " + ProgressionManager.currentDay(ctx.getSource().getServer()) + "."); return 1;
                    })))
                .then(Commands.literal("permadeath")
                    .then(Commands.literal("on").executes(ctx -> setPermadeath(ctx, true)))
                    .then(Commands.literal("off").executes(ctx -> setPermadeath(ctx, false)))
                    .then(Commands.literal("lives").then(Commands.argument("amount", IntegerArgumentType.integer(1, 1000)).executes(ctx -> {
                        int n = IntegerArgumentType.getInteger(ctx, "amount"); ConfigManager.general().permadeath.livesPerPlayer = n;
                        ConfigManager.saveGeneral(); ok(ctx, "Default lives per player: " + n + "."); return 1;
                    })))
                    .then(Commands.literal("mode").then(Commands.argument("mode", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(List.of("SPECTATOR", "BAN"), builder))
                        .executes(ctx -> {
                            String mode = StringArgumentType.getString(ctx, "mode").toUpperCase(Locale.ROOT);
                            if (!mode.equals("SPECTATOR") && !mode.equals("BAN")) { ctx.getSource().sendFailure(Component.literal("Valid modes: SPECTATOR, BAN")); return 0; }
                            ConfigManager.general().permadeath.mode = mode; ConfigManager.saveGeneral(); ok(ctx, "Permadeath mode: " + mode + "."); return 1;
                        }))))
                .then(Commands.literal("life").then(Commands.argument("player", GameProfileArgument.gameProfile())
                    .then(Commands.literal("revive").executes(ctx -> {
                        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
                        for (GameProfile gp : profiles) PermadeathManager.revive(ctx.getSource().getServer(), gp);
                        ok(ctx, "Revived " + profiles.size() + " player(s)."); return profiles.size();
                    }))
                    .then(Commands.literal("set").then(Commands.argument("amount", IntegerArgumentType.integer(0, 1000)).executes(ctx -> {
                        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player"); int n = IntegerArgumentType.getInteger(ctx, "amount");
                        for (GameProfile gp : profiles) PermadeathManager.setLives(ctx.getSource().getServer(), gp, n);
                        ok(ctx, "Set remaining lives to " + n + " for " + profiles.size() + " player(s)."); return profiles.size();
                    })))
                    .then(Commands.literal("add").then(Commands.argument("amount", IntegerArgumentType.integer(0, 1000)).executes(ctx -> {
                        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player"); int n = IntegerArgumentType.getInteger(ctx, "amount");
                        for (GameProfile gp : profiles) PermadeathManager.addLives(ctx.getSource().getServer(), gp, n);
                        ok(ctx, "Added lives for " + profiles.size() + " player(s)."); return profiles.size();
                    }))))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> stageCommand() {
        return Commands.literal("stage").requires(s -> s.hasPermission(2))
                .then(Commands.literal("info")
                        .executes(ctx -> showStageInfo(ctx, ProgressionManager.currentIndex(ctx.getSource().getServer())))
                        .then(Commands.argument("indice", IntegerArgumentType.integer(0))
                                .executes(ctx -> showStageInfo(ctx, IntegerArgumentType.getInteger(ctx, "indice")))))
                .then(Commands.literal("set")
                        .then(Commands.argument("indice", IntegerArgumentType.integer(0))
                                .executes(DifficultyCommand::setStage)))
                .then(Commands.literal("timelapse")
                        .then(Commands.literal("manual")
                                .executes(ctx -> setTimelapse(ctx, false, "days")))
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
                                        }))))
                .then(Commands.literal("settings")
                        .executes(ctx -> openStageEditor(ctx, ProgressionManager.currentIndex(ctx.getSource().getServer())))
                        .then(Commands.argument("indice", IntegerArgumentType.integer(0))
                                .executes(ctx -> openStageEditor(ctx, IntegerArgumentType.getInteger(ctx, "indice")))
                                .then(Commands.literal("mob")
                                        .then(Commands.argument("entity", StringArgumentType.word())
                                                .then(Commands.argument("health", DoubleArgumentType.doubleArg(0.1))
                                                        .then(Commands.argument("damage", DoubleArgumentType.doubleArg(0.1))
                                                                .then(Commands.argument("speed", DoubleArgumentType.doubleArg(0.1))
                                                                        .executes(DifficultyCommand::editMobOverride))))))
                                .then(Commands.argument("campo", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("name", "description", "day", "color", "health", "damage", "speed", "extra", "playerHealth", "regeneration", "difficulty", "mechanics", "creatures", "events"), b))
                                        .then(Commands.argument("valor", StringArgumentType.greedyString())
                                                .executes(DifficultyCommand::editLevel)))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> mobCommand() {
        return Commands.literal("mob")
                .executes(DifficultyCommand::openMobSelector)
                .then(Commands.literal("select")
                        .then(Commands.argument("entity", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        BuiltInRegistries.ENTITY_TYPE.keySet().stream().map(ResourceLocation::toString), builder))
                                .executes(DifficultyCommand::selectMob)))
                .then(Commands.literal("info").executes(DifficultyCommand::mobInfo))
                .then(Commands.literal("edit")
                        .then(Commands.argument("attribute", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        BuiltInRegistries.ATTRIBUTE.keySet().stream().map(ResourceLocation::toString), builder))
                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(-1024.0, 1024.0))
                                        .executes(DifficultyCommand::editSelectedMobAttribute))))
                .then(Commands.literal("reload").executes(ctx -> {
                    int count = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer());
                    ok(ctx, "Se han actualizado los atributos configurados en " + count + " mobs cargados. Los nuevos mobs ya usan estos valores automáticamente.");
                    return count;
                }));
    }

    private static int openMobSelector(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerPlayNetworking.send(player, new MobSelectorPayload());
        return 1;
    }

    private static int selectMob(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String raw = StringArgumentType.getString(ctx, "entity");
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id == null || BuiltInRegistries.ENTITY_TYPE.getOptional(id).isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("No existe esa entidad. Comprueba el ID del mob."));
            return 0;
        }
        var type = BuiltInRegistries.ENTITY_TYPE.get(id);
        if (type.getCategory() == net.minecraft.world.entity.MobCategory.MISC) {
            ctx.getSource().sendFailure(Component.literal("La entidad seleccionada no es un mob editable."));
            return 0;
        }
        SELECTED_MOBS.put(player.getUUID(), id.toString());
        ok(ctx, "Mob seleccionado: " + id + ". Usa /dm mob info o /dm mob edit <atributo> <valor>.");
        return 1;
    }

    private static String selectedMobId(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String id = SELECTED_MOBS.get(player.getUUID());
        if (id == null) {
            ctx.getSource().sendFailure(Component.literal("Primero selecciona un mob con /dm mob."));
            return null;
        }
        return id;
    }

    private static net.minecraft.world.entity.Mob createSelectedMob(CommandContext<CommandSourceStack> ctx, String id)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) return null;
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
        if (type == null) return null;
        net.minecraft.world.entity.Entity entity = type.create(player.serverLevel());
        return entity instanceof net.minecraft.world.entity.Mob mob ? mob : null;
    }

    private static int mobInfo(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String id = selectedMobId(ctx);
        if (id == null) return 0;
        var mob = createSelectedMob(ctx, id);
        if (mob == null) {
            ctx.getSource().sendFailure(Component.literal("No se pudo crear una instancia de prueba para " + id + "."));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Atributos disponibles para " + id + ":").withStyle(ChatFormatting.GOLD), false);
        int count = 0;
        for (ResourceLocation attributeId : BuiltInRegistries.ATTRIBUTE.keySet().stream().sorted().toList()) {
            var holder = BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).orElse(null);
            if (holder == null) continue;
            var instance = mob.getAttribute(holder);
            if (instance == null) continue;
            double saved = ConfigManager.general().mobAttributeOverrides
                    .getOrDefault(id, java.util.Map.of()).getOrDefault(attributeId.toString(), instance.getBaseValue());
            String line = attributeId + " · base: " + formatNumber(instance.getBaseValue())
                    + " · guardado: " + formatNumber(saved)
                    + " · actual: " + formatNumber(instance.getValue());
            ctx.getSource().sendSuccess(() -> Component.literal(line).withStyle(ChatFormatting.GRAY), false);
            count++;
        }
        if (count == 0) ctx.getSource().sendFailure(Component.literal("Este mob no expone atributos editables."));
        ctx.getSource().sendSuccess(() -> Component.literal("Modifica uno con /dm mob edit <atributo> <valor>. Los cambios se aplican a mobs nuevos; usa /dm mob reload para los ya cargados."), false);
        return count;
    }

    private static int editSelectedMobAttribute(CommandContext<CommandSourceStack> ctx)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String id = selectedMobId(ctx);
        if (id == null) return 0;
        String rawAttribute = StringArgumentType.getString(ctx, "attribute");
        ResourceLocation attributeId = ResourceLocation.tryParse(rawAttribute);
        var holder = attributeId == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).orElse(null);
        var mob = createSelectedMob(ctx, id);
        if (holder == null || mob == null || mob.getAttribute(holder) == null) {
            ctx.getSource().sendFailure(Component.literal("Ese atributo no existe o no está disponible para " + id + ". Usa /dm mob info para ver los compatibles."));
            return 0;
        }
        double value = DoubleArgumentType.getDouble(ctx, "amount");
        ConfigManager.general().mobAttributeOverrides
                .computeIfAbsent(id, ignored -> new java.util.LinkedHashMap<>())
                .put(attributeId.toString(), value);
        ConfigManager.saveGeneral();
        ok(ctx, "Guardado " + attributeId + " = " + formatNumber(value) + " para " + id
                + ". Se aplicará a los próximos mobs. Ejecuta /dm mob reload para actualizar los ya cargados.");
        return 1;
    }

    private static String formatNumber(double value) {
        return String.format(Locale.ROOT, "%.3f", value).replaceAll("\\.0+$", "").replaceAll("(\\.\\d*?)0+$", "$1");
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> mobsCommand() {
        return Commands.literal("mobs")
                .then(Commands.literal("blocked")
                        .executes(ctx -> {
                            ok(ctx, "Mobs que NO aparecerán de forma natural: "
                                    + (ConfigManager.general().disabledMobSpawns.isEmpty() ? "(ninguno)" : String.join(", ", ConfigManager.general().disabledMobSpawns)));
                            return 1;
                        })
                        .then(Commands.argument("ids", StringArgumentType.greedyString()).executes(ctx -> {
                            String raw = StringArgumentType.getString(ctx, "ids");
                            List<String> ids = parseIds(raw);
                            for (String id : ids) {
                                ResourceLocation key = ResourceLocation.tryParse(id);
                                if (key == null || BuiltInRegistries.ENTITY_TYPE.getOptional(key).isEmpty()) {
                                    ctx.getSource().sendFailure(Component.literal("ID de mob desconocido: " + id + ". Usa el formato minecraft:zombie."));
                                    return 0;
                                }
                            }
                            ConfigManager.general().disabledMobSpawns = ids;
                            ConfigManager.saveGeneral();
                            ok(ctx, "Lista guardada. Estos mobs no aparecerán por generación natural tras reiniciar el mundo/servidor. Los que ya existen no se eliminan.");
                            return 1;
                        })));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> creatureCommand() {
        var abilityArg = Commands.argument("ability", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                        List.of("none", "infected_aura", "low_health_rage"), builder))
                .executes(DifficultyCommand::addSpecialCreature);
        var speedArg = Commands.argument("speed", DoubleArgumentType.doubleArg(0.1)).then(abilityArg);
        var damageArg = Commands.argument("damage", DoubleArgumentType.doubleArg(0.1)).then(speedArg);
        var healthArg = Commands.argument("health", DoubleArgumentType.doubleArg(0.1)).then(damageArg);
        var weightArg = Commands.argument("weight", DoubleArgumentType.doubleArg(0.0, 1.0)).then(healthArg);
        var basesArg = Commands.argument("baseEntities", StringArgumentType.word()).then(weightArg);
        var nameArg = Commands.argument("name", StringArgumentType.word()).then(basesArg);
        var idArg = Commands.argument("id", StringArgumentType.word()).then(nameArg);
        return Commands.literal("creature").then(Commands.literal("add").then(idArg));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> scheduleCommand() {
        return Commands.literal("schedule")
                .then(Commands.literal("list").executes(ctx -> {
                    var schedules = ConfigManager.general().scheduledMobModifiers;
                    if (schedules.isEmpty()) {
                        ok(ctx, "No hay modificaciones programadas.");
                    } else {
                        for (var item : schedules) {
                            String end = item.endDay < 0 ? "permanente" : "hasta el día " + item.endDay;
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    item.id + ": días " + item.startDay + "–" + end + " · mobs "
                                    + String.join(",", item.mobs) + " · vida x" + item.healthMultiplier
                                    + " daño x" + item.damageMultiplier + " velocidad x" + item.speedMultiplier
                                    + " · efecto " + item.effect + " " + item.amplifier), false);
                        }
                    }
                    return 1;
                }))
                .then(Commands.literal("remove")
                        .then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            String id = StringArgumentType.getString(ctx, "id");
                            boolean removed = ConfigManager.general().scheduledMobModifiers.removeIf(m -> m.id.equalsIgnoreCase(id));
                            if (!removed) {
                                ctx.getSource().sendFailure(Component.literal("No existe una modificación con ese ID."));
                                return 0;
                            }
                            ConfigManager.saveGeneral();
                            MobMechanics.refreshScheduled(ctx.getSource().getServer(), ProgressionManager.currentDay(ctx.getSource().getServer()));
                            ok(ctx, "Modificación programada eliminada: " + id);
                            return 1;
                        })))
                .then(Commands.literal("add")
                        .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("startDay", LongArgumentType.longArg(0))
                        .then(Commands.argument("endDay", LongArgumentType.longArg(-1))
                        .then(Commands.argument("mobs", StringArgumentType.word())
                        .then(Commands.argument("health", DoubleArgumentType.doubleArg(0.1))
                        .then(Commands.argument("damage", DoubleArgumentType.doubleArg(0.1))
                        .then(Commands.argument("speed", DoubleArgumentType.doubleArg(0.1))
                        .then(Commands.argument("effect", StringArgumentType.word())
                        .then(Commands.argument("amplifier", IntegerArgumentType.integer(0, 10))
                                .executes(DifficultyCommand::addScheduledMobModifier)))))))))));
    }

    private static int addScheduledMobModifier(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "id");
        long start = LongArgumentType.getLong(ctx, "startDay");
        long end = LongArgumentType.getLong(ctx, "endDay");
        String rawMobs = StringArgumentType.getString(ctx, "mobs");
        String effect = StringArgumentType.getString(ctx, "effect");
        double health = DoubleArgumentType.getDouble(ctx, "health");
        double damage = DoubleArgumentType.getDouble(ctx, "damage");
        double speed = DoubleArgumentType.getDouble(ctx, "speed");
        int amplifier = IntegerArgumentType.getInteger(ctx, "amplifier");
        if (end != -1 && end < start) {
            ctx.getSource().sendFailure(Component.literal("El día final debe ser -1 (permanente) o igual/superior al día inicial."));
            return 0;
        }
        List<String> targets = parseIds(rawMobs);
        if (targets.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("Indica 'all' o IDs separados por comas."));
            return 0;
        }
        for (String target : targets) {
            if (target.equals("all")) continue;
            ResourceLocation key = ResourceLocation.tryParse(target);
            if (key == null || BuiltInRegistries.ENTITY_TYPE.getOptional(key).isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("Mob desconocido: " + target));
                return 0;
            }
        }
        if (!effect.equalsIgnoreCase("none")) {
            ResourceLocation effectKey = ResourceLocation.tryParse(effect);
            if (effectKey == null || BuiltInRegistries.MOB_EFFECT.getOptional(effectKey).isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("Efecto desconocido: " + effect));
                return 0;
            }
        }
        var config = ConfigManager.general();
        if (config.scheduledMobModifiers.stream().anyMatch(m -> m.id.equalsIgnoreCase(id))) {
            ctx.getSource().sendFailure(Component.literal("Ya existe una modificación con ese ID. Usa /dm schedule remove " + id + " primero."));
            return 0;
        }
        com.nocodecrafter.mi_mod.config.ScheduledMobModifier modifier =
                new com.nocodecrafter.mi_mod.config.ScheduledMobModifier();
        modifier.id = id;
        modifier.mobs = targets;
        modifier.startDay = start;
        modifier.endDay = end;
        modifier.healthMultiplier = health;
        modifier.damageMultiplier = damage;
        modifier.speedMultiplier = speed;
        modifier.effect = effect;
        modifier.amplifier = amplifier;
        config.scheduledMobModifiers.add(modifier);
        ConfigManager.saveGeneral();
        MobMechanics.refreshScheduled(ctx.getSource().getServer(), ProgressionManager.currentDay(ctx.getSource().getServer()));
        ok(ctx, "Modificación '" + id + "' programada para los días " + start + "–"
                + (end < 0 ? "permanente" : end) + ". Se aplica a mobs nuevos y existentes.");
        return 1;
    }

    private static int editMobOverride(CommandContext<CommandSourceStack> ctx) {
        int index = IntegerArgumentType.getInteger(ctx, "indice");
        String rawTargets = StringArgumentType.getString(ctx, "entity");
        double health = DoubleArgumentType.getDouble(ctx, "health");
        double damage = DoubleArgumentType.getDouble(ctx, "damage");
        double speed = DoubleArgumentType.getDouble(ctx, "speed");
        List<LevelConfig> levels = ConfigManager.levels();
        if (index < 0 || index >= levels.size()) {
            ctx.getSource().sendFailure(Component.literal("Índice de etapa fuera de rango."));
            return 0;
        }
        LevelConfig level = levels.get(index);
        if (rawTargets.equalsIgnoreCase("all")) {
            level.mobHealthMultiplier = health;
            level.mobDamageMultiplier = damage;
            level.mobSpeedMultiplier = speed;
            ok(ctx, "Multiplicadores generales actualizados para todos los mobs (salvo las excepciones individuales).");
        } else {
            List<String> targets = parseIds(rawTargets);
            if (targets.isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("Indica al menos un ID de mob o 'all'."));
                return 0;
            }
            for (String target : targets) {
                ResourceLocation key = ResourceLocation.tryParse(target);
                if (key == null || BuiltInRegistries.ENTITY_TYPE.getOptional(key).isEmpty()) {
                    ctx.getSource().sendFailure(Component.literal("Mob desconocido: " + target + ". Usa IDs como minecraft:zombie,minecraft:skeleton o all."));
                    return 0;
                }
            }
            if (level.mobOverrides == null) level.mobOverrides = new java.util.LinkedHashMap<>();
            for (String target : targets) {
                ResourceLocation key = ResourceLocation.tryParse(target);
                level.mobOverrides.put(key.toString(), new LevelConfig.MobOverride(health, damage, speed));
            }
            ok(ctx, "Configuración individual aplicada a " + targets.size() + " tipo(s) de mob. Los demás no cambian.");
        }
        ConfigManager.saveLevels();
        ProgressionManager.refresh(ctx.getSource().getServer(), true);
        return 1;
    }

    private static int addSpecialCreature(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "id").toLowerCase(Locale.ROOT);
        String name = StringArgumentType.getString(ctx, "name").replace('_', ' ');
        List<String> entities = parseIds(StringArgumentType.getString(ctx, "baseEntities"));
        double weight = DoubleArgumentType.getDouble(ctx, "weight");
        double health = DoubleArgumentType.getDouble(ctx, "health");
        double damage = DoubleArgumentType.getDouble(ctx, "damage");
        double speed = DoubleArgumentType.getDouble(ctx, "speed");
        String ability = StringArgumentType.getString(ctx, "ability");
        if (id.isBlank() || id.contains(":") || entities.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("ID corto no válido o lista de mobs base vacía."));
            return 0;
        }
        for (String entity : entities) {
            ResourceLocation key = ResourceLocation.tryParse(entity);
            if (key == null || BuiltInRegistries.ENTITY_TYPE.getOptional(key).isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("Mob base desconocido: " + entity));
                return 0;
            }
        }
        if (!List.of("none", "infected_aura", "low_health_rage").contains(ability)) {
            ctx.getSource().sendFailure(Component.literal("Habilidad no válida. Usa none, infected_aura o low_health_rage."));
            return 0;
        }
        SpecialCreatureConfig creature = new SpecialCreatureConfig();
        creature.id = id;
        creature.displayName = name;
        creature.baseEntities = entities;
        creature.weight = weight;
        creature.healthMultiplier = health;
        creature.damageMultiplier = damage;
        creature.speedMultiplier = speed;
        creature.ability = ability;
        ConfigManager.addSpecialCreature(creature);
        ok(ctx, "Criatura especial '" + name + "' guardada. Para que aparezca, añade '" + id + "' a Criaturas desbloqueadas de la etapa deseada en /dm stage settings.");
        return 1;
    }

    private static int openStageEditor(CommandContext<CommandSourceStack> ctx, int index) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        List<LevelConfig> levels = ConfigManager.levels();
        if (index < 0 || index >= levels.size()) {
            ctx.getSource().sendFailure(Component.literal("Stage index out of range."));
            return 0;
        }
        ServerPlayNetworking.send(player, new StageEditorPayload(index, new Gson().toJson(levels), new Gson().toJson(ConfigManager.general().disabledMobSpawns)));
        return 1;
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
        MutableComponent msg = Component.literal("=== Stage " + index + ": " + l.name + " ===\n").withStyle(ChatFormatting.GOLD);
        msg.append(Component.literal("Description: " + l.description + "\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Start day: " + l.startDay + " · Color: " + l.color + "\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal(String.format(Locale.ROOT, "Health x%.2f · Damage x%.2f · Speed x%.2f · Extra %d%%\n",
                l.mobHealthMultiplier, l.mobDamageMultiplier, l.mobSpeedMultiplier, Math.round(l.extraMobChance * 100))).withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Player max health: " + l.playerMaxHealth + " · Regeneration: " + onOff(l.naturalRegeneration) + "\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Difficulty: " + (l.worldDifficulty == null || l.worldDifficulty.isBlank() ? "unchanged" : l.worldDifficulty) + "\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Mechanics: " + String.join(", ", l.unlockedMechanics) + "\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Creatures: " + String.join(", ", l.unlockedCreatures) + "\n").withStyle(ChatFormatting.GRAY));
        msg.append(Component.literal("Events: " + String.join(", ", l.unlockedEvents)).withStyle(ChatFormatting.GRAY));
        ctx.getSource().sendSuccess(() -> msg, false);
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
        if (source.mobOverrides != null) source.mobOverrides.forEach((key, value) -> copy.mobOverrides.put(key, new LevelConfig.MobOverride(value.healthMultiplier, value.damageMultiplier, value.speedMultiplier)));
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
                case "name" -> level.name = value.replace('_', ' ');
                case "description" -> level.description = value.replace('_', ' ');
                case "day" -> level.startDay = Math.max(0, Integer.parseInt(value));
                case "color" -> level.color = value.toUpperCase(Locale.ROOT);
                case "health" -> level.mobHealthMultiplier = Math.max(0, Double.parseDouble(value));
                case "damage" -> level.mobDamageMultiplier = Math.max(0, Double.parseDouble(value));
                case "speed" -> level.mobSpeedMultiplier = Math.max(0, Double.parseDouble(value));
                case "extra" -> level.extraMobChance = Math.max(0, Math.min(1, Double.parseDouble(value)));
                case "playerHealth" -> level.playerMaxHealth = Math.max(2, Integer.parseInt(value));
                case "regeneration" -> level.naturalRegeneration = Boolean.parseBoolean(value);
                case "difficulty" -> level.worldDifficulty = value.equalsIgnoreCase("none") ? "" : value.toUpperCase(Locale.ROOT);
                case "mechanics" -> level.unlockedMechanics = parseIds(value);
                case "creatures" -> level.unlockedCreatures = parseIds(value);
                case "events" -> level.unlockedEvents = parseIds(value);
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
        MutableComponent msg = Component.literal("=== Unlocked stages ===").withStyle(ChatFormatting.GOLD);
        for (int i = 0; i <= current && i < levels.size(); i++) {
            LevelConfig l = ProgressionManager.effectiveLevel(i);
            MutableComponent line = Component.literal("\\n" + (i == current ? "▶ " : "  ") + i + ". ")
                    .withStyle(ChatFormatting.WHITE).append(Component.literal(l.name).withStyle(ProgressionManager.chatColor(l.color)))
                    .append(Component.literal(" (day " + l.startDay + ")").withStyle(ChatFormatting.GRAY));
            if (i < current) {
                final int stageIndex = i;
                line.withStyle(style -> style.withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/mod stage " + stageIndex)));
            }
            msg.append(line);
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
