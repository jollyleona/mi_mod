package com.nocodecrafter.mi_mod.entity;

import com.nocodecrafter.mi_mod.MiModMod;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.level.levelgen.Heightmap;

public final class DragonCrabManager {
    private DragonCrabManager() {}

    public static void init() {
        FabricDefaultAttributeRegistry.register(MiModMod.DRAGON_CRAB, DragonCrabEntity.createAttributes());
        SpawnPlacements.register(MiModMod.DRAGON_CRAB, SpawnPlacementType.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, DragonCrabEntity::canSpawn);
        BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_OCEAN), MobCategory.MONSTER,
                MiModMod.DRAGON_CRAB, 1, 1, 1);
    }
}
