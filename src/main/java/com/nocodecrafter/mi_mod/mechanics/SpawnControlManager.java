package com.nocodecrafter.mi_mod.mechanics;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
/** Runtime natural-spawn filtering. /dm mob ban changes are applied immediately. */
public final class SpawnControlManager {
    private SpawnControlManager() {}
    public static void init() {
        // NaturalSpawnerMixin consults current configuration on every spawn attempt.
    }
    public static boolean isBlocked(EntityType<?> type) {
        if (type == null) return false;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        var blocked = ConfigManager.general().disabledMobSpawns;
        return blocked != null && blocked.contains(id);
    }
}
