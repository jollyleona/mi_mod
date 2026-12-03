package com.nocodecrafter.mi_mod.mixin;

import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accesses vanilla's fuse duration and explosion-radius fields. */
@Mixin(Creeper.class)
public interface CreeperAccessor {
    @Accessor("maxSwell")
    void mi_mod$setFuseTicks(int ticks);

    @Accessor("explosionRadius")
    void mi_mod$setExplosionRadius(int radius);
}
