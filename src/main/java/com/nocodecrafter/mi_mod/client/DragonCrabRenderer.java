package com.nocodecrafter.mi_mod.client;

import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.entity.DragonCrabEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class DragonCrabRenderer extends MobRenderer<DragonCrabEntity, DragonCrabModel> {
    private static final ResourceLocation TEXTURE = MiModMod.id("textures/entity/dragon_crab.png");

    public DragonCrabRenderer(EntityRendererProvider.Context context) {
        super(context, new DragonCrabModel(context.bakeLayer(DragonCrabModel.LAYER)), 0.55F);
    }

    @Override
    public ResourceLocation getTextureLocation(DragonCrabEntity entity) {
        return TEXTURE;
    }
}
