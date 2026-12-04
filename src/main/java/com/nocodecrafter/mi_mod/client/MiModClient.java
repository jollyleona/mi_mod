package com.nocodecrafter.mi_mod.client;

import com.nocodecrafter.mi_mod.entity.DragonCrabEntity;
import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.network.StageEditorPayload;
import com.nocodecrafter.mi_mod.network.MobSelectorPayload;
import com.nocodecrafter.mi_mod.network.ResurrectionMenuPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

/** Client networking and render registrations. */
public final class MiModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(MobSelectorPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new MobAttributeScreen())));
        ClientPlayNetworking.registerGlobalReceiver(ResurrectionMenuPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new ResurrectionScreen(payload.playersJson()))));
        ClientPlayNetworking.registerGlobalReceiver(StageEditorPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(
                        new DifficultyConfigScreen(payload.selectedIndex(), payload.levelsJson(), payload.blockedSpawnsJson()))));
        EntityModelLayerRegistry.registerModelLayer(DragonCrabModel.LAYER, DragonCrabModel::createBodyLayer);
        EntityRendererRegistry.register(MiModMod.DRAGON_CRAB, DragonCrabRenderer::new);
    }
}
