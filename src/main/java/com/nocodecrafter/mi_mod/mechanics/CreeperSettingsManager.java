package com.nocodecrafter.mi_mod.mechanics;

import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.mixin.CreeperAccessor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;

/** Persistent server-wide creeper fuse and explosion-radius settings. */
public final class CreeperSettingsManager {
    private CreeperSettingsManager() {}

    public static void apply(Mob mob) {
        if (!(mob instanceof Creeper creeper)) return;
        var config = ConfigManager.general();
        CreeperAccessor accessor = (CreeperAccessor) (Object) creeper;
        accessor.mi_mod$setFuseTicks(clamp(config.creeperFuseTicks, 1, 120));
        accessor.mi_mod$setExplosionRadius(clamp(config.creeperExplosionRadius, 1, 16));
    }

    public static void configure(int fuseTicks, int radius) {
        var config = ConfigManager.general();
        config.creeperFuseTicks = clamp(fuseTicks, 1, 120);
        config.creeperExplosionRadius = clamp(radius, 1, 16);
        ConfigManager.saveGeneral();
    }

    public static int applyToLoaded(MinecraftServer server) {
        int count = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof Creeper creeper) {
                    apply(creeper);
                    count++;
                }
            }
        }
        return count;
    }

    public static String describe() {
        var config = ConfigManager.general();
        return "Creeper · fuse " + clamp(config.creeperFuseTicks, 1, 120)
                + " ticks · explosion_radius " + clamp(config.creeperExplosionRadius, 1, 16)
                + ". Usa /dm mob creeper explosion <fuse> <radio>.";
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
