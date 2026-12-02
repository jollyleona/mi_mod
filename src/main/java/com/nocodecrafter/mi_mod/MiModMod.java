package com.nocodecrafter.mi_mod;

import com.nocodecrafter.mi_mod.command.DifficultyCommand;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import com.nocodecrafter.mi_mod.mechanics.MobLootManager;
import com.nocodecrafter.mi_mod.mechanics.PlayerMechanics;
import com.nocodecrafter.mi_mod.mechanics.SpecialCreatureManager;
import com.nocodecrafter.mi_mod.mechanics.SpawnControlManager;
import com.nocodecrafter.mi_mod.network.StageEditorPayload;
import com.nocodecrafter.mi_mod.network.MobSelectorPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import com.nocodecrafter.mi_mod.permadeath.PermadeathManager;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MiModMod implements ModInitializer {
    public static final String MOD_ID = "mi_mod";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(StageEditorPayload.TYPE, StageEditorPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(MobSelectorPayload.TYPE, MobSelectorPayload.STREAM_CODEC);
        ConfigManager.loadGlobal();
        SpawnControlManager.init();
        ProgressionManager.init();
        MobMechanics.init();
        MobLootManager.init();
        SpecialCreatureManager.init();
        PlayerMechanics.init();
        PermadeathManager.init();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> DifficultyCommand.register(dispatcher));
        LOGGER.info("[mi_mod] loaded {} difficulty levels, permadeath {}",
                ConfigManager.levels().size(), ConfigManager.general().permadeath.enabled ? "ON" : "OFF");
    }
}
