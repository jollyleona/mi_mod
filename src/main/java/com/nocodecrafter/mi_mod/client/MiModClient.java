package com.nocodecrafter.mi_mod.client;

import com.nocodecrafter.mi_mod.network.StageEditorPayload;
import com.nocodecrafter.mi_mod.network.MobSelectorPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Client networking for server-authoritative configuration screens. */
public final class MiModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(MobSelectorPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new MobAttributeScreen())));
        ClientPlayNetworking.registerGlobalReceiver(StageEditorPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(
                        new DifficultyConfigScreen(payload.selectedIndex(), payload.levelsJson(), payload.blockedSpawnsJson()))));
    }
}
