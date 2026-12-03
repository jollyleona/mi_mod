package com.nocodecrafter.mi_mod.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;

public final class DungeonCommand {
    private DungeonCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var chance = Commands.literal("chance")
                .then(Commands.argument("percent", DoubleArgumentType.doubleArg(0, 100))
                        .executes(ctx -> {
                            String dungeonId = StringArgumentType.getString(ctx, "dungeon");
                            double value = DoubleArgumentType.getDouble(ctx, "percent");
                            if (!DungeonManager.setSpawnChance(dungeonId, value)) {
                                ctx.getSource().sendFailure(Component.literal("Dungeon desconocida o probabilidad no válida."));
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Probabilidad de " + dungeonId + ": " + value + "% por intento.")
                                    .withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }));

        var spawnrate = Commands.literal("spawnrate")
                .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 1440))
                        .executes(ctx -> {
                            String dungeonId = StringArgumentType.getString(ctx, "dungeon");
                            int minutes = IntegerArgumentType.getInteger(ctx, "minutes");
                            if (!DungeonManager.setSpawnRateMinutes(dungeonId, minutes)) {
                                ctx.getSource().sendFailure(Component.literal("Dungeon desconocida o intervalo no válido."));
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    dungeonId + " intentará aparecer cada " + minutes
                                            + " minutos de tiempo real del servidor, con tiradas independientes por jugador.")
                                    .withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }));

        var open = Commands.literal("open")
                .executes(ctx -> {
                    if (!ctx.getSource().isPlayer()) {
                        ctx.getSource().sendFailure(Component.literal("Este comando requiere un jugador."));
                        return 0;
                    }
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    String dungeonId = StringArgumentType.getString(ctx, "dungeon");
                    String result = DungeonManager.openDungeon(player, dungeonId);
                    boolean ok = result.startsWith("OK:");
                    if (ok) ctx.getSource().sendSuccess(() -> Component.literal(result.substring(3).trim())
                            .withStyle(ChatFormatting.GREEN), false);
                    else ctx.getSource().sendFailure(Component.literal(result.substring(6).trim()));
                    return ok ? 1 : 0;
                });

        var adventure = Commands.literal("adventure")
                .then(Commands.argument("enabled", BoolArgumentType.bool())
                        .executes(ctx -> {
                            String dungeonId = StringArgumentType.getString(ctx, "dungeon");
                            if (!DungeonManager.isSupportedDungeon(dungeonId)) {
                                ctx.getSource().sendFailure(Component.literal("Dungeon desconocida."));
                                return 0;
                            }
                            boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
                            DungeonManager.setAdventureMode(ctx.getSource().getServer(), enabled);
                            ctx.getSource().sendSuccess(() -> Component.literal(enabled
                                    ? "Modo aventura activado para " + dungeonId + "."
                                    : "Modo aventura desactivado; se conserva el modo de juego de entrada.")
                                    .withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }));

        var mobGroups = Commands.argument("mob_groups", IntegerArgumentType.integer(1, 20))
                .executes(ctx -> {
                    String dungeonId = StringArgumentType.getString(ctx, "dungeon");
                    if (!DungeonManager.isSupportedDungeon(dungeonId)) {
                        ctx.getSource().sendFailure(Component.literal("Dungeon desconocida."));
                        return 0;
                    }
                    double health = DoubleArgumentType.getDouble(ctx, "health");
                    double damage = DoubleArgumentType.getDouble(ctx, "damage");
                    double speed = DoubleArgumentType.getDouble(ctx, "speed");
                    int groups = IntegerArgumentType.getInteger(ctx, "mob_groups");
                    DungeonManager.setMineDifficulty(health, damage, speed, groups);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "Dificultad de " + dungeonId + " actualizada: " + DungeonManager.mineDifficulty())
                            .withStyle(ChatFormatting.GREEN), true);
                    return 1;
                });
        var speed = Commands.argument("speed", DoubleArgumentType.doubleArg(0.1, 10)).then(mobGroups);
        var damage = Commands.argument("damage", DoubleArgumentType.doubleArg(0.1, 20)).then(speed);
        var health = Commands.argument("health", DoubleArgumentType.doubleArg(0.1, 20)).then(damage);
        var difficulty = Commands.literal("difficulty").then(health);

        var roomPool = Commands.literal("room")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(DungeonManager.roomPoolList())
                            .withStyle(ChatFormatting.YELLOW), false);
                    return 1;
                })
                .then(Commands.literal("add")
                        .then(Commands.argument("room_name", StringArgumentType.word())
                                .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0, 1_000_000_000))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            String result = DungeonManager.addCurrentMirrorRoom(player,
                                                    StringArgumentType.getString(ctx, "room_name"),
                                                    DoubleArgumentType.getDouble(ctx, "weight"));
                                            boolean ok = result.startsWith("OK:");
                                            sendResult(ctx.getSource(), result, ok);
                                            return ok ? 1 : 0;
                                        }))))
                .then(Commands.literal("create")
                        .then(Commands.argument("room_name", StringArgumentType.word())
                                .then(Commands.argument("size_x", IntegerArgumentType.integer(11, 31))
                                        .then(Commands.argument("size_y", IntegerArgumentType.integer(7, 32))
                                                .then(Commands.argument("size_z", IntegerArgumentType.integer(11, 31))
                                                        .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0, 1_000_000_000))
                                                                .executes(ctx -> {
                                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                                    String result = DungeonManager.createCurrentMirrorRoom(player,
                                                                            StringArgumentType.getString(ctx, "room_name"),
                                                                            IntegerArgumentType.getInteger(ctx, "size_x"),
                                                                            IntegerArgumentType.getInteger(ctx, "size_y"),
                                                                            IntegerArgumentType.getInteger(ctx, "size_z"),
                                                                            DoubleArgumentType.getDouble(ctx, "weight"));
                                                                    boolean ok = result.startsWith("OK:");
                                                                    sendResult(ctx.getSource(), result, ok);
                                                                    return ok ? 1 : 0;
                                                                })))))))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            String result = DungeonManager.reloadCurrentMirrorRoom(
                                    ctx.getSource().getPlayerOrException());
                            boolean ok = result.startsWith("OK:");
                            sendResult(ctx.getSource(), result, ok);
                            return ok ? 1 : 0;
                        })
                        .then(Commands.literal("all").executes(ctx -> {
                            String result = DungeonManager.reloadAllMirrorRooms();
                            boolean ok = result.startsWith("OK:");
                            sendResult(ctx.getSource(), result, ok);
                            return ok ? 1 : 0;
                        }))
                        .then(Commands.argument("room_name", StringArgumentType.word())
                                .suggests((ctx, builder) -> suggestRoomIds(builder.getRemainingLowerCase(), builder))
                                .executes(ctx -> {
                                    String result = DungeonManager.reloadMirrorRoom(
                                            StringArgumentType.getString(ctx, "room_name"));
                                    boolean ok = result.startsWith("OK:");
                                    sendResult(ctx.getSource(), result, ok);
                                    return ok ? 1 : 0;
                                })))
                .then(Commands.literal("remove")
                        .executes(ctx -> {
                            String result = DungeonManager.removeCurrentMirrorRoom(
                                    ctx.getSource().getPlayerOrException());
                            boolean ok = result.startsWith("OK:");
                            sendResult(ctx.getSource(), result, ok);
                            return ok ? 1 : 0;
                        })
                        .then(Commands.argument("room_name", StringArgumentType.word())
                                .suggests((ctx, builder) -> suggestRoomIds(builder.getRemainingLowerCase(), builder))
                                .executes(ctx -> {
                                    String result = DungeonManager.removeMirrorRoom(
                                            StringArgumentType.getString(ctx, "room_name"));
                                    boolean ok = result.startsWith("OK:");
                                    sendResult(ctx.getSource(), result, ok);
                                    return ok ? 1 : 0;
                                })))
                .then(Commands.literal("edit")
                        .executes(ctx -> {
                            String result = DungeonManager.describeCurrentMirrorRoomEdit(
                                    ctx.getSource().getPlayerOrException());
                            sendResult(ctx.getSource(), result, result.startsWith("OK:"));
                            return result.startsWith("ERROR:") ? 0 : 1;
                        })
                        .then(Commands.literal("rename")
                                .then(Commands.argument("new_name", StringArgumentType.word())
                                        .executes(ctx -> {
                                            String result = DungeonManager.renameCurrentMirrorRoom(
                                                    ctx.getSource().getPlayerOrException(),
                                                    StringArgumentType.getString(ctx, "new_name"));
                                            boolean ok = result.startsWith("OK:");
                                            sendResult(ctx.getSource(), result, ok);
                                            return ok ? 1 : 0;
                                        })))
                        .then(Commands.literal("chance")
                                .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0, 1_000_000_000))
                                        .executes(ctx -> {
                                            String result = DungeonManager.setCurrentMirrorRoomWeight(
                                                    ctx.getSource().getPlayerOrException(),
                                                    DoubleArgumentType.getDouble(ctx, "weight"));
                                            boolean ok = result.startsWith("OK:");
                                            sendResult(ctx.getSource(), result, ok);
                                            return ok ? 1 : 0;
                                        })))
                        .then(Commands.argument("room_name", StringArgumentType.word())
                                .suggests((ctx, builder) -> suggestRoomIds(builder.getRemainingLowerCase(), builder))
                                .executes(ctx -> {
                                    String result = DungeonManager.describeMirrorRoomEdit(
                                            StringArgumentType.getString(ctx, "room_name"));
                                    sendResult(ctx.getSource(), result, result.startsWith("OK:"));
                                    return result.startsWith("ERROR:") ? 0 : 1;
                                })
                                .then(Commands.literal("rename")
                                        .then(Commands.argument("new_name", StringArgumentType.word())
                                                .executes(ctx -> {
                                                    String result = DungeonManager.renameMirrorRoom(
                                                            StringArgumentType.getString(ctx, "room_name"),
                                                            StringArgumentType.getString(ctx, "new_name"));
                                                    boolean ok = result.startsWith("OK:");
                                                    sendResult(ctx.getSource(), result, ok);
                                                    return ok ? 1 : 0;
                                                })))
                                .then(Commands.literal("chance")
                                        .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0, 1_000_000_000))
                                                .executes(ctx -> {
                                                    String result = DungeonManager.setMirrorRoomWeight(
                                                            StringArgumentType.getString(ctx, "room_name"),
                                                            DoubleArgumentType.getDouble(ctx, "weight"));
                                                    boolean ok = result.startsWith("OK:");
                                                    sendResult(ctx.getSource(), result, ok);
                                                    return ok ? 1 : 0;
                                                })))));
        
        var gatePool = Commands.literal("gate")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(DungeonManager.gatePoolList())
                            .withStyle(ChatFormatting.YELLOW), false);
                    return 1;
                })
                .then(Commands.literal("add")
                        .then(Commands.argument("gate_name", StringArgumentType.word())
                                .then(Commands.argument("chance_percent", DoubleArgumentType.doubleArg(0, 100))
                                        .then(Commands.argument("teleport_block", StringArgumentType.word())
                                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                        net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet().stream()
                                                                .map(net.minecraft.resources.ResourceLocation::toString), builder))
                                                .executes(ctx -> {
                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                    String result = DungeonManager.addCurrentMirrorGate(player,
                                                            StringArgumentType.getString(ctx, "gate_name"),
                                                            DoubleArgumentType.getDouble(ctx, "chance_percent"),
                                                            StringArgumentType.getString(ctx, "teleport_block"));
                                                    boolean ok = result.startsWith("OK:");
                                                    sendResult(ctx.getSource(), result, ok);
                                                    return ok ? 1 : 0;
                                                })))))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            String result = DungeonManager.reloadCurrentMirrorGate(
                                    ctx.getSource().getPlayerOrException());
                            boolean ok = result.startsWith("OK:");
                            sendResult(ctx.getSource(), result, ok);
                            return ok ? 1 : 0;
                        })
                        .then(Commands.literal("all").executes(ctx -> {
                            String result = DungeonManager.reloadAllMirrorGates();
                            boolean ok = result.startsWith("OK:");
                            sendResult(ctx.getSource(), result, ok);
                            return ok ? 1 : 0;
                        })))
                .then(Commands.literal("all").then(Commands.literal("reload").executes(ctx -> {
                    String result = DungeonManager.reloadAllMirrorGates();
                    boolean ok = result.startsWith("OK:");
                    sendResult(ctx.getSource(), result, ok);
                    return ok ? 1 : 0;
                })))
                .then(Commands.literal("remove")
                        .executes(ctx -> {
                            String result = DungeonManager.removeCurrentMirrorGate(
                                    ctx.getSource().getPlayerOrException());
                            boolean ok = result.startsWith("OK:");
                            sendResult(ctx.getSource(), result, ok);
                            return ok ? 1 : 0;
                        })
                        .then(Commands.argument("gate_name", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        DungeonManager.gatePoolIds().stream()
                                                .filter(id -> id.startsWith(builder.getRemainingLowerCase())), builder))
                                .executes(ctx -> {
                                    String result = DungeonManager.removeMirrorGate(
                                            StringArgumentType.getString(ctx, "gate_name"));
                                    boolean ok = result.startsWith("OK:");
                                    sendResult(ctx.getSource(), result, ok);
                                    return ok ? 1 : 0;
                                })))
                .then(Commands.argument("gate_name", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                DungeonManager.gatePoolIds().stream()
                                        .filter(id -> id.startsWith(builder.getRemainingLowerCase())), builder))
                        .then(Commands.literal("edit")
                                .then(Commands.argument("chance_percent", DoubleArgumentType.doubleArg(0, 100))
                                        .executes(ctx -> {
                                            String gateName = StringArgumentType.getString(ctx, "gate_name");
                                            double chancePercentValue = DoubleArgumentType.getDouble(ctx, "chance_percent");
                                            boolean updated = DungeonManager.setGateChancePercent(gateName, chancePercentValue);
                                            if (updated) {
                                                ctx.getSource().sendSuccess(() -> Component.literal(
                                                        "Probabilidad del portal " + gateName + " actualizada a " + chancePercentValue + "%.")
                                                        .withStyle(ChatFormatting.GREEN), false);
                                                return 1;
                                            }
                                            ctx.getSource().sendFailure(Component.literal(
                                                    "Portal desconocido o el total de probabilidades superaría el 100%."));
                                            return 0;
                                        })))
                        .then(Commands.literal("reload").executes(ctx -> {
                            String result = DungeonManager.reloadMirrorGate(
                                    StringArgumentType.getString(ctx, "gate_name"));
                            boolean ok = result.startsWith("OK:");
                            sendResult(ctx.getSource(), result, ok);
                            return ok ? 1 : 0;
                        })));

        var mirror = Commands.literal("mirror")
                .executes(ctx -> {
                    if (!ctx.getSource().isPlayer()) {
                        ctx.getSource().sendFailure(Component.literal("Este comando requiere un jugador."));
                        return 0;
                    }
                    if (!DungeonManager.isSupportedDungeon(StringArgumentType.getString(ctx, "dungeon"))) {
                        ctx.getSource().sendFailure(Component.literal("Dungeon desconocida."));
                        return 0;
                    }
                    DungeonManager.teleportToMirror(ctx.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.literal("exit").executes(ctx -> {
                    if (!ctx.getSource().isPlayer()) {
                        ctx.getSource().sendFailure(Component.literal("Este comando requiere un jugador."));
                        return 0;
                    }
                    if (!DungeonManager.isSupportedDungeon(StringArgumentType.getString(ctx, "dungeon"))) {
                        ctx.getSource().sendFailure(Component.literal("Dungeon desconocida."));
                        return 0;
                    }
                    DungeonManager.leaveMirror(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(roomPool)
                .then(gatePool);

        var rooms = Commands.literal("rooms")
                .executes(ctx -> {
                    String dungeonName = StringArgumentType.getString(ctx, "dungeon");
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            DungeonManager.roomGenerationSettings(dungeonName) + "\n"
                                    + DungeonManager.roomPoolList()).withStyle(ChatFormatting.AQUA), false);
                    return 1;
                })
                .then(Commands.argument("min", IntegerArgumentType.integer(3, 20))
                        .then(Commands.argument("max", IntegerArgumentType.integer(3, 20))
                                .executes(ctx -> {
                                    String dungeonName = StringArgumentType.getString(ctx, "dungeon");
                                    int min = IntegerArgumentType.getInteger(ctx, "min");
                                    int max = IntegerArgumentType.getInteger(ctx, "max");
                                    if (!DungeonManager.setRoomCountRange(dungeonName, min, max)) {
                                        ctx.getSource().sendFailure(Component.literal(
                                                "Rango inválido: mínimo 3, máximo 20 y min no puede superar max."));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Número de salas de " + dungeonName + ": " + min + "–" + max + ".")
                                            .withStyle(ChatFormatting.GREEN), true);
                                    return 1;
                                })));

        var corridor = Commands.literal("corridor")
                .executes(ctx -> {
                    String dungeonName = StringArgumentType.getString(ctx, "dungeon");
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            DungeonManager.corridorGenerationSettings(dungeonName))
                            .withStyle(ChatFormatting.AQUA), false);
                    return 1;
                })
                .then(Commands.argument("min", IntegerArgumentType.integer(7, 22))
                        .then(Commands.argument("max", IntegerArgumentType.integer(7, 22))
                                .executes(ctx -> {
                                    String dungeonName = StringArgumentType.getString(ctx, "dungeon");
                                    int min = IntegerArgumentType.getInteger(ctx, "min");
                                    int max = IntegerArgumentType.getInteger(ctx, "max");
                                    if (!DungeonManager.setCorridorLengthRange(dungeonName, min, max)) {
                                        ctx.getSource().sendFailure(Component.literal(
                                                "Rango inválido: entre 7 y 22 bloques y min no puede superar max."));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Longitud de pasillos de " + dungeonName + ": " + min + "–" + max + " bloques.")
                                            .withStyle(ChatFormatting.GREEN), true);
                                    return 1;
                                })));

        var dungeonId = Commands.argument("dungeon", StringArgumentType.word())
                .suggests((ctx, builder) -> suggestDungeonIds(builder.getRemainingLowerCase(), builder))
                .then(rooms)
                .then(corridor)
                .then(chance)
                .then(spawnrate)
                .then(open)
                .then(adventure)
                .then(difficulty)
                .then(mirror)
                .then(Commands.literal("close").executes(ctx -> {
                    String dungeonName = StringArgumentType.getString(ctx, "dungeon");
                    if (!DungeonManager.isSupportedDungeon(dungeonName)) {
                        ctx.getSource().sendFailure(Component.literal("Dungeon desconocida."));
                        return 0;
                    }
                    int closed = DungeonManager.closeDungeons(ctx.getSource().getServer(), dungeonName);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "Se han cerrado " + closed + " mazmorra(s) del tipo " + dungeonName + ".")
                            .withStyle(ChatFormatting.GREEN), true);
                    return 1;
                }));

        var info = Commands.literal("info").executes(ctx -> {
            ctx.getSource().sendSuccess(() -> Component.literal("Mazmorras activas: " + DungeonManager.activeCount()
                    + " · Minas: " + DungeonManager.spawnChance("mines") + "% cada "
                    + DungeonManager.spawnRateMinutes("mines") + " minutos, por jugador"
                    + " · Modo aventura: " + DungeonManager.adventureEnabled()
                    + "\n" + DungeonManager.mineDifficulty()).withStyle(ChatFormatting.AQUA), false);
            return 1;
        });

        var closeAll = Commands.literal("close").executes(ctx -> {
            int closed = DungeonManager.closeDungeons(ctx.getSource().getServer(), null);
            ctx.getSource().sendSuccess(() -> Component.literal(
                    "Se han cerrado " + closed + " mazmorra(s) activas.")
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        });

        var dungeon = Commands.literal("dungeon")
                .then(closeAll)
                .then(dungeonId)
                .then(info);
        dispatcher.register(Commands.literal("dm").requires(source -> source.hasPermission(2)).then(dungeon));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestDungeonIds(
            String prefix, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        List<String> matches = DungeonManager.supportedDungeonIds().stream()
                .map(id -> id.toLowerCase(Locale.ROOT))
                .filter(id -> id.startsWith(prefix))
                .sorted().toList();
        return SharedSuggestionProvider.suggest(matches, builder);
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestRoomIds(
            String prefix, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        List<String> matches = DungeonManager.roomPoolIds().stream()
                .map(id -> id.toLowerCase(Locale.ROOT))
                .filter(id -> id.startsWith(prefix))
                .sorted().toList();
        return SharedSuggestionProvider.suggest(matches, builder);
    }

    private static void sendResult(CommandSourceStack source, String result, boolean success) {
        String message = result.substring(result.indexOf(':') + 1).trim();
        if (success) source.sendSuccess(() -> Component.literal(message).withStyle(ChatFormatting.GREEN), false);
        else source.sendFailure(Component.literal(message));
    }
}
