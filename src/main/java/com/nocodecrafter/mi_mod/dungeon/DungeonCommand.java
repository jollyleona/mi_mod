package com.nocodecrafter.mi_mod.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class DungeonCommand {
    private DungeonCommand() {}
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("dm").requires(source -> source.hasPermission(2))
                .then(Commands.literal("dungeon")
                    .then(Commands.literal("chance")
                        .then(Commands.argument("percent", DoubleArgumentType.doubleArg(0, 100))
                            .executes(ctx -> {
                                double value=DoubleArgumentType.getDouble(ctx,"percent");
                                DungeonManager.setSpawnChance(value);
                                ctx.getSource().sendSuccess(() -> Component.literal("Probabilidad de aparición aleatoria: "+value+"% por intervalo de 10 minutos.").withStyle(ChatFormatting.GREEN),true);
                                return 1;
                            })))
                    .then(Commands.literal("adventure")
                        .then(Commands.argument("enabled", BoolArgumentType.bool())
                            .executes(ctx -> {
                                boolean enabled=BoolArgumentType.getBool(ctx,"enabled");
                                DungeonManager.setAdventureMode(ctx.getSource().getServer(),enabled);
                                ctx.getSource().sendSuccess(() -> Component.literal(enabled
                                        ? "Modo aventura activado para las dungeons." : "Modo aventura desactivado; se conserva el modo de juego de entrada.")
                                        .withStyle(ChatFormatting.GREEN),true);
                                return 1;
                            })))
                    .then(Commands.literal("difficulty")
                        .then(Commands.literal("mines")
                            .then(Commands.argument("health",DoubleArgumentType.doubleArg(0.1,20))
                                .then(Commands.argument("damage",DoubleArgumentType.doubleArg(0.1,20))
                                    .then(Commands.argument("speed",DoubleArgumentType.doubleArg(0.1,10))
                                        .then(Commands.argument("mob_groups",IntegerArgumentType.integer(1,20))
                                            .executes(ctx -> {
                                                double h=DoubleArgumentType.getDouble(ctx,"health");
                                                double d=DoubleArgumentType.getDouble(ctx,"damage");
                                                double s=DoubleArgumentType.getDouble(ctx,"speed");
                                                int m=IntegerArgumentType.getInteger(ctx,"mob_groups");
                                                DungeonManager.setMineDifficulty(h,d,s,m);
                                                ctx.getSource().sendSuccess(() -> Component.literal("Dificultad de Minas actualizada: "+DungeonManager.mineDifficulty()).withStyle(ChatFormatting.GREEN),true);
                                                return 1;
                                            }))))))
                    .then(Commands.literal("mirror")
                        .then(Commands.literal("mines").executes(ctx -> {
                            if (!ctx.getSource().isPlayer()) return 0;
                            DungeonManager.teleportToMirror(ctx.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(Commands.literal("exit").executes(ctx -> {
                            if (!ctx.getSource().isPlayer()) return 0;
                            DungeonManager.leaveMirror(ctx.getSource().getPlayerOrException());
                            return 1;
                        })))
                    .then(Commands.literal("room")
                        .then(Commands.literal("list").executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal(DungeonManager.roomList()).withStyle(ChatFormatting.YELLOW),false);
                            return 1;
                        })))
                    .then(Commands.literal("info").executes(ctx -> {
                        ctx.getSource().sendSuccess(() -> Component.literal("Mazmorras activas: "+DungeonManager.activeCount()
                                +" · Probabilidad aleatoria: "+DungeonManager.spawnChance()+"% · Modo aventura: "+DungeonManager.adventureEnabled()
                                +"\n"+DungeonManager.mineDifficulty()).withStyle(ChatFormatting.AQUA),false);
                        return 1;
                    }))));
    }
}
