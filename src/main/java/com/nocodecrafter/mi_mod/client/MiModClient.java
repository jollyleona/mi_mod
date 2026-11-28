package com.nocodecrafter.mi_mod.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.nocodecrafter.mi_mod.network.StageEditorPayload;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.resources.sounds.SoundInstance;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

public final class MiModClient implements ClientModInitializer {
    private static KeyMapping openConfig;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(StageEditorPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(
                        new DifficultyConfigScreen(payload.selectedIndex(), payload.levelsJson()))));
        openConfig = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.mi_mod.config", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "category.mi_mod"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openConfig.consumeClick()) {
                if (client.screen == null) client.setScreen(new DifficultyConfigScreen());
            }
        });
    }
}
