package com.nocodecrafter.mi_mod.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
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
                                double value = DoubleArgumentType.getDouble(ctx, "percent");
                                DungeonManager.setSpawnChance(value);
                                ctx.getSource().sendSuccess(() -> Component.literal(
                                        "Probabilidad de aparición aleatoria: " + value + "% por cada intervalo de 10 minutos.")
                                        .withStyle(ChatFormatting.GREEN), true);
                                return 1;
                            })))
                    .then(Commands.literal("info").executes(ctx -> {
                        ctx.getSource().sendSuccess(() -> Component.literal(
                                "Mazmorras activas: " + DungeonManager.activeCount()
                                        + " · Probabilidad aleatoria: " + DungeonManager.spawnChance() + "% cada 10 minutos.")
                                .withStyle(ChatFormatting.AQUA), false);
                        return 1;
                    }))));
    }
}