package com.nocodecrafter.mi_mod.mechanics;

import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Removes selected entity types from natural biome spawn tables.
 * It never searches for or removes entities that already exist in the world.
 */
public final class SpawnControlManager {
    private SpawnControlManager() {}

    public static void init() {
        BiomeModifications.create(MiModMod.id("blocked_natural_spawns"))
                .add(ModificationPhase.REMOVALS, BiomeSelectors.all(), context -> {
                    for (String id : ConfigManager.general().disabledMobSpawns) {
                        ResourceLocation key = ResourceLocation.tryParse(id);
                        if (key == null) continue;
                        BuiltInRegistries.ENTITY_TYPE.getOptional(key)
                                .ifPresent(context.getSpawnSettings()::removeSpawnsOfEntityType);
                    }
                });
    }
}
