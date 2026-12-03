package com.nocodecrafter.mi_mod.command;

import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.config.LevelConfig;
import com.nocodecrafter.mi_mod.config.SpecialCreatureConfig;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import com.nocodecrafter.mi_mod.mechanics.MobLootManager;
import com.nocodecrafter.mi_mod.MiModMod;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.Vec3;
import com.nocodecrafter.mi_mod.mechanics.PlayerMechanics;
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
import net.minecraft.world.entity.EntityType;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;
import java.util.UUID;

/** /mod: public player commands; /dm: operator-only administration. */
public final class DifficultyCommand {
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
                .then(mobCommand())
                .then(playerCommand())
                .then(scheduleCommand())
                .then(meteoriteCommand())
                .then(dayCommand())
                .then(permadeathCommand()));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> dayCommand() {
        return Commands.literal("day")
                .then(Commands.literal("set").then(Commands.argument("day", LongArgumentType.longArg(0)).executes(ctx -> {
                    long day = LongArgumentType.getLong(ctx, "day");
                    ProgressionManager.setDay(ctx.getSource().getServer(), day);
                    ok(ctx, "Progression day set to " + day + ".");
                    return 1;
                })))
                .then(Commands.literal("progress")
                        .then(Commands.literal("add").then(Commands.argument("amount", LongArgumentType.longArg(0)).executes(ctx -> {
                            long day = ProgressionManager.currentDay(ctx.getSource().getServer())
                                    + LongArgumentType.getLong(ctx, "amount");
                            ProgressionManager.setDay(ctx.getSource().getServer(), day);
                            ok(ctx, "Current day: " + day + ".");
                            return 1;
                        })))
                        .then(Commands.literal("remove").then(Commands.argument("amount", LongArgumentType.longArg(0)).executes(ctx -> {
                            long day = Math.max(0, ProgressionManager.currentDay(ctx.getSource().getServer())
                                    - LongArgumentType.getLong(ctx, "amount"));
                            ProgressionManager.setDay(ctx.getSource().getServer(), day);
                            ok(ctx, "Current day: " + day + ".");
                            return 1;
                        }))))
                .then(Commands.literal("check").executes(ctx -> {
                    ok(ctx, "Current progression day: " + ProgressionManager.currentDay(ctx.getSource().getServer()) + ".");
                    return 1;
                }));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> permadeathCommand() {
        return Commands.literal("permadeath")
                .then(Commands.literal("on").executes(ctx -> setPermadeath(ctx, true)))
                .then(Commands.literal("off").executes(ctx -> setPermadeath(ctx, false)))
                .then(Commands.literal("lives").then(Commands.argument("amount", IntegerArgumentType.integer(1, 1000)).executes(ctx -> {
                    int amount = IntegerArgumentType.getInteger(ctx, "amount");
                    ConfigManager.general().permadeath.livesPerPlayer = amount;
                    ConfigManager.saveGeneral();
                    ok(ctx, "Default lives per player: " + amount + ".");
                    return 1;
                })))
                .then(Commands.literal("mode").then(Commands.argument("mode", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(List.of("SPECTATOR", "BAN"), builder))
                        .executes(ctx -> {
                            String mode = StringArgumentType.getString(ctx, "mode").toUpperCase(Locale.ROOT);
                            if (!mode.equals("SPECTATOR") && !mode.equals("BAN")) {
                                ctx.getSource().sendFailure(Component.literal("Valid modes: SPECTATOR, BAN"));
                                return 0;
                            }
                            ConfigManager.general().permadeath.mode = mode;
                            ConfigManager.saveGeneral();
                            ok(ctx, "Permadeath mode: " + mode + ".");
                            return 1;
                        })))
                .then(Commands.literal("live")
                        .then(Commands.literal("edit")
                                .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                        .then(Commands.literal("revive").executes(ctx -> {
                                            Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
                                            for (GameProfile profile : profiles)
                                                PermadeathManager.revive(ctx.getSource().getServer(), profile);
                                            ok(ctx, "Revived " + profiles.size() + " player(s).");
                                            return profiles.size();
                                        }))
                                        .then(Commands.literal("set").then(Commands.argument("amount", IntegerArgumentType.integer(0, 1000)).executes(ctx -> {
                                            Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
                                            int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                            for (GameProfile profile : profiles)
                                                PermadeathManager.setLives(ctx.getSource().getServer(), profile, amount);
                                            ok(ctx, "Set remaining lives to " + amount + " for " + profiles.size() + " player(s).");
                                            return profiles.size();
                                        })))
                                        .then(Commands.literal("add").then(Commands.argument("amount", IntegerArgumentType.integer(0, 1000)).executes(ctx -> {
                                            Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
                                            int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                            for (GameProfile profile : profiles)
                                                PermadeathManager.addLives(ctx.getSource().getServer(), profile, amount);
                                            ok(ctx, "Added lives for " + profiles.size() + " player(s).");
                                            return profiles.size();
                                        }))))));
    }

    private static final List<String> METEORITE_KEYS = List.of(
            "height", "distance", "speed", "radius", "power",
            "block_damage", "entity_damage", "knockback", "fire");

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> meteoriteCommand() {
        return Commands.literal("meteorite")
                .executes(ctx -> {
                    ok(ctx, "Usa /dm meteorite spawn [height <n> distance <n> speed <n> radius <n> power <n> block_damage <true|false> entity_damage <true|false> knockback <n> fire <true|false>].");
                    ok(ctx, "Valores base: height 28, distance 8, speed 0.15, radius 3, power 1, block_damage true, entity_damage true, knockback 1, fire false.");
                    ok(ctx, "Power 0–50 y knockback 0–100 usan curvas exponenciales suaves; el factor efectivo aparece en la información del mob.");
                    return 1;
                })
                .then(Commands.literal("spawn")
                        .executes(ctx -> summonMeteorite(ctx, ""))
                        .then(Commands.argument("parameters", StringArgumentType.greedyString())
                                .suggests(DifficultyCommand::suggestMeteoriteParameters)
                                .executes(ctx -> summonMeteorite(ctx,
                                        StringArgumentType.getString(ctx, "parameters")))));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestMeteoriteParameters(
            CommandContext<CommandSourceStack> ctx,
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();
        List<String> entered = commandTokens(remaining);
        boolean trailingSpace = remaining.isEmpty() || Character.isWhitespace(remaining.charAt(remaining.length() - 1));
        int completed = entered.size() - (trailingSpace ? 0 : 1);
        if (completed < 0) completed = 0;
        String active = trailingSpace || entered.isEmpty() ? "" : entered.get(entered.size() - 1);
        var tokenBuilder = builder.createOffset(builder.getStart() + remaining.length() - active.length());
        if (completed % 2 == 0) {
            for (String key : METEORITE_KEYS)
                if (key.startsWith(active.toLowerCase(Locale.ROOT))) tokenBuilder.suggest(key);
        } else if (completed > 0) {
            String key = entered.get(completed - 1).toLowerCase(Locale.ROOT);
            String base = switch (key) {
                case "height" -> "28";
                case "distance" -> "8";
                case "speed" -> "0.15";
                case "radius" -> "3";
                case "power", "knockback" -> "1";
                case "block_damage", "entity_damage" -> "true";
                case "fire" -> "false";
                default -> "";
            };
            if (key.equals("block_damage") || key.equals("entity_damage") || key.equals("fire")) {
                // Boolean fields are choices, not a default value plus duplicate suggestions.
                if ("true".startsWith(active)) tokenBuilder.suggest("true");
                if ("false".startsWith(active)) tokenBuilder.suggest("false");
            } else if (!base.isEmpty() && base.startsWith(active)) {
                tokenBuilder.suggest(base, Component.literal("Valor base"));
            }
        }
        return tokenBuilder.buildFuture();
    }

    private static int summonMeteorite(CommandContext<CommandSourceStack> ctx, String rawParameters) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("Ejecuta este comando desde un jugador."));
            return 0;
        }
        net.minecraft.server.level.ServerLevel world = player.serverLevel();
        if (world.dimension().equals(com.nocodecrafter.mi_mod.dungeon.DungeonManager.DUNGEONS)
                || world.dimension().equals(com.nocodecrafter.mi_mod.dungeon.DungeonManager.MIRROR_MINES)) {
            ctx.getSource().sendFailure(Component.literal("Prueba el meteorito fuera de las dimensiones protegidas de Mines."));
            return 0;
        }

        int height = 28, radius = 3;
        int distance = 8;
        double speed = 0.15, power = 1.0, knockback = 1.0;
        boolean blockDamage = true, entityDamage = true, fire = false;
        List<String> tokens = rawParameters == null || rawParameters.isBlank()
                ? List.of() : commandTokens(rawParameters);
        if (tokens.size() % 2 != 0 || tokens.size() / 2 > METEORITE_KEYS.size()) {
            ctx.getSource().sendFailure(Component.literal("Usa pares parámetro valor. Ejemplo: height 35 distance 10 speed 0.25 radius 5 power 1.5."));
            return 0;
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        try {
            for (int i = 0; i < tokens.size(); i += 2) {
                String key = tokens.get(i).toLowerCase(Locale.ROOT);
                String value = tokens.get(i + 1);
                if (!METEORITE_KEYS.contains(key) || !seen.add(key))
                    throw new IllegalArgumentException("Parámetro desconocido o repetido: " + key);
                switch (key) {
                    case "height" -> {
                        height = Integer.parseInt(value);
                        if (height < 5 || height > 128) throw new IllegalArgumentException();
                    }
                    case "distance" -> {
                        distance = Integer.parseInt(value);
                        if (distance < 1 || distance > 64) throw new IllegalArgumentException();
                    }
                    case "speed" -> {
                        speed = Double.parseDouble(value);
                        if (!Double.isFinite(speed) || speed < 0.05 || speed > 3.0) throw new IllegalArgumentException();
                    }
                    case "radius" -> {
                        radius = Integer.parseInt(value);
                        if (radius < 0 || radius > 64) throw new IllegalArgumentException();
                    }
                    case "power", "knockback" -> {
                        double parsed = Double.parseDouble(value);
                        if (!Double.isFinite(parsed) || parsed < 0 || parsed > (key.equals("power") ? 50 : 100)) throw new IllegalArgumentException();
                        if (key.equals("power")) power = parsed; else knockback = parsed;
                    }
                    case "block_damage", "entity_damage", "fire" -> {
                        if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false"))
                            throw new IllegalArgumentException();
                        boolean parsed = Boolean.parseBoolean(value);
                        if (key.equals("block_damage")) blockDamage = parsed;
                        else if (key.equals("entity_damage")) entityDamage = parsed;
                        else fire = parsed;
                    }
                }
            }
        } catch (RuntimeException ex) {
            ctx.getSource().sendFailure(Component.literal("Parámetros válidos: height 5–128, distance 1–64, speed 0.05–3, radius 0–64, power 0–50, knockback 0–100; block_damage, entity_damage y fire: true/false."));
            return 0;
        }

        Vec3 look = player.getLookAngle();
        net.minecraft.core.BlockPos spawnPos = net.minecraft.core.BlockPos.containing(
                player.getX() + look.x * distance,
                Math.min(world.getMaxBuildHeight() - 4.0, player.getY() + height),
                player.getZ() + look.z * distance);
        if (!world.getBlockState(spawnPos).canBeReplaced()) {
            ctx.getSource().sendFailure(Component.literal("No hay espacio libre para el meteorito. Aléjate de los bloques y vuelve a intentarlo."));
            return 0;
        }
        net.minecraft.world.level.block.state.BlockState state = MiModMod.METEORITE_BLOCK.defaultBlockState();
        world.setBlock(spawnPos, state, 3);
        FallingBlockEntity falling = FallingBlockEntity.fall(world, spawnPos, state);
        if (falling == null) {
            world.setBlock(spawnPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            ctx.getSource().sendFailure(Component.literal("No se pudo crear el meteorito."));
            return 0;
        }
        net.minecraft.nbt.CompoundTag data = new net.minecraft.nbt.CompoundTag();
        data.putInt("mi_mod_meteorite_radius", radius);
        data.putDouble("mi_mod_meteorite_power", power);
        data.putBoolean("mi_mod_meteorite_block_damage", blockDamage);
        data.putBoolean("mi_mod_meteorite_entity_damage", entityDamage);
        data.putDouble("mi_mod_meteorite_knockback", knockback);
        data.putBoolean("mi_mod_meteorite_fire", fire);
        falling.blockData = data;
        falling.setDeltaMovement(0.0, -speed, 0.0);
        ok(ctx, "Meteorite Block convocado. Altura " + height + ", distancia " + distance
                + ", velocidad " + formatNumber(speed) + ", radio " + radius
                + ", power " + formatNumber(power) + " (factor x"
                + formatNumber(MobMechanics.explosionPowerScale(power)) + "), knockback "
                + formatNumber(knockback) + " (factor x"
                + formatNumber(MobMechanics.explosionKnockbackScale(knockback)) + ").");
        return 1;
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
        var mobSuggestions = (com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack>)
                (ctx, builder) -> suggestMobIds(builder, true);
        var baseMobSuggestions = (com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack>)
                (ctx, builder) -> suggestMobIds(builder, false);
        return Commands.literal("mob")
                .then(Commands.literal("remove")
                        .then(Commands.argument("variation", StringArgumentType.string())
                                .suggests(DifficultyCommand::suggestMobVariationShortcuts)
                                .executes(DifficultyCommand::removeMobVariation)))
                .then(Commands.literal("variation")
                        .then(Commands.argument("base_mob", StringArgumentType.word())
                                .suggests(baseMobSuggestions)
                                .then(Commands.argument("name", StringArgumentType.string())
                                        .then(Commands.argument("probability", DoubleArgumentType.doubleArg(0.0, 100.0))
                                                .executes(DifficultyCommand::addMobVariation)))))
                .then(Commands.literal("ban")
                        .executes(DifficultyCommand::listBannedMobSpawns)
                        .then(Commands.argument("mob", StringArgumentType.word())
                                .suggests(mobSuggestions)
                                .then(Commands.argument("blocked", BoolArgumentType.bool())
                                        .executes(DifficultyCommand::setMobSpawnBan))))
                .then(Commands.argument("mob", StringArgumentType.word())
                        .suggests(mobSuggestions)
                        .then(Commands.literal("info").executes(DifficultyCommand::mobInfo))
                        .then(Commands.literal("spawn").executes(DifficultyCommand::spawnMob))
                        .then(Commands.literal("explode")
                                .executes(DifficultyCommand::showMobExplosion)
                                .then(Commands.argument("changes", StringArgumentType.greedyString())
                                        .suggests(DifficultyCommand::suggestMobExplosion)
                                        .executes(DifficultyCommand::editMobExplosion)))
                        .then(Commands.literal("loot")
                                .executes(DifficultyCommand::openMobLoot)
                                .then(Commands.literal("reset").executes(DifficultyCommand::resetMobLoot))
                                .then(Commands.literal("chance")
                                        .then(Commands.argument("item", StringArgumentType.word())
                                                .suggests((ctx, builder) -> {
                                                    String prefix = builder.getRemainingLowerCase();
                                                    List<ResourceLocation> itemIds = new java.util.ArrayList<>(BuiltInRegistries.ITEM.keySet());
                                                    itemIds.sort(java.util.Comparator.comparing(ResourceLocation::toString));
                                                    for (ResourceLocation itemId : itemIds) {
                                                        String insertion = prefix.contains(":") ? itemId.toString()
                                                                : (itemId.getNamespace().equals("minecraft")
                                                                    ? itemId.getPath() : itemId.toString());
                                                        if (insertion.toLowerCase(Locale.ROOT).startsWith(prefix))
                                                            builder.suggest(insertion);
                                                    }
                                                    return builder.buildFuture();
                                                })
                                                .then(Commands.argument("percent", DoubleArgumentType.doubleArg(0.0, 100.0))
                                                        .executes(DifficultyCommand::setMobLootChance)))))
                        .then(Commands.literal("edit")
                                .then(Commands.argument("changes", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> {
                                            String remaining = builder.getRemaining();
                                            List<String> entered = commandTokens(remaining);
                                            boolean trailingSpace = remaining.isEmpty() || Character.isWhitespace(remaining.charAt(remaining.length() - 1));
                                            int completed = entered.size() - (trailingSpace ? 0 : 1);
                                            if (completed < 0) completed = 0;
                                            String activeToken = trailingSpace || entered.isEmpty()
                                                    ? "" : entered.get(entered.size() - 1);
                                            int activeOffset = builder.getStart() + remaining.length() - activeToken.length();
                                            var tokenBuilder = builder.createOffset(activeOffset);
                                            String mobId = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
                                            net.minecraft.world.entity.Mob sample = mobId == null ? null : createMob(ctx, mobId);
                                            if (sample != null && mobId != null && completed % 2 == 0) {
                                                String attributePrefix = trailingSpace || entered.isEmpty()
                                                        ? "" : entered.get(entered.size() - 1).toLowerCase(Locale.ROOT);
                                                java.util.Set<ResourceLocation> alreadyUsed = new java.util.HashSet<>();
                                                boolean aggressionUsed = false;
                                                for (int i = 0; i + 1 < completed; i += 2) {
                                                    String previous = entered.get(i).toLowerCase(Locale.ROOT);
                                                    if (previous.equals("aggression")) aggressionUsed = true;
                                                    else {
                                                        ResourceLocation previousId = resolveMobAttribute(previous);
                                                        if (previousId != null) alreadyUsed.add(previousId);
                                                    }
                                                }
                                                for (Map.Entry<String, ResourceLocation> option : mobAttributeOptions(sample).entrySet()) {
                                                    String candidate = option.getKey();
                                                    if (alreadyUsed.contains(option.getValue())
                                                            || !candidate.toLowerCase(Locale.ROOT).startsWith(attributePrefix)) continue;
                                                    var attribute = BuiltInRegistries.ATTRIBUTE.getOptional(option.getValue()).orElse(null);
                                                    if (attribute != null)
                                                        tokenBuilder.suggest(candidate, Component.translatable(attribute.getDescriptionId()));
                                                }
                                                if (!aggressionUsed && "aggression".startsWith(attributePrefix))
                                                    tokenBuilder.suggest("aggression", Component.literal("Agresividad: neutral, aggressive o passive"));
                                            } else if (sample != null && mobId != null && completed % 2 == 1 && completed > 0) {
                                                String attributeToken = entered.get(completed - 1).toLowerCase(Locale.ROOT);
                                                String valuePrefix = trailingSpace || entered.isEmpty()
                                                        ? "" : entered.get(entered.size() - 1).toLowerCase(Locale.ROOT);
                                                if (attributeToken.equals("aggression")) {
                                                    for (String value : List.of("neutral", "aggressive", "passive"))
                                                        if (value.startsWith(valuePrefix)) tokenBuilder.suggest(value);
                                                } else {
                                                    ResourceLocation attributeId = resolveMobAttribute(attributeToken);
                                                    var holder = attributeId == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).orElse(null);
                                                    var instance = holder == null ? null : sample.getAttribute(holder);
                                                    if (instance != null) {
                                                        double defaultValue = instance.getBaseValue();
                                                        double currentValue = ConfigManager.general().mobAttributeOverrides
                                                                .getOrDefault(mobId, java.util.Map.of())
                                                                .getOrDefault(attributeId.toString(), defaultValue);
                                                        String defaultSuggestion = formatNumber(defaultValue);
                                                        if (defaultSuggestion.startsWith(valuePrefix))
                                                            tokenBuilder.suggest(defaultSuggestion, Component.literal("Valor base"));
                                                        String currentSuggestion = formatNumber(currentValue);
                                                        if (Double.compare(currentValue, defaultValue) != 0 && currentSuggestion.startsWith(valuePrefix))
                                                            tokenBuilder.suggest(currentSuggestion, Component.literal("Valor actual"));
                                                    }
                                                }
                                            }
                                            return tokenBuilder.buildFuture();
                                        })
                                        .executes(DifficultyCommand::editMobAttributes)))
                        .then(Commands.literal("effect")
                                .then(Commands.literal("clear")
                                        .executes(DifficultyCommand::clearAllMobEffects))
                                .then(Commands.argument("effect", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                BuiltInRegistries.MOB_EFFECT.keySet().stream().map(ResourceLocation::toString), builder))
                                        .then(Commands.literal("clear")
                                                .executes(DifficultyCommand::clearOneMobEffect))
                                        .then(Commands.argument("level", IntegerArgumentType.integer(1, 256))
                                                .then(Commands.argument("chance", DoubleArgumentType.doubleArg(0.0, 100.0))
                                                        .executes(DifficultyCommand::setMobEffect)))))
                        .then(Commands.literal("reset").executes(DifficultyCommand::resetMob)))
                .then(Commands.literal("reload")
                        .executes(DifficultyCommand::reloadAllMobs)
                        .then(Commands.argument("mob", StringArgumentType.word())
                                .suggests(mobSuggestions)
                                .executes(DifficultyCommand::reloadOneMob)));
    }

    private static GeneralConfig.MobVariationEntry findMobVariation(String raw) {
        if (raw == null) return null;
        List<GeneralConfig.MobVariationEntry> variations = ConfigManager.general().mobVariations;
        if (variations == null) return null;
        for (GeneralConfig.MobVariationEntry entry : variations) {
            if (entry == null || entry.id == null) continue;
            ResourceLocation key = ResourceLocation.tryParse(entry.id);
            if (entry.id.equalsIgnoreCase(raw) || (key != null && key.getPath().equalsIgnoreCase(raw))
                    || mobVariationShortcut(entry).equalsIgnoreCase(raw)
                    || (entry.name != null && entry.name.equalsIgnoreCase(raw))) return entry;
        }
        return null;
    }

    private static String mobVariationShortcut(GeneralConfig.MobVariationEntry entry) {
        if (entry == null) return "";
        if (entry.shortcut != null && !entry.shortcut.isBlank()) return entry.shortcut;
        ResourceLocation base = ResourceLocation.tryParse(entry.baseMob);
        String basePath = base == null ? "mob" : base.getPath();
        String slug = entry.name == null ? "variant" : entry.name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (slug.isBlank()) slug = "variant";
        return basePath + "_" + slug;
    }

    private static String normalizeEntityId(String raw) {
        GeneralConfig.MobVariationEntry variation = findMobVariation(raw);
        if (variation != null) return variation.id;
        ResourceLocation id = ResourceLocation.tryParse(raw);
        return id == null ? null : id.toString();
    }

    private static String mobBaseEntityId(String id) {
        GeneralConfig.MobVariationEntry variation = findMobVariation(id);
        return variation == null ? id : variation.baseMob;
    }

    private static net.minecraft.world.entity.Mob createMob(CommandContext<CommandSourceStack> ctx, String id) {
        return createMob(ctx, id, ctx.getSource().getServer().overworld());
    }

    private static net.minecraft.world.entity.Mob createMob(CommandContext<CommandSourceStack> ctx, String id,
                                                             net.minecraft.server.level.ServerLevel level) {
        GeneralConfig.MobVariationEntry variation = findMobVariation(id);
        String baseId = variation == null ? id : variation.baseMob;
        ResourceLocation key = ResourceLocation.tryParse(baseId);
        if (key == null) return null;
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
        if (type == null || type.getCategory() == net.minecraft.world.entity.MobCategory.MISC) return null;
        net.minecraft.world.entity.Entity entity = type.create(level);
        if (!(entity instanceof net.minecraft.world.entity.Mob mob)) return null;
        if (variation != null) {
            mob.addTag(MobMechanics.variationTag(variation.id));
            if (variation.name != null && !variation.name.isBlank()) {
                mob.setCustomName(Component.literal(variation.name));
                mob.setCustomNameVisible(true);
            }
        }
        return mob;
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestMobIds(
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder, boolean includeVariations) {
        String prefix = builder.getRemainingLowerCase();
        for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            var type = BuiltInRegistries.ENTITY_TYPE.get(id);
            if (type == null || type.getCategory() == net.minecraft.world.entity.MobCategory.MISC) continue;
            String insertion = prefix.contains(":") ? id.toString()
                    : (id.getNamespace().equals("minecraft") ? id.getPath() : id.toString());
            if (insertion.toLowerCase(Locale.ROOT).startsWith(prefix))
                builder.suggest(insertion, Component.translatable(type.getDescriptionId()));
        }
        if (includeVariations) {
            List<GeneralConfig.MobVariationEntry> variations = ConfigManager.general().mobVariations;
            if (variations != null) for (GeneralConfig.MobVariationEntry variation : variations) {
                if (variation == null || variation.id == null) continue;
                String shortcut = mobVariationShortcut(variation);
                if (shortcut.toLowerCase(Locale.ROOT).startsWith(prefix))
                    builder.suggest(shortcut, Component.literal(variation.name + " · atajo de " + variation.baseMob));
                if (variation.id.toLowerCase(Locale.ROOT).startsWith(prefix))
                    builder.suggest(variation.id, Component.literal(variation.name + " · ID completo"));
            }
        }
        return builder.buildFuture();
    }

    private static int addMobVariation(CommandContext<CommandSourceStack> ctx) {
        String rawBase = StringArgumentType.getString(ctx, "base_mob");
        ResourceLocation baseKey = ResourceLocation.tryParse(rawBase);
        var baseType = baseKey == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(baseKey).orElse(null);
        if (baseType == null || baseType.getCategory() == net.minecraft.world.entity.MobCategory.MISC) {
            ctx.getSource().sendFailure(Component.literal("Indica un mob base válido, por ejemplo minecraft:zombie."));
            return 0;
        }
        String baseId = baseKey.toString();
        String name = StringArgumentType.getString(ctx, "name").trim();
        double chance = DoubleArgumentType.getDouble(ctx, "probability");
        if (name.isBlank() || name.length() > 64 || !Double.isFinite(chance) || chance < 0.0 || chance > 100.0) {
            ctx.getSource().sendFailure(Component.literal("El nombre debe tener entre 1 y 64 caracteres y la probabilidad entre 0 y 100."));
            return 0;
        }
        GeneralConfig config = ConfigManager.general();
        if (config.mobVariations == null) config.mobVariations = new java.util.ArrayList<>();
        if (config.mobVariations.stream().anyMatch(entry -> entry != null && baseId.equals(entry.baseMob)
                && name.equalsIgnoreCase(entry.name))) {
            ctx.getSource().sendFailure(Component.literal("Ya existe una variación con ese nombre para " + baseId + "."));
            return 0;
        }
        double existingChance = config.mobVariations.stream()
                .filter(entry -> entry != null && baseId.equals(entry.baseMob))
                .mapToDouble(entry -> Math.max(0.0, Math.min(100.0, entry.chancePercent))).sum();
        if (existingChance + chance > 100.000001) {
            ctx.getSource().sendFailure(Component.literal("Las probabilidades de las variaciones de " + baseId
                    + " no pueden superar el 100%. Ya están asignados " + formatNumber(existingChance) + "%."));
            return 0;
        }
        String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (slug.isBlank()) slug = "variant";
        String basePath = baseKey.getPath().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
        String path = "variant_" + basePath + "_" + slug;
        if (path.length() > 220) path = path.substring(0, 220);
        String variationId = MiModMod.id(path).toString();
        if (config.mobVariations.stream().anyMatch(entry -> entry != null && variationId.equals(entry.id))) {
            ctx.getSource().sendFailure(Component.literal("El identificador de esta variación ya existe; usa otro nombre."));
            return 0;
        }
        String shortcut = baseKey.getPath() + "_" + slug;
        if (config.mobVariations.stream().anyMatch(existing -> existing != null
                && mobVariationShortcut(existing).equalsIgnoreCase(shortcut))) {
            ctx.getSource().sendFailure(Component.literal("Ese atajo ya está en uso. Cambia el nombre de la variante."));
            return 0;
        }
        GeneralConfig.MobVariationEntry entry = new GeneralConfig.MobVariationEntry(variationId, baseId, name, chance);
        entry.shortcut = shortcut;
        config.mobVariations.add(entry);
        ConfigManager.saveGeneral();
        ok(ctx, "Variación " + name + " creada para " + baseId + ": " + formatNumber(chance)
                + "% de sus apariciones. Atajo: /dm mob " + shortcut + ". ID completo: " + variationId + ".");
        return 1;
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestMobVariationShortcuts(
            CommandContext<CommandSourceStack> ctx, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        String prefix = builder.getRemainingLowerCase();
        List<GeneralConfig.MobVariationEntry> variations = ConfigManager.general().mobVariations;
        if (variations != null) for (GeneralConfig.MobVariationEntry variation : variations) {
            if (variation == null || variation.id == null) continue;
            String shortcut = mobVariationShortcut(variation);
            if (shortcut.toLowerCase(Locale.ROOT).startsWith(prefix))
                builder.suggest(shortcut, Component.literal(variation.name + " · " + variation.baseMob));
            if (variation.name != null && variation.name.toLowerCase(Locale.ROOT).startsWith(prefix))
                builder.suggest("\"" + variation.name + "\"", Component.literal("Nombre de la variante"));
        }
        return builder.buildFuture();
    }

    private static int removeMobVariation(CommandContext<CommandSourceStack> ctx) {
        String raw = StringArgumentType.getString(ctx, "variation");
        GeneralConfig.MobVariationEntry variation = findMobVariation(raw);
        if (variation == null) {
            ctx.getSource().sendFailure(Component.literal("No existe esa variante. Usa su atajo o nombre."));
            return 0;
        }
        String id = variation.id;
        String baseId = variation.baseMob;
        GeneralConfig general = ConfigManager.general();
        if (general.mobVariations != null) general.mobVariations.remove(variation);
        general.mobAttributeOverrides.remove(id);
        general.mobEffectOverrides.remove(id);
        general.mobExplosionOverrides.remove(id);
        general.mobAggressionOverrides.remove(id);
        if (general.scheduledMobModifiers != null) {
            for (var event : general.scheduledMobModifiers) {
                if (event != null && event.mobs != null) event.mobs.removeIf(mob -> id.equalsIgnoreCase(mob));
            }
        }
        for (LevelConfig level : ConfigManager.levels()) {
            if (level.mobOverrides != null) level.mobOverrides.remove(id);
        }
        MobLootManager.reset(id);
        ConfigManager.saveGeneral();
        ConfigManager.saveLevels();
        int updated = MobMechanics.removeVariationFromLoaded(ctx.getSource().getServer(),
                id, variation.name, baseId);
        int baseUpdated = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer(), baseId);
        ok(ctx, "Variante " + variation.name + " eliminada (" + id + "). "
                + updated + " ejemplares existentes convertidos a " + baseId
                + "; " + baseUpdated + " mobs base actualizados.");
        return 1;
    }

    private static int spawnMob(CommandContext<CommandSourceStack> ctx) {
        String id = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        ServerPlayer player = ctx.getSource().getPlayer();
        if (id == null || player == null) {
            ctx.getSource().sendFailure(Component.literal("Usa este comando desde un jugador y selecciona un mob válido."));
            return 0;
        }
        net.minecraft.server.level.ServerLevel world = player.serverLevel();
        net.minecraft.world.entity.Mob mob = createMob(ctx, id, world);
        if (mob == null) {
            ctx.getSource().sendFailure(Component.literal("No existe un mob editable con el ID " + id + "."));
            return 0;
        }
        if (world.dimension().equals(com.nocodecrafter.mi_mod.dungeon.DungeonManager.DUNGEONS)
                && !com.nocodecrafter.mi_mod.dungeon.DungeonMineMobManager.isAllowedDungeonMob(mob)) {
            ctx.getSource().sendFailure(Component.literal("Ese mob no está permitido en la dimensión Mines."));
            return 0;
        }
        float yaw = player.getYRot();
        double radians = Math.toRadians(yaw);
        boolean positioned = false;
        net.minecraft.core.BlockPos spawnPos = player.blockPosition();
        for (double distance : new double[]{2.0, 3.0, 1.0, 4.0}) {
            double x = player.getX() - Math.sin(radians) * distance;
            double z = player.getZ() + Math.cos(radians) * distance;
            net.minecraft.core.BlockPos candidate = net.minecraft.core.BlockPos.containing(x, player.getY(), z);
            mob.moveTo(x, candidate.getY(), z, yaw, 0.0F);
            if (world.getWorldBorder().isWithinBounds(candidate) && world.noCollision(mob)) {
                spawnPos = candidate;
                positioned = true;
                break;
            }
        }
        if (!positioned) {
            mob.discard();
            ctx.getSource().sendFailure(Component.literal("No hay espacio libre delante de ti para aparecer ese mob."));
            return 0;
        }
        mob.finalizeSpawn(world, world.getCurrentDifficultyAt(spawnPos),
                net.minecraft.world.entity.MobSpawnType.COMMAND, null);
        if (!world.addFreshEntity(mob)) {
            mob.discard();
            ctx.getSource().sendFailure(Component.literal("Minecraft no ha podido añadir el mob al mundo."));
            return 0;
        }
        ok(ctx, "Apareció " + id + " delante de ti. Ha recibido los atributos, efectos y escalado actuales; si es un Creeper, usará sus ajustes de explode.");
        return 1;
    }

    private static int listBannedMobSpawns(CommandContext<CommandSourceStack> ctx) {
        List<String> blocked = ConfigManager.general().disabledMobSpawns;
        if (blocked == null || blocked.isEmpty()) {
            ok(ctx, "No hay mobs bloqueados. Usa /dm mob ban <mob> true para bloquear uno.");
        } else {
            ok(ctx, "Mobs bloqueados para generación natural: " + String.join(", ", blocked));
        }
        return 1;
    }

    private static int setMobSpawnBan(CommandContext<CommandSourceStack> ctx) {
        String raw = StringArgumentType.getString(ctx, "mob");
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id == null || BuiltInRegistries.ENTITY_TYPE.getOptional(id).isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("Mob desconocido: " + raw + ". Usa el autocompletado."));
            return 0;
        }
        String canonical = id.toString();
        boolean blocked = BoolArgumentType.getBool(ctx, "blocked");
        List<String> list = ConfigManager.general().disabledMobSpawns;
        if (list == null) {
            list = new java.util.ArrayList<>();
            ConfigManager.general().disabledMobSpawns = list;
        }
        list.removeIf(entry -> entry.equalsIgnoreCase(canonical));
        if (blocked) list.add(canonical);
        ConfigManager.saveGeneral();
        ok(ctx, blocked ? canonical + " bloqueado para nuevos spawns naturales."
                : canonical + " permitido para nuevos spawns naturales.");
        return 1;
    }

    private static int mobInfo(CommandContext<CommandSourceStack> ctx) {
        String id = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        if (id == null) {
            ctx.getSource().sendFailure(Component.literal("ID de mob no válido. Usa un ID como minecraft:zombie."));
            return 0;
        }
        var mob = createMob(ctx, id);
        if (mob == null) {
            ctx.getSource().sendFailure(Component.literal("No existe un mob editable con el ID " + id + "."));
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
            String displayName = mobAttributeAliases().entrySet().stream()
                    .filter(entry -> entry.getValue().equals(attributeId.toString()))
                    .map(Map.Entry::getKey).findFirst().orElse(attributeId.toString());
            String line = displayName + " (" + attributeId + ") · base: " + formatNumber(instance.getBaseValue())
                    + " · guardado: " + formatNumber(saved)
                    + " · efectivo en prueba: " + formatNumber(instance.getValue());
            ctx.getSource().sendSuccess(() -> Component.literal(line).withStyle(ChatFormatting.GRAY), false);
            count++;
        }
        String aggression = ConfigManager.general().mobAggressionOverrides.getOrDefault(id, "neutral");
        ctx.getSource().sendSuccess(() -> Component.literal("aggression · " + aggression
                + " (neutral / aggressive / passive)").withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Edita con /dm mob " + id + " edit <atributo> <valor>; crea uno con /dm mob " + id
                        + " spawn. Los nuevos recibirán los atributos actuales al aparecer."), false);
        return count;
    }

    private static int openMobLoot(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String id = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        if (id == null) {
            ctx.getSource().sendFailure(Component.literal("ID de mob no válido."));
            return 0;
        }
        String baseId = mobBaseEntityId(id);
        ResourceLocation key = baseId == null ? null : ResourceLocation.tryParse(baseId);
        var type = key == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
        if (type == null || type.getCategory() == net.minecraft.world.entity.MobCategory.MISC) {
            ctx.getSource().sendFailure(Component.literal("No existe una criatura editable con el ID " + id + "."));
            return 0;
        }
        ServerPlayer admin = ctx.getSource().getPlayerOrException();
        MobLootManager.openEditor(admin, id, type);
        return 1;
    }

    private static List<String> commandTokens(String raw) {
        List<String> tokens = new java.util.ArrayList<>();
                java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"([^\"]*)\"|(\\S+)").matcher(raw);
        while (matcher.find()) tokens.add(matcher.group(1) != null ? matcher.group(1) : matcher.group(2));
        return tokens;
    }

    private static Map<String, String> mobAttributeAliases() {
        Map<String, String> aliases = new java.util.LinkedHashMap<>();
        aliases.put("health", "minecraft:generic.max_health");
        aliases.put("damage", "minecraft:generic.attack_damage");
        aliases.put("speed", "minecraft:generic.movement_speed");
        aliases.put("armor", "minecraft:generic.armor");
        aliases.put("toughness", "minecraft:generic.armor_toughness");
        aliases.put("knockback", "minecraft:generic.knockback_resistance");
        aliases.put("follow", "minecraft:generic.follow_range");
        aliases.put("attack_speed", "minecraft:generic.attack_speed");
        aliases.put("luck", "minecraft:generic.luck");
        aliases.put("flying_speed", "minecraft:generic.flying_speed");
        aliases.put("jump", "minecraft:generic.jump_strength");
        aliases.put("fall_damage", "minecraft:generic.fall_damage_multiplier");
        aliases.put("gravity", "minecraft:generic.gravity");
        aliases.put("absorption", "minecraft:generic.max_absorption");
        aliases.put("movement_efficiency", "minecraft:generic.movement_efficiency");
        aliases.put("oxygen", "minecraft:generic.oxygen_bonus");
        aliases.put("safe_fall", "minecraft:generic.safe_fall_distance");
        aliases.put("scale", "minecraft:generic.scale");
        aliases.put("step_height", "minecraft:generic.step_height");
        aliases.put("water_speed", "minecraft:generic.water_movement_efficiency");
        aliases.put("reinforcements", "minecraft:zombie.spawn_reinforcements");
        return aliases;
    }

    private static ResourceLocation resolveMobAttribute(String token) {
        String normalized = token.toLowerCase(Locale.ROOT);
        String aliased = mobAttributeAliases().get(normalized);
        return ResourceLocation.tryParse(aliased == null ? token : aliased);
    }

    /** Only short aliases are shown in autocomplete; full registry IDs remain valid when typed manually. */
    private static Map<String, ResourceLocation> mobAttributeOptions(net.minecraft.world.entity.Mob mob) {
        Map<String, ResourceLocation> options = new java.util.LinkedHashMap<>();
        java.util.Set<ResourceLocation> included = new java.util.LinkedHashSet<>();
        for (Map.Entry<String, String> alias : mobAttributeAliases().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(alias.getValue());
            var holder = id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
            if (holder != null && mob.getAttribute(holder) != null && included.add(id))
                options.put(alias.getKey(), id);
        }
        return options;
    }

    private static java.util.Set<ResourceLocation> supportedMobAttributes(net.minecraft.world.entity.Mob mob) {
        java.util.Set<ResourceLocation> supported = new java.util.LinkedHashSet<>();
        for (ResourceLocation id : BuiltInRegistries.ATTRIBUTE.keySet()) {
            var holder = BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
            if (holder != null && mob.getAttribute(holder) != null) supported.add(id);
        }
        return supported;
    }

    private static final List<String> MOB_EXPLOSION_KEYS = List.of(
            "radius", "power", "fuse", "block_damage", "entity_damage", "knockback", "fire");

    private static GeneralConfig.MobExplosionSettings mobExplosionSettings(String mobId) {
        return ConfigManager.general().mobExplosionOverrides.computeIfAbsent(
                mobId, ignored -> new GeneralConfig.MobExplosionSettings());
    }

    private static int showMobExplosion(CommandContext<CommandSourceStack> ctx) {
        String mobId = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        if (mobId == null || createMob(ctx, mobId) == null) {
            ctx.getSource().sendFailure(Component.literal("No existe ese mob."));
            return 0;
        }
        GeneralConfig.MobExplosionSettings s = mobExplosionSettings(mobId);
        ctx.getSource().sendSuccess(() -> Component.literal("Ajustes de explosión para " + mobId + ":").withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> Component.literal("radius " + s.radius + " · power " + formatNumber(s.power)
                + " (factor x" + formatNumber(MobMechanics.explosionPowerScale(s.power)) + ")"
                + " · fuse " + s.fuse + " · block_damage " + s.blockDamage
                + " · entity_damage " + s.entityDamage + " · knockback " + formatNumber(s.knockback)
                + " (factor x" + formatNumber(MobMechanics.explosionKnockbackScale(s.knockback)) + ")"
                + " · fire " + s.fire).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> Component.literal("Predeterminados: radius 3, power 1, fuse 30, block_damage true, entity_damage true, knockback 1, fire false. La potencia y el empuje crecen exponencialmente de forma gradual."), false);
        return 1;
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestMobExplosion(
            CommandContext<CommandSourceStack> ctx, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();
        List<String> entered = commandTokens(remaining);
        boolean trailingSpace = remaining.isEmpty() || Character.isWhitespace(remaining.charAt(remaining.length() - 1));
        int completed = entered.size() - (trailingSpace ? 0 : 1);
        if (completed < 0) completed = 0;
        String active = trailingSpace || entered.isEmpty() ? "" : entered.get(entered.size() - 1);
        var tokenBuilder = builder.createOffset(builder.getStart() + remaining.length() - active.length());
        String mobId = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        GeneralConfig.MobExplosionSettings s = mobId == null ? new GeneralConfig.MobExplosionSettings() : mobExplosionSettings(mobId);
        if (completed % 2 == 0) {
            for (String key : MOB_EXPLOSION_KEYS)
                if (key.startsWith(active.toLowerCase(Locale.ROOT))) tokenBuilder.suggest(key);
        } else if (completed > 0) {
            String key = entered.get(completed - 1).toLowerCase(Locale.ROOT);
            String current = switch (key) {
                case "radius" -> Integer.toString(s.radius);
                case "power" -> formatNumber(s.power);
                case "fuse" -> Integer.toString(s.fuse);
                case "block_damage" -> Boolean.toString(s.blockDamage);
                case "entity_damage" -> Boolean.toString(s.entityDamage);
                case "knockback" -> formatNumber(s.knockback);
                case "fire" -> Boolean.toString(s.fire);
                default -> "";
            };
            String base = switch (key) {
                case "radius" -> "3";
                case "power", "knockback" -> "1";
                case "fuse" -> "30";
                case "block_damage", "entity_damage" -> "true";
                case "fire" -> "false";
                default -> "";
            };
            if (current.startsWith(active)) tokenBuilder.suggest(current, Component.literal("Valor actual"));
            if (!current.equals(base) && base.startsWith(active)) tokenBuilder.suggest(base, Component.literal("Valor predeterminado"));
            if (key.equals("block_damage") || key.equals("entity_damage") || key.equals("fire")) {
                if ("true".startsWith(active)) tokenBuilder.suggest("true");
                if ("false".startsWith(active)) tokenBuilder.suggest("false");
            }
        }
        return tokenBuilder.buildFuture();
    }

    private static int editMobExplosion(CommandContext<CommandSourceStack> ctx) {
        String mobId = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        if (mobId == null || createMob(ctx, mobId) == null) {
            ctx.getSource().sendFailure(Component.literal("No existe ese mob."));
            return 0;
        }
        List<String> tokens = commandTokens(StringArgumentType.getString(ctx, "changes"));
        if (tokens.isEmpty() || tokens.size() % 2 != 0 || tokens.size() / 2 > MOB_EXPLOSION_KEYS.size()) {
            ctx.getSource().sendFailure(Component.literal("Formato: radius 6 power 2 fuse 20 block_damage false entity_damage true knockback 1.5 fire false."));
            return 0;
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        Map<String, Object> values = new java.util.LinkedHashMap<>();
        try {
            for (int i = 0; i < tokens.size(); i += 2) {
                String key = tokens.get(i).toLowerCase(Locale.ROOT);
                String raw = tokens.get(i + 1);
                if (!MOB_EXPLOSION_KEYS.contains(key)) {
                    ctx.getSource().sendFailure(Component.literal("Parámetro desconocido: " + key + ". Usa " + String.join(", ", MOB_EXPLOSION_KEYS) + "."));
                    return 0;
                }
                if (!seen.add(key)) {
                    ctx.getSource().sendFailure(Component.literal("No repitas el parámetro " + key + "."));
                    return 0;
                }
                switch (key) {
                    case "radius" -> {
                        int v = Integer.parseInt(raw);
                        if (v < 0 || v > 64) throw new IllegalArgumentException();
                        values.put(key, v);
                    }
                    case "fuse" -> {
                        int v = Integer.parseInt(raw);
                        if (v < 1 || v > 120) throw new IllegalArgumentException();
                        values.put(key, v);
                    }
                    case "power", "knockback" -> {
                        double v = Double.parseDouble(raw);
                        if (!Double.isFinite(v) || v < 0 || v > (key.equals("power") ? 50 : 100)) throw new IllegalArgumentException();
                        values.put(key, v);
                    }
                    case "block_damage", "entity_damage", "fire" -> {
                        if (!raw.equalsIgnoreCase("true") && !raw.equalsIgnoreCase("false")) throw new IllegalArgumentException();
                        values.put(key, Boolean.parseBoolean(raw));
                    }
                }
            }
        } catch (RuntimeException ex) {
            ctx.getSource().sendFailure(Component.literal("Valor no válido. radius: 0–64, fuse: 1–120, power: 0–50, knockback: 0–100 y los demás: true/false."));
            return 0;
        }
        GeneralConfig.MobExplosionSettings s = mobExplosionSettings(mobId);
        values.forEach((key, value) -> {
            switch (key) {
                case "radius" -> s.radius = (Integer) value;
                case "power" -> s.power = (Double) value;
                case "fuse" -> s.fuse = (Integer) value;
                case "block_damage" -> s.blockDamage = (Boolean) value;
                case "entity_damage" -> s.entityDamage = (Boolean) value;
                case "knockback" -> s.knockback = (Double) value;
                case "fire" -> s.fire = (Boolean) value;
            }
        });
        ConfigManager.saveGeneral();
        ok(ctx, "Guardados " + values.size() + " ajustes de explosión para " + mobId + ". Se conservan los demás valores.");
        return values.size();
    }

    private static int editMobAttributes(CommandContext<CommandSourceStack> ctx) {
        String id = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        net.minecraft.world.entity.Mob mob = id == null ? null : createMob(ctx, id);
        if (mob == null) {
            ctx.getSource().sendFailure(Component.literal("No existe un mob editable con ese ID."));
            return 0;
        }
        List<String> tokens = commandTokens(StringArgumentType.getString(ctx, "changes"));
        java.util.Set<ResourceLocation> supported = supportedMobAttributes(mob);
        if (tokens.isEmpty() || tokens.size() % 2 != 0) {
            ctx.getSource().sendFailure(Component.literal(
                    "Formato: atributo valor [atributo valor ...]. También admite aggression neutral|aggressive|passive."));
            return 0;
        }
        if (tokens.size() / 2 > supported.size() + 1) {
            ctx.getSource().sendFailure(Component.literal("Has indicado más ajustes de los admitidos por " + id + "."));
            return 0;
        }

        Map<String, Double> validated = new java.util.LinkedHashMap<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        String aggression = null;
        for (int i = 0; i < tokens.size(); i += 2) {
            String token = tokens.get(i).toLowerCase(Locale.ROOT);
            String rawValue = tokens.get(i + 1);
            if (token.equals("aggression")) {
                if (!seen.add("aggression")) {
                    ctx.getSource().sendFailure(Component.literal("No repitas el ajuste aggression."));
                    return 0;
                }
                aggression = rawValue.toLowerCase(Locale.ROOT);
                if (!List.of("neutral", "aggressive", "passive").contains(aggression)) {
                    ctx.getSource().sendFailure(Component.literal("aggression admite neutral, aggressive o passive."));
                    return 0;
                }
                continue;
            }
            ResourceLocation attributeId = resolveMobAttribute(token);
            if (attributeId == null || !supported.contains(attributeId)) {
                ctx.getSource().sendFailure(Component.literal("Atributo no compatible con " + id + ": " + token + "."));
                return 0;
            }
            if (!seen.add(attributeId.toString())) {
                ctx.getSource().sendFailure(Component.literal("No repitas el mismo atributo: " + token + "."));
                return 0;
            }
            try {
                double value = Double.parseDouble(rawValue);
                if (!Double.isFinite(value)) throw new NumberFormatException();
                validated.put(attributeId.toString(), value);
            } catch (NumberFormatException ex) {
                ctx.getSource().sendFailure(Component.literal("Valor no válido para " + token + ": usa un número finito."));
                return 0;
            }
        }

        GeneralConfig config = ConfigManager.general();
        if (!validated.isEmpty()) {
            config.mobAttributeOverrides.computeIfAbsent(id, ignored -> new java.util.LinkedHashMap<>())
                    .putAll(validated);
        }
        if (aggression != null) config.mobAggressionOverrides.put(id, aggression);
        ConfigManager.saveGeneral();
        int updated = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer(), id);
        int changes = validated.size() + (aggression == null ? 0 : 1);
        ok(ctx, "Guardados " + changes + " ajustes de " + id
                + " (atributos: " + validated.size() + ", agresividad: "
                + (aggression == null ? "sin cambios" : aggression) + "). Mobs recargados: " + updated + ".");
        return changes;
    }

    private static int setMobLootChance(CommandContext<CommandSourceStack> ctx)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String id = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        String baseId = mobBaseEntityId(id);
        ResourceLocation key = baseId == null ? null : ResourceLocation.tryParse(baseId);
        EntityType<?> type = key == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
        if (type == null || type.getCategory() == net.minecraft.world.entity.MobCategory.MISC) {
            ctx.getSource().sendFailure(Component.literal("No existe un mob editable con ese ID."));
            return 0;
        }
        String item = StringArgumentType.getString(ctx, "item");
        double chance = DoubleArgumentType.getDouble(ctx, "percent");
        if (!MobLootManager.setChance(ctx.getSource().getPlayerOrException(), id, type, item, chance)) {
            ctx.getSource().sendFailure(Component.literal("El objeto indicado no existe."));
            return 0;
        }
        ok(ctx, "Probabilidad de " + item + " para " + id + " establecida en " + formatNumber(chance) + "%.");
        return 1;
    }

    private static int resetMobLoot(CommandContext<CommandSourceStack> ctx) {
        String id = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        if (id == null || createMob(ctx, id) == null) {
            ctx.getSource().sendFailure(Component.literal("No existe un mob editable con ese ID."));
            return 0;
        }
        MobLootManager.reset(id);
        ok(ctx, "Botín original restaurado para " + id + ".");
        return 1;
    }

    private static int resetMob(CommandContext<CommandSourceStack> ctx) {
        String id = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        if (id == null || createMob(ctx, id) == null) {
            ctx.getSource().sendFailure(Component.literal("No existe un mob editable con ese ID."));
            return 0;
        }
        GeneralConfig general = ConfigManager.general();
        general.mobAttributeOverrides.remove(id);
        general.mobEffectOverrides.remove(id);
        general.mobExplosionOverrides.remove(id);
        general.mobAggressionOverrides.remove(id);
        ConfigManager.saveGeneral();
        for (LevelConfig level : ConfigManager.levels()) {
            if (level.mobOverrides != null) level.mobOverrides.remove(id);
        }
        ConfigManager.saveLevels();
        MobLootManager.reset(id);
        int updated = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer(), id);
        ProgressionManager.refresh(ctx.getSource().getServer(), true);
        ok(ctx, "Restablecidos atributos, efectos y botín original de " + id
                + ". Se conservan los multiplicadores generales de la etapa activa. Mobs recargados: " + updated + ".");
        return 1;
    }

    private static int setMobEffect(CommandContext<CommandSourceStack> ctx) {
        String mobId = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        String rawEffect = StringArgumentType.getString(ctx, "effect");
        ResourceLocation effectId = ResourceLocation.tryParse(rawEffect);
        if (mobId == null || createMob(ctx, mobId) == null || effectId == null
                || BuiltInRegistries.MOB_EFFECT.getHolder(effectId).isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("El mob o el efecto indicado no existe."));
            return 0;
        }
        int level = IntegerArgumentType.getInteger(ctx, "level");
        double chance = DoubleArgumentType.getDouble(ctx, "chance");
        GeneralConfig config = ConfigManager.general();
        List<GeneralConfig.MobEffectOverride> effects = config.mobEffectOverrides
                .computeIfAbsent(mobId, ignored -> new java.util.ArrayList<>());
        effects.removeIf(entry -> entry != null && effectId.toString().equals(entry.effect));
        effects.add(new GeneralConfig.MobEffectOverride(effectId.toString(), level - 1, chance));
        ConfigManager.saveGeneral();
        int updated = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer(), mobId);
        ok(ctx, "Efecto " + effectId + " configurado para " + mobId + ": nivel " + level
                + ", probabilidad " + formatNumber(chance) + "%. Recargados " + updated + " mobs.");
        return 1;
    }

    private static int clearOneMobEffect(CommandContext<CommandSourceStack> ctx) {
        String mobId = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        ResourceLocation effectId = ResourceLocation.tryParse(StringArgumentType.getString(ctx, "effect"));
        if (mobId == null || effectId == null) {
            ctx.getSource().sendFailure(Component.literal("Mob o efecto no válido."));
            return 0;
        }
        List<GeneralConfig.MobEffectOverride> effects = ConfigManager.general().mobEffectOverrides.get(mobId);
        if (effects != null) {
            effects.removeIf(entry -> entry != null && effectId.toString().equals(entry.effect));
            if (effects.isEmpty()) ConfigManager.general().mobEffectOverrides.remove(mobId);
        }
        ConfigManager.saveGeneral();
        int updated = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer(), mobId);
        ok(ctx, "El efecto " + effectId + " se ha eliminado de " + mobId + ". Recargados " + updated + " mobs.");
        return 1;
    }

    private static int clearAllMobEffects(CommandContext<CommandSourceStack> ctx) {
        String mobId = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        if (mobId == null || createMob(ctx, mobId) == null) {
            ctx.getSource().sendFailure(Component.literal("No existe un mob editable con ese ID."));
            return 0;
        }
        ConfigManager.general().mobEffectOverrides.remove(mobId);
        ConfigManager.saveGeneral();
        int updated = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer(), mobId);
        ok(ctx, "Se han eliminado todos los efectos personalizados de " + mobId + ". Recargados " + updated + " mobs.");
        return 1;
    }

    private static int reloadAllMobs(CommandContext<CommandSourceStack> ctx) {
        int count = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer());
        ok(ctx, "Recargados los atributos personalizados de " + count + " mobs cargados (todos los tipos).");
        return count;
    }

    private static int reloadOneMob(CommandContext<CommandSourceStack> ctx) {
        String id = normalizeEntityId(StringArgumentType.getString(ctx, "mob"));
        if (id == null || createMob(ctx, id) == null) {
            ctx.getSource().sendFailure(Component.literal("No existe un mob editable con ese ID."));
            return 0;
        }
        int count = MobMechanics.reloadConfiguredAttributes(ctx.getSource().getServer(), id);
        ok(ctx, "Recargados los atributos de " + count + " ejemplares cargados de " + id + ".");
        return count;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> playerCommand() {
        var attributeSuggestions = (com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack>)
                (ctx, builder) -> SharedSuggestionProvider.suggest(
                        BuiltInRegistries.ATTRIBUTE.keySet().stream().map(ResourceLocation::toString), builder);
        var editPlayer = Commands.argument("player", GameProfileArgument.gameProfile())
                .then(Commands.argument("attribute", StringArgumentType.word())
                        .suggests(attributeSuggestions)
                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(-1024.0, 1024.0))
                                .executes(DifficultyCommand::editPlayerAttribute)));
        var editEveryone = Commands.literal("everyone")
                .then(Commands.argument("attribute", StringArgumentType.word())
                        .suggests(attributeSuggestions)
                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(-1024.0, 1024.0))
                                .executes(DifficultyCommand::editEveryoneAttribute)));
        return Commands.literal("player")
                .then(Commands.literal("inv")
                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .executes(DifficultyCommand::openPlayerInventory)))
                .then(Commands.literal("edit").then(editEveryone).then(editPlayer))
                .then(Commands.literal("info")
                        .then(Commands.literal("everyone").executes(DifficultyCommand::playerEveryoneInfo))
                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .executes(DifficultyCommand::playerInfo)))
                .then(Commands.literal("reload")
                        .executes(DifficultyCommand::reloadAllPlayers)
                        .then(Commands.literal("everyone").executes(DifficultyCommand::reloadAllPlayers))
                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .executes(DifficultyCommand::reloadSelectedPlayers)));
    }

    private static int openPlayerInventory(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer admin = ctx.getSource().getPlayerOrException();
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        if (profiles.size() != 1) {
            ctx.getSource().sendFailure(Component.literal("Selecciona exactamente un jugador."));
            return 0;
        }
        GameProfile profile = profiles.iterator().next();
        ServerPlayer target = ctx.getSource().getServer().getPlayerList().getPlayer(profile.getId());
        if (target == null) {
            ctx.getSource().sendFailure(Component.literal("El jugador debe estar conectado para abrir su inventario."));
            return 0;
        }
        admin.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, adminInventory, opener) -> net.minecraft.world.inventory.ChestMenu.sixRows(
                        syncId, target.getInventory(), new net.minecraft.world.SimpleContainer(54)),
                Component.literal("Inventario de " + target.getGameProfile().getName())));
        ok(ctx, "Abriendo el inventario real de " + target.getGameProfile().getName() + ".");
        return 1;
    }

    private static int editEveryoneAttribute(CommandContext<CommandSourceStack> ctx) {
        ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(ctx, "attribute"));
        var holder = id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
        if (holder == null) {
            ctx.getSource().sendFailure(Component.literal("Ese atributo no existe."));
            return 0;
        }
        double value = DoubleArgumentType.getDouble(ctx, "amount");
        ConfigManager.general().playerAttributeOverrides
                .computeIfAbsent("everyone", ignored -> new java.util.LinkedHashMap<>())
                .put(id.toString(), value);
        ConfigManager.saveGeneral();
        ok(ctx, "Guardado " + id + " = " + formatNumber(value) + " para todos los jugadores. No se aplica todavía: usa /dm player reload o espera a que cada jugador muera.");
        return 1;
    }

    private static int editPlayerAttribute(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(ctx, "attribute"));
        var holder = id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
        if (holder == null) {
            ctx.getSource().sendFailure(Component.literal("Ese atributo no existe."));
            return 0;
        }
        double value = DoubleArgumentType.getDouble(ctx, "amount");
        int changed = 0;
        for (GameProfile profile : profiles) {
            ConfigManager.general().playerAttributeOverrides
                    .computeIfAbsent(profile.getId().toString(), ignored -> new java.util.LinkedHashMap<>())
                    .put(id.toString(), value);
            changed++;
        }
        ConfigManager.saveGeneral();
        ok(ctx, "Guardado " + id + " = " + formatNumber(value) + " para " + changed
                + " jugador(es). No se aplica todavía: usa /dm player reload <player> o espera a que muera cada jugador.");
        return changed;
    }

    private static int playerInfo(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        int shown = 0;
        for (GameProfile profile : profiles) {
            ServerPlayer online = ctx.getSource().getServer().getPlayerList().getPlayer(profile.getId());
            String key = profile.getId().toString();
            var personal = ConfigManager.general().playerAttributeOverrides.getOrDefault(key, java.util.Map.of());
            var everyone = ConfigManager.general().playerAttributeOverrides.getOrDefault("everyone", java.util.Map.of());
            ctx.getSource().sendSuccess(() -> Component.literal("Atributos guardados para " + profile.getName() + ":").withStyle(ChatFormatting.GOLD), false);
            if (online != null) {
                for (ResourceLocation attributeId : BuiltInRegistries.ATTRIBUTE.keySet().stream().sorted().toList()) {
                    var holder = BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).orElse(null);
                    if (holder == null) continue;
                    var instance = online.getAttribute(holder);
                    if (instance == null) continue;
                    double saved = personal.getOrDefault(attributeId.toString(),
                            everyone.getOrDefault(attributeId.toString(), instance.getBaseValue()));
                    String line = attributeId + " · base: " + formatNumber(instance.getBaseValue())
                            + " · guardado: " + formatNumber(saved)
                            + " · actual: " + formatNumber(instance.getValue());
                    ctx.getSource().sendSuccess(() -> Component.literal(line).withStyle(ChatFormatting.GRAY), false);
                    shown++;
                }
            } else if (personal.isEmpty() && everyone.isEmpty()) {
                ctx.getSource().sendSuccess(() -> Component.literal("No hay modificaciones guardadas. El jugador está desconectado; para consultar sus atributos en vivo debe estar conectado."), false);
            } else {
                for (var entry : everyone.entrySet()) {
                    String value = personal.containsKey(entry.getKey()) ? formatNumber(personal.get(entry.getKey())) : formatNumber(entry.getValue());
                    ctx.getSource().sendSuccess(() -> Component.literal(entry.getKey() + " = " + value + " (guardado)").withStyle(ChatFormatting.GRAY), false);
                    shown++;
                }
                for (var entry : personal.entrySet()) {
                    if (everyone.containsKey(entry.getKey())) continue;
                    ctx.getSource().sendSuccess(() -> Component.literal(entry.getKey() + " = " + formatNumber(entry.getValue()) + " (personal)").withStyle(ChatFormatting.GRAY), false);
                    shown++;
                }
            }
        }
        return shown;
    }

    private static int playerEveryoneInfo(CommandContext<CommandSourceStack> ctx) {
        var overrides = ConfigManager.general().playerAttributeOverrides.getOrDefault("everyone", java.util.Map.of());
        ctx.getSource().sendSuccess(() -> Component.literal("Atributos personalizados globales de todos los jugadores:").withStyle(ChatFormatting.GOLD), false);
        if (overrides.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("No hay atributos globales guardados."), false);
            return 0;
        }
        overrides.forEach((attribute, value) -> ctx.getSource().sendSuccess(
                () -> Component.literal(attribute + " = " + formatNumber(value)).withStyle(ChatFormatting.GRAY), false));
        return overrides.size();
    }

    private static int reloadAllPlayers(CommandContext<CommandSourceStack> ctx) {
        int count = 0;
        for (ServerPlayer player : ctx.getSource().getServer().getPlayerList().getPlayers()) {
            PlayerMechanics.reloadConfiguredAttributes(player);
            count++;
        }
        ok(ctx, "Recargados los atributos personalizados de " + count + " jugador(es) conectados.");
        return count;
    }

    private static int reloadSelectedPlayers(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        int count = 0;
        for (GameProfile profile : profiles) {
            ServerPlayer player = ctx.getSource().getServer().getPlayerList().getPlayer(profile.getId());
            if (player == null) {
                ctx.getSource().sendFailure(Component.literal("El jugador " + profile.getName() + " no está conectado; sus valores siguen guardados y se aplicarán al morir o al usar reload cuando esté conectado."));
                continue;
            }
            PlayerMechanics.reloadConfiguredAttributes(player);
            count++;
        }
        ok(ctx, "Recargados los atributos de " + count + " jugador(es) conectados.");
        return count;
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
        var addSpeed = Commands.argument("speed", DoubleArgumentType.doubleArg(0.1))
                .executes(ctx -> addScheduledCompact(ctx, false, false));
        var addDamage = Commands.argument("damage", DoubleArgumentType.doubleArg(0.1)).then(addSpeed);
        var addHealth = Commands.argument("health", DoubleArgumentType.doubleArg(0.1)).then(addDamage);
        var addMobs = Commands.argument("mobs", StringArgumentType.word()).then(addHealth);
        var addDay = Commands.argument("day", LongArgumentType.longArg(0)).then(addMobs);
        var add = Commands.literal("add")
                .then(Commands.argument("id", StringArgumentType.word()).then(addDay));

        var untilSpeed = Commands.argument("speed", DoubleArgumentType.doubleArg(0.1))
                .executes(ctx -> addScheduledCompact(ctx, true, false));
        var untilDamage = Commands.argument("damage", DoubleArgumentType.doubleArg(0.1)).then(untilSpeed);
        var untilHealth = Commands.argument("health", DoubleArgumentType.doubleArg(0.1)).then(untilDamage);
        var untilMobs = Commands.argument("mobs", StringArgumentType.word()).then(untilHealth);
        var untilEnd = Commands.argument("end", LongArgumentType.longArg(0)).then(untilMobs);
        var untilStart = Commands.argument("start", LongArgumentType.longArg(0)).then(untilEnd);
        var until = Commands.literal("until")
                .then(Commands.argument("id", StringArgumentType.word()).then(untilStart));

        var effectLevel = Commands.argument("level", IntegerArgumentType.integer(1, 11))
                .executes(ctx -> addScheduledCompact(ctx, false, true));
        var effectName = Commands.argument("effect", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                        BuiltInRegistries.MOB_EFFECT.keySet().stream().map(ResourceLocation::toString), builder))
                .then(effectLevel);
        var effectSpeed = Commands.argument("speed", DoubleArgumentType.doubleArg(0.1)).then(effectName);
        var effectDamage = Commands.argument("damage", DoubleArgumentType.doubleArg(0.1)).then(effectSpeed);
        var effectHealth = Commands.argument("health", DoubleArgumentType.doubleArg(0.1)).then(effectDamage);
        var effectMobs = Commands.argument("mobs", StringArgumentType.word()).then(effectHealth);
        var effectDay = Commands.argument("day", LongArgumentType.longArg(0)).then(effectMobs);
        var effect = Commands.literal("effect")
                .then(Commands.argument("id", StringArgumentType.word()).then(effectDay));

        var remove = Commands.literal("remove")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(DifficultyCommand::removeScheduledMobModifier));
        return Commands.literal("schedule")
                .executes(DifficultyCommand::listSchedules)
                .then(Commands.literal("list").executes(DifficultyCommand::listSchedules))
                .then(remove)
                .then(add)
                .then(until)
                .then(effect);
    }

    private static int listSchedules(CommandContext<CommandSourceStack> ctx) {
        var schedules = ConfigManager.general().scheduledMobModifiers;
        if (schedules == null || schedules.isEmpty()) {
            ok(ctx, "No hay eventos programados. Ejemplo: /dm schedule add zombie_day_20 20 zombie 1.5 1.2 1.1");
            return 1;
        }
        for (var item : schedules) {
            String end = item.endDay < 0 ? "permanente" : "hasta día " + item.endDay;
            ctx.getSource().sendSuccess(() -> Component.literal(
                    item.id + " · días " + item.startDay + "–" + end + " · mobs "
                            + String.join(",", item.mobs) + " · vida x" + item.healthMultiplier
                            + " · daño x" + item.damageMultiplier + " · velocidad x" + item.speedMultiplier
                            + " · efecto " + item.effect + " " + (item.amplifier + 1)), false);
        }
        return schedules.size();
    }

    private static int removeScheduledMobModifier(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "id");
        boolean removed = ConfigManager.general().scheduledMobModifiers.removeIf(m -> m.id.equalsIgnoreCase(id));
        if (!removed) {
            ctx.getSource().sendFailure(Component.literal("No existe un evento programado con ID " + id + "."));
            return 0;
        }
        ConfigManager.saveGeneral();
        MobMechanics.refreshScheduled(ctx.getSource().getServer(),
                ProgressionManager.currentDay(ctx.getSource().getServer()));
        ok(ctx, "Evento programado eliminado: " + id + ".");
        return 1;
    }

    private static int addScheduledCompact(CommandContext<CommandSourceStack> ctx,
                                           boolean hasEnd, boolean hasEffect) {
        String id = StringArgumentType.getString(ctx, "id");
        long start = hasEnd ? LongArgumentType.getLong(ctx, "start") : LongArgumentType.getLong(ctx, "day");
        long end = hasEnd ? LongArgumentType.getLong(ctx, "end") : -1;
        String mobs = StringArgumentType.getString(ctx, "mobs");
        double health = DoubleArgumentType.getDouble(ctx, "health");
        double damage = DoubleArgumentType.getDouble(ctx, "damage");
        double speed = DoubleArgumentType.getDouble(ctx, "speed");
        String effect = hasEffect ? StringArgumentType.getString(ctx, "effect") : "none";
        int amplifier = hasEffect ? IntegerArgumentType.getInteger(ctx, "level") - 1 : 0;
        return saveScheduledModifier(ctx, id, start, end, mobs, health, damage, speed, effect, amplifier);
    }

    private static int saveScheduledModifier(CommandContext<CommandSourceStack> ctx, String id,
                                             long start, long end, String rawMobs,
                                             double health, double damage, double speed,
                                             String effect, int amplifier) {
        if (end != -1 && end < start) {
            ctx.getSource().sendFailure(Component.literal("El día final debe ser -1 o igual/superior al inicial."));
            return 0;
        }
        List<String> targets = parseIds(rawMobs);
        if (targets.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("Indica all o IDs separados por comas."));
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
            ResourceLocation effectId = ResourceLocation.tryParse(effect);
            if (effectId == null || BuiltInRegistries.MOB_EFFECT.getOptional(effectId).isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("Efecto desconocido: " + effect));
                return 0;
            }
        }
        var config = ConfigManager.general();
        if (config.scheduledMobModifiers.stream().anyMatch(m -> m.id.equalsIgnoreCase(id))) {
            ctx.getSource().sendFailure(Component.literal("Ya existe el ID " + id + ". Elimínalo antes de crearlo de nuevo."));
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
        MobMechanics.refreshScheduled(ctx.getSource().getServer(),
                ProgressionManager.currentDay(ctx.getSource().getServer()));
        ok(ctx, "Evento " + id + " guardado: día " + start + "–"
                + (end < 0 ? "permanente" : end) + ", mobs " + String.join(",", targets) + ".");
        return 1;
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
