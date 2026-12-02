package com.nocodecrafter.mi_mod.entity;

import com.nocodecrafter.mi_mod.MiModMod;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.MobCategory;

public final class DragonCrabManager {
    private DragonCrabManager() {}

    public static void init() {
        FabricDefaultAttributeRegistry.register(MiModMod.DRAGON_CRAB, DragonCrabEntity.createAttributes());
        BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_OCEAN), MobCategory.MONSTER,
                MiModMod.DRAGON_CRAB, 1, 1, 1);
    }
}
