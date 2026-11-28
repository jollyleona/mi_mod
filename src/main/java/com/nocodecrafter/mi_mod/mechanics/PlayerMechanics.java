package com.nocodecrafter.mi_mod.mechanics;

import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.LevelConfig;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Player-side mechanics: max health per level. */
public final class PlayerMechanics {
    private static final ResourceLocation MAX_HEALTH_ID = MiModMod.id("level_max_health");

    private PlayerMechanics() {}

    public static void init() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                apply(handler.getPlayer(), ProgressionManager.currentLevel(server)));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                apply(newPlayer, ProgressionManager.currentLevel(newPlayer.server)));
    }

    public static void apply(ServerPlayer player, LevelConfig lvl) {
        AttributeInstance inst = player.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return;
        inst.removeModifier(MAX_HEALTH_ID);
        if (ConfigManager.general().mechanics.playerMaxHealth && lvl.playerMaxHealth != 20) {
            double target = Math.max(2, lvl.playerMaxHealth);
            inst.addTransientModifier(new AttributeModifier(MAX_HEALTH_ID, target - 20.0, AttributeModifier.Operation.ADD_VALUE));
        }
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }
}
