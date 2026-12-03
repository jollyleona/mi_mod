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
                            double value = DoubleArgumentType.getDouble(ctx, "percent");
                            DungeonManager.setSpawnChance(value);
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Probabilidad de aparición aleatoria: " + value + "% por intervalo de 10 minutos.")
                                    .withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }));

        var adventure = Commands.literal("adventure")
                .then(Commands.argument("enabled", BoolArgumentType.bool())
                        .executes(ctx -> {
                            boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
                            DungeonManager.setAdventureMode(ctx.getSource().getServer(), enabled);
                            ctx.getSource().sendSuccess(() -> Component.literal(enabled
                                    ? "Modo aventura activado para las dungeons."
                                    : "Modo aventura desactivado; se conserva el modo de juego de entrada.")
                                    .withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }));

        var mobGroups = Commands.argument("mob_groups", IntegerArgumentType.integer(1, 20))
                .executes(ctx -> {
                    double health = DoubleArgumentType.getDouble(ctx, "health");
                    double damage = DoubleArgumentType.getDouble(ctx, "damage");
                    double speed = DoubleArgumentType.getDouble(ctx, "speed");
                    int groups = IntegerArgumentType.getInteger(ctx, "mob_groups");
                    DungeonManager.setMineDifficulty(health, damage, speed, groups);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "Dificultad de Minas actualizada: " + DungeonManager.mineDifficulty())
                            .withStyle(ChatFormatting.GREEN), true);
                    return 1;
                });
        var speed = Commands.argument("speed", DoubleArgumentType.doubleArg(0.1, 10)).then(mobGroups);
        var damage = Commands.argument("damage", DoubleArgumentType.doubleArg(0.1, 20)).then(speed);
        var health = Commands.argument("health", DoubleArgumentType.doubleArg(0.1, 20)).then(damage);
        var minesDifficulty = Commands.literal("mines").then(health);
        var difficulty = Commands.literal("difficulty").then(minesDifficulty);

        var roomPool = Commands.literal("room")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(DungeonManager.roomPoolList())
                            .withStyle(ChatFormatting.YELLOW), false);
                    return 1;
                })
                .then(Commands.literal("add").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    String result = DungeonManager.addCurrentMirrorRoom(player);
                    boolean ok = result.startsWith("OK:");
                    ctx.getSource().sendSuccess(() -> Component.literal(result.substring(result.indexOf(':') + 1).trim())
                            .withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED), false);
                    return ok ? 1 : 0;
                }))
                .then(Commands.literal("remove").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    String result = DungeonManager.removeCurrentMirrorRoom(player);
                    boolean ok = result.startsWith("OK:");
                    ctx.getSource().sendSuccess(() -> Component.literal(result.substring(result.indexOf(':') + 1).trim())
                            .withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED), false);
                    return ok ? 1 : 0;
                }))
                .then(Commands.argument("room", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            String prefix = builder.getRemainingLowerCase();
                            List<String> matches = DungeonManager.roomPoolIds().stream()
                                    .map(id -> id.toLowerCase(Locale.ROOT))
                                    .filter(id -> id.startsWith(prefix))
                                    .sorted().toList();
                            return SharedSuggestionProvider.suggest(matches, builder);
                        })
                        .then(Commands.literal("edit")
                                .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0, 1000))
                                        .executes(ctx -> {
                                            String roomId = StringArgumentType.getString(ctx, "room");
                                            double weight = DoubleArgumentType.getDouble(ctx, "weight");
                                            boolean updated = DungeonManager.setRoomWeight(roomId, weight);
                                            if (updated) {
                                                ctx.getSource().sendSuccess(() -> Component.literal(
                                                        "Peso de " + roomId + " actualizado a " + weight + ".")
                                                        .withStyle(ChatFormatting.GREEN), false);
                                                return 1;
                                            }
                                            ctx.getSource().sendFailure(Component.literal(
                                                    "Sala desconocida o no puedes desactivar la última plantilla habilitada."));
                                            return 0;
                                        }))));

        var mirror = Commands.literal("mirror")
                .then(Commands.argument("dungeon", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            String prefix = builder.getRemainingLowerCase();
                            List<String> matches = List.of("mines").stream()
                                    .filter(id -> id.startsWith(prefix))
                                    .toList();
                            return SharedSuggestionProvider.suggest(matches, builder);
                        })
                        .executes(ctx -> {
                            String dungeonId = StringArgumentType.getString(ctx, "dungeon");
                            if (!DungeonManager.isSupportedDungeon(dungeonId)) {
                                ctx.getSource().sendFailure(Component.literal("Dungeon desconocida. Disponible: mines."));
                                return 0;
                            }
                            if (!ctx.getSource().isPlayer()) {
                                ctx.getSource().sendFailure(Component.literal("Este comando requiere un jugador."));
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
                            DungeonManager.leaveMirror(ctx.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(roomPool));

        var open = Commands.literal("open")
                .then(Commands.argument("dungeon", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            String prefix = builder.getRemainingLowerCase();
                            List<String> matches = List.of("mines").stream()
                                    .filter(id -> id.startsWith(prefix))
                                    .toList();
                            return SharedSuggestionProvider.suggest(matches, builder);
                        })
                        .executes(ctx -> {
                            if (!ctx.getSource().isPlayer()) {
                                ctx.getSource().sendFailure(Component.literal("Este comando requiere un jugador."));
                                return 0;
                            }
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            String result = DungeonManager.openDungeon(player,
                                    StringArgumentType.getString(ctx, "dungeon"));
                            boolean ok = result.startsWith("OK:");
                            if (ok) ctx.getSource().sendSuccess(() -> Component.literal(result.substring(3).trim())
                                    .withStyle(ChatFormatting.GREEN), false);
                            else ctx.getSource().sendFailure(Component.literal(result.substring(6).trim()));
                            return ok ? 1 : 0;
                        }));

        var info = Commands.literal("info").executes(ctx -> {
            ctx.getSource().sendSuccess(() -> Component.literal("Mazmorras activas: " + DungeonManager.activeCount()
                    + " · Probabilidad aleatoria: " + DungeonManager.spawnChance() + "% (tirada cada 10 minutos)"
                    + " · Modo aventura: " + DungeonManager.adventureEnabled()
                    + "\n" + DungeonManager.mineDifficulty()).withStyle(ChatFormatting.AQUA), false);
            return 1;
        });

        var dungeon = Commands.literal("dungeon")
                .then(chance)
                .then(adventure)
                .then(difficulty)
                .then(mirror)
                .then(open)
                .then(info);
        dispatcher.register(Commands.literal("dm").requires(source -> source.hasPermission(2)).then(dungeon));
    }
}
