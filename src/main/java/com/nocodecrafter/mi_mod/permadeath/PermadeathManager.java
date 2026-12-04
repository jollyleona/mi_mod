package com.nocodecrafter.mi_mod.permadeath;

import com.mojang.authlib.GameProfile;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.mechanics.PlayerMechanics;
import com.nocodecrafter.mi_mod.progression.ProgressData;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import com.nocodecrafter.mi_mod.network.ResurrectPlayerPayload;
import com.nocodecrafter.mi_mod.network.ResurrectionMenuPayload;
import com.nocodecrafter.mi_mod.MiModMod;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Optional permadeath: lives per player, elimination to spectator or ban. */
public final class PermadeathManager {
    private static final List<UUID> PENDING_BANS = new ArrayList<>();

    private PermadeathManager() {}

    public static void init() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer p) onDeath(p);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> enforce(newPlayer));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> enforce(handler.getPlayer()));
        ServerTickEvents.END_SERVER_TICK.register(PermadeathManager::processBans);
        ServerPlayNetworking.registerGlobalReceiver(ResurrectPlayerPayload.TYPE, (payload, context) -> {
            ServerPlayer reviver = context.player();
            context.server().execute(() -> completeItemResurrection(reviver, payload.playerUuid()));
        });
    }

    public static boolean useBan(MinecraftServer server) {
        return "BAN".equalsIgnoreCase(ConfigManager.general().permadeath.mode) && server.isDedicatedServer();
    }

    public static int livesLeft(MinecraftServer server, UUID id) {
        ProgressData data = ProgressData.get(server);
        if (data.lifeOverrides.containsKey(id)) return Math.max(0, data.lifeOverrides.get(id));
        int deaths = data.deaths.getOrDefault(id, 0);
        return Math.max(0, ConfigManager.general().permadeath.livesPerPlayer - deaths);
    }

    private static void onDeath(ServerPlayer player) {
        GeneralConfig.Permadeath cfg = ConfigManager.general().permadeath;
        MinecraftServer server = player.server;
        if (!cfg.enabled || player.isSpectator()) return;
        if (ProgressionManager.currentIndex(server) < cfg.minLevelToActivate) return;
        ProgressData data = ProgressData.get(server);
        if (data.eliminated.contains(player.getUUID())) return;

        if (data.lifeOverrides.containsKey(player.getUUID())) data.lifeOverrides.put(player.getUUID(), Math.max(0, data.lifeOverrides.get(player.getUUID()) - 1));
        data.deaths.merge(player.getUUID(), 1, Integer::sum);
        data.setDirty();
        if (cfg.lightningOnDeath && player.level() instanceof ServerLevel level) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(player.getX(), player.getY(), player.getZ());
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }
        }
        int left = livesLeft(server, player.getUUID());
        if (left <= 0) {
            data.eliminated.add(player.getUUID());
            if (cfg.broadcastDeath) {
                server.getPlayerList().broadcastSystemMessage(Component.literal(
                        cfg.eliminationMessage.replace("{player}", player.getGameProfile().getName()))
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
            }
            if (useBan(server)) PENDING_BANS.add(player.getUUID());
        } else {
            player.sendSystemMessage(Component.literal(cfg.lifeLostMessage.replace("{lives}", String.valueOf(left)))
                    .withStyle(ChatFormatting.RED));
        }
    }

    private static void enforce(ServerPlayer player) {
        MinecraftServer server = player.server;
        if (!ConfigManager.general().permadeath.enabled) return;
        if (!ProgressData.get(server).eliminated.contains(player.getUUID())) return;
        if (useBan(server)) {
            PENDING_BANS.add(player.getUUID());
        } else if (player.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
            player.setGameMode(GameType.SPECTATOR);
            player.sendSystemMessage(Component.literal("Has sido eliminado. Solo puedes observar.").withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * Consumes a Life Crystal for a living player. The configured lives-per-player value
     * is also the maximum number of carried lives.
     */
    public static boolean grantExtraLife(ServerPlayer player) {
        MinecraftServer server = player.server;
        GeneralConfig.Permadeath cfg = ConfigManager.general().permadeath;
        if (!cfg.enabled || ProgressionManager.currentIndex(server) < cfg.minLevelToActivate) {
            player.sendSystemMessage(Component.literal("El sistema de vidas no está activo todavía.")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        ProgressData data = ProgressData.get(server);
        UUID id = player.getUUID();
        if (data.eliminated.contains(id) || player.isSpectator()) {
            player.sendSystemMessage(Component.literal("Un jugador eliminado no puede usar un Cristal de Vida.")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        int current = livesLeft(server, id);
        int maximum = Math.max(1, cfg.livesPerPlayer);
        if (current >= maximum) {
            player.sendSystemMessage(Component.literal("Ya tienes el máximo de vidas (" + maximum + ").")
                    .withStyle(ChatFormatting.YELLOW));
            return false;
        }

        data.lifeOverrides.put(id, current + 1);
        data.setDirty();
        player.sendSystemMessage(Component.literal("Has obtenido una vida extra. Vidas restantes: "
                + (current + 1) + "/" + maximum + ".").withStyle(ChatFormatting.GREEN));
        return true;
    }

    /** Opens the client selector with the currently connected eliminated players. */
    public static void openResurrectionSelector(ServerPlayer reviver) {
        MinecraftServer server = reviver.server;
        GeneralConfig.Permadeath cfg = ConfigManager.general().permadeath;
        ProgressData data = ProgressData.get(server);
        if (!cfg.enabled || ProgressionManager.currentIndex(server) < cfg.minLevelToActivate) {
            reviver.sendSystemMessage(Component.literal("El sistema de vidas no está activo todavía.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        if (data.eliminated.contains(reviver.getUUID()) || reviver.isSpectator()) {
            reviver.sendSystemMessage(Component.literal("Los jugadores eliminados no pueden usar este objeto.")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        JsonArray candidates = new JsonArray();
        server.getPlayerList().getPlayers().stream()
                .filter(candidate -> !candidate.getUUID().equals(reviver.getUUID()))
                .filter(candidate -> data.eliminated.contains(candidate.getUUID()))
                .sorted((a, b) -> a.getGameProfile().getName().compareToIgnoreCase(b.getGameProfile().getName()))
                .forEach(candidate -> {
                    JsonObject entry = new JsonObject();
                    entry.addProperty("uuid", candidate.getUUID().toString());
                    entry.addProperty("name", candidate.getGameProfile().getName());
                    candidates.add(entry);
                });

        if (candidates.isEmpty()) {
            reviver.sendSystemMessage(Component.literal("No hay jugadores eliminados conectados para revivir.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        ServerPlayNetworking.send(reviver, new ResurrectionMenuPayload(candidates.toString()));
    }

    private static void completeItemResurrection(ServerPlayer reviver, String rawTargetId) {
        MinecraftServer server = reviver.server;
        GeneralConfig.Permadeath cfg = ConfigManager.general().permadeath;
        ProgressData data = ProgressData.get(server);
        if (!cfg.enabled || ProgressionManager.currentIndex(server) < cfg.minLevelToActivate
                || data.eliminated.contains(reviver.getUUID()) || reviver.isSpectator()) {
            reviver.sendSystemMessage(Component.literal("No puedes realizar esta resurrección ahora.")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        UUID targetId;
        try {
            targetId = UUID.fromString(rawTargetId);
        } catch (IllegalArgumentException exception) {
            reviver.sendSystemMessage(Component.literal("El jugador seleccionado no es válido.")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        ServerPlayer target = server.getPlayerList().getPlayer(targetId);
        if (target == null || !data.eliminated.contains(targetId)) {
            reviver.sendSystemMessage(Component.literal("Ese jugador ya no está disponible para resucitar.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }

        ItemStack crystal = ItemStack.EMPTY;
        for (int slot = 0; slot < reviver.getInventory().getContainerSize(); slot++) {
            ItemStack candidate = reviver.getInventory().getItem(slot);
            if (candidate.is(MiModMod.RESURRECTION_CRYSTAL)) {
                crystal = candidate;
                break;
            }
        }
        boolean creative = reviver.getAbilities().instabuild;
        if (!creative && crystal.isEmpty()) {
            reviver.sendSystemMessage(Component.literal("Necesitas un Cristal de Resurrección.")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        if (!reviveWithOneLife(server, target)) {
            reviver.sendSystemMessage(Component.literal("No se pudo completar la resurrección.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        if (!creative) crystal.shrink(1);

        String targetName = target.getGameProfile().getName();
        reviver.sendSystemMessage(Component.literal("Has resucitado a " + targetName + " con una vida.")
                .withStyle(ChatFormatting.GREEN));
        server.getPlayerList().broadcastSystemMessage(Component.literal(targetName
                + " ha sido resucitado por " + reviver.getGameProfile().getName() + ".")
                .withStyle(ChatFormatting.GOLD), false);
    }

    /** Revives an online eliminated player with exactly one remaining life. */
    private static boolean reviveWithOneLife(MinecraftServer server, ServerPlayer target) {
        ProgressData data = ProgressData.get(server);
        UUID id = target.getUUID();
        if (!data.eliminated.contains(id)) return false;

        data.eliminated.remove(id);
        data.deaths.remove(id);
        data.lifeOverrides.put(id, 1);
        data.setDirty();
        server.getPlayerList().getBans().remove(target.getGameProfile());

        target.setGameMode(GameType.SURVIVAL);
        PlayerMechanics.apply(target, ProgressionManager.currentLevel(server));
        target.setHealth(target.getMaxHealth());
        target.sendSystemMessage(Component.literal("¡Has sido resucitado! Te queda 1 vida.")
                .withStyle(ChatFormatting.GREEN));
        return true;
    }

    private static void processBans(MinecraftServer server) {
        if (PENDING_BANS.isEmpty()) return;
        List<UUID> list = new ArrayList<>(PENDING_BANS);
        PENDING_BANS.clear();
        for (UUID id : list) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            String reason = "Eliminado por Permadeath";
            server.getPlayerList().getBans().add(new UserBanListEntry(p.getGameProfile(), null, "mi_mod", null, reason));
            p.connection.disconnect(Component.literal(reason));
        }
    }

    public static void setLives(MinecraftServer server, GameProfile profile, int amount) {
        ProgressData data = ProgressData.get(server);
        data.lifeOverrides.put(profile.getId(), Math.max(0, amount));
        if (amount > 0) data.eliminated.remove(profile.getId()); else data.eliminated.add(profile.getId());
        data.setDirty();
    }

    public static void addLives(MinecraftServer server, GameProfile profile, int amount) {
        setLives(server, profile, Math.min(1000, livesLeft(server, profile.getId()) + Math.max(0, amount)));
    }

    /** Gives a player their lives back, lifts the ban and returns them to survival if online. */
    public static void revive(MinecraftServer server, GameProfile profile) {
        ProgressData data = ProgressData.get(server);
        data.eliminated.remove(profile.getId());
        data.deaths.remove(profile.getId());
        data.lifeOverrides.remove(profile.getId());
        data.setDirty();
        server.getPlayerList().getBans().remove(profile);
        ServerPlayer p = server.getPlayerList().getPlayer(profile.getId());
        if (p != null) {
            p.setGameMode(GameType.SURVIVAL);
            PlayerMechanics.apply(p, ProgressionManager.currentLevel(server));
            p.sendSystemMessage(Component.literal("¡Has sido revivido!").withStyle(ChatFormatting.GREEN));
        }
    }
}
