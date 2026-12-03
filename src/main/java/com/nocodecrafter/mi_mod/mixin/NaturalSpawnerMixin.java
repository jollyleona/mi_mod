package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import com.nocodecrafter.mi_mod.mechanics.SpawnControlManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Filters banned mob types and prevents natural spawns above the Mines dungeon. */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
    @Inject(method = "isValidSpawnPostitionForType", at = @At("HEAD"), cancellable = true)
    private static void mi_mod$filterNaturalSpawns(ServerLevel level,
            net.minecraft.world.entity.MobCategory category,
            StructureManager structureManager,
            ChunkGenerator chunkGenerator,
            MobSpawnSettings.SpawnerData spawnData,
            BlockPos.MutableBlockPos pos,
            double distance,
            CallbackInfoReturnable<Boolean> cir) {
        // Mines creates its four configured enemies inside rooms through its own spawner.
        // Disable natural spawn attempts in this dimension so nothing appears on the roof.
        if (level.dimension().equals(DungeonManager.DUNGEONS)) {
            cir.setReturnValue(false);
            return;
        }
        if (SpawnControlManager.isBlocked(spawnData.type)) cir.setReturnValue(false);
    }
}
