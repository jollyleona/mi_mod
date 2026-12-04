package com.nocodecrafter.mi_mod.dungeon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class DungeonManager {
    public static final ResourceKey<Level> DUNGEONS = ResourceKey.create(Registries.DIMENSION, MiModMod.id("dungeons"));
    public static final ResourceKey<Level> MIRROR_MINES = ResourceKey.create(Registries.DIMENSION, MiModMod.id("mirror_mines"));
    private static final Map<UUID, Instance> INSTANCES = new LinkedHashMap<>();
    private static final Map<String, UUID> GATE_LINKS = new HashMap<>();
    private static final Map<UUID, GameType> PREVIOUS_MODES = new HashMap<>();
    private static final Map<UUID, ReturnPoint> MIRROR_RETURNS = new HashMap<>();
    private static final Random RANDOM = new Random();
    /** Mine tunnel: 5 blocks total, with a 3-block-wide clear passage matching room entrances. */
    private static final int TUNNEL_HALF_WIDTH = 2;
    private static final int TUNNEL_CLEAR_HALF_WIDTH = 1;
    private static final int DEFAULT_DOORWAY_HEIGHT = 4;
    private static final int MIN_DOORWAY_HEIGHT = 3;
    private static final int MAX_TUNNEL_HEIGHT = 12;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static long tickCounter;
    private static int nextSlot;
    private static Path persistencePath;
    private static MinecraftServer activeServer;

    private DungeonManager() {}

    public static void init() {
        DungeonProtectionManager.init();
        ServerTickEvents.END_SERVER_TICK.register(DungeonManager::tick);
        ServerLifecycleEvents.SERVER_STARTED.register(DungeonManager::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) restorePlayerMode(player);
            saveInstances(server);
            activeServer = null;
        });
        MiModMod.LOGGER.info("[mi_mod] dungeon and mine mirror systems initialized");
    }

    private static void onServerStarted(MinecraftServer server) {
        activeServer = server;
        persistencePath = server.getWorldPath(LevelResource.ROOT).resolve("mi_mod/dungeons.json");
        restoreInstances(server);
        ServerLevel mirror = server.getLevel(MIRROR_MINES);
        if (mirror != null) {
            clearMineRoomTemplatesIfNeeded(mirror);
            buildMineOreVariantTemplatesIfNeeded(mirror);
            // Gate templates are independent from room templates and remain available.
            buildDefaultMineshaftGateTemplateIfNeeded(mirror);
            migrateMirrorTemplateMarkers(mirror);
        } else MiModMod.LOGGER.error("[mi_mod] missing dimension mi_mod:mirror_mines");
    }

    private static void tick(MinecraftServer server) {
        tickCounter++;
        for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers()))
            triggerCustomGateAtPlayer(player);
        for (UUID id : new ArrayList<>(PREVIOUS_MODES.keySet())) {
            ServerPlayer tracked = server.getPlayerList().getPlayer(id);
            if (tracked == null) PREVIOUS_MODES.remove(id);
            else if (!tracked.serverLevel().dimension().equals(DUNGEONS)) restorePlayerMode(tracked);
        }

        Iterator<Instance> iterator = INSTANCES.values().iterator();
        boolean changed = false;
        while (iterator.hasNext()) {
            Instance instance = iterator.next();

            // An unopened entrance closes after three Minecraft days (72000 ticks).
            if (!instance.started) {
                ServerLevel originWorld = server.getLevel(instance.originDimension);
                if (originWorld == null) continue;
                long gameTime = originWorld.getGameTime();
                if (instance.createdAtGameTime < 0L) {
                    // Older saves did not store the opening time; start a fresh grace period.
                    instance.createdAtGameTime = gameTime;
                    changed = true;
                } else if (gameTime - instance.createdAtGameTime >= 72000L) {
                    removeGate(server, instance);
                    iterator.remove();
                    changed = true;
                }
                continue;
            }

            ServerLevel dungeonWorld = server.getLevel(DUNGEONS);
            if (dungeonWorld == null) continue;
            AABB area = new AABB(instance.x - 105, 0, instance.z - 132,
                    instance.x + 105, 320, instance.z + 132);
            boolean occupied = dungeonWorld.players().stream().anyMatch(p -> area.contains(p.position()));
            long gameTime = dungeonWorld.getGameTime();
            if (occupied) {
                if (instance.emptySinceGameTime != -1L) {
                    instance.emptySinceGameTime = -1L;
                    changed = true;
                }
            } else {
                if (instance.emptySinceGameTime == -1L) {
                    instance.emptySinceGameTime = gameTime;
                    changed = true;
                } else if (gameTime - instance.emptySinceGameTime >= 24000L) {
                    removeGate(server, instance);
                    clearArea(dungeonWorld, instance);
                    iterator.remove();
                    changed = true;
                }
            }
        }
        if (changed) saveInstances(server);

        // Each configured interval is synchronized to server uptime. Every eligible player
        // gets an independent roll; successful rolls are resolved to one (rarest) dungeon.
        attemptRandomSpawns(server);
    }

    private static void attemptRandomSpawns(MinecraftServer server) {
        if (!ConfigManager.general().dungeonRandomSpawnEnabled) return;

        List<String> dueDungeons = supportedDungeonIds().stream()
                .filter(id -> tickCounter % (spawnRateMinutes(id) * 1200L) == 0L)
                .sorted()
                .toList();
        if (dueDungeons.isEmpty()) return;

        ServerLevel overworld = server.overworld();
        for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
            // Mines entrances are surface-only, so only Overworld players can trigger a roll.
            // A player inside any dungeon or another dimension is not eligible.
            if (!player.serverLevel().dimension().equals(Level.OVERWORLD)) continue;
            if (hasActiveTimePortal(player.getUUID())) continue;

            String selectedDungeon = null;
            double selectedChance = Double.POSITIVE_INFINITY;
            for (String dungeonId : dueDungeons) {
                double chance = spawnChance(dungeonId);
                if (RANDOM.nextDouble() * 100.0 < chance && chance < selectedChance) {
                    // The lowest configured chance is the rarest; ties use alphabetical order.
                    selectedDungeon = dungeonId;
                    selectedChance = chance;
                }
            }
            if (selectedDungeon == null) continue;

            GateTemplateSnapshot gateTemplate = chooseGateTemplate(server.getLevel(MIRROR_MINES));
            BlockPos origin = randomSurfacePosition(overworld, player.blockPosition(), gateTemplate);
            if (origin != null)
                createGate(overworld, origin, selectedDungeon, player.getUUID(), player, PortalSource.TIME, gateTemplate);
        }
    }

    private static boolean hasActiveTimePortal(UUID playerId) {
        return INSTANCES.values().stream().anyMatch(instance ->
                instance.source == PortalSource.TIME && playerId.equals(instance.ownerUuid));
    }

    /** Picks a safe surface position 50-500 horizontal blocks from this individual player. */
    private static BlockPos randomSurfacePosition(ServerLevel world, BlockPos center) {
        return randomSurfacePosition(world, center, null);
    }

    private static BlockPos randomSurfacePosition(ServerLevel world, BlockPos center,
                                                   GateTemplateSnapshot gateTemplate) {
        final double minDistanceSquared = 50.0 * 50.0;
        final double maxDistanceSquared = 500.0 * 500.0;
        for (int attempt = 0; attempt < 80; attempt++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2.0;
            double distance = Math.sqrt(minDistanceSquared
                    + RANDOM.nextDouble() * (maxDistanceSquared - minDistanceSquared));
            int x = center.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = center.getZ() + (int) Math.round(Math.sin(angle) * distance);
            long dx = (long) x - center.getX();
            long dz = (long) z - center.getZ();
            long distanceSquared = dx * dx + dz * dz;
            if (distanceSquared < minDistanceSquared || distanceSquared > maxDistanceSquared) continue;

            int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos anchor = new BlockPos(x, y, z);
            BlockPos candidate = gateOriginAtSurface(anchor, gateTemplate);
            BlockPos farCorner = gateTemplate == null ? candidate.offset(5, 4, 4)
                    : candidate.offset(gateTemplate.width() - 1, gateTemplate.height() - 1,
                            gateTemplate.length() - 1);
            if (!world.getWorldBorder().isWithinBounds(candidate)
                    || !world.getWorldBorder().isWithinBounds(farCorner)) continue;
            int maxHeight = gateTemplate == null ? 4 : gateTemplate.height() - 1;
            if (y <= world.getMinBuildHeight() + 2 || y >= world.getMaxBuildHeight() - maxHeight - 2) continue;
            if (!hasGateSpace(world, candidate, gateTemplate) || hasNearbyGate(world, candidate)) continue;
            return candidate;
        }
        return null;
    }

    private static boolean hasNearbyGate(ServerLevel world, BlockPos candidate) {
        final long minimumDistanceSquared = 24L * 24L;
        for (Instance instance : INSTANCES.values()) {
            if (!instance.originDimension.equals(world.dimension())) continue;
            long dx = (long) instance.origin.getX() - candidate.getX();
            long dz = (long) instance.origin.getZ() - candidate.getZ();
            if (dx * dx + dz * dz < minimumDistanceSquared) return true;
        }
        return false;
    }

    /** Item portals have their own five-minute real-time cooldown per player and item type. */
    public static boolean createSummonedGate(ServerPlayer player, Level level, BlockPos pos, ItemStack usedItem) {
        if (player == null) return false;
        if (!(level instanceof ServerLevel world)) return false;
        if (!world.dimension().equals(Level.OVERWORLD)) {
            player.displayClientMessage(Component.literal(
                    "El Sigilo de las Minas solo puede abrir una entrada en el Overworld."), true);
            return false;
        }
        if (world.getServer().getLevel(DUNGEONS) == null) {
            player.displayClientMessage(Component.literal(
                    "No se puede abrir la entrada porque la dimensión de Minas no está disponible."), true);
            return false;
        }

        String itemId = BuiltInRegistries.ITEM.getKey(usedItem.getItem()).toString();
        String cooldownKey = player.getUUID() + "|" + itemId;
        GeneralConfig general = ConfigManager.general();
        if (general.dungeonItemSpawnCooldownsUntilEpochMillis == null)
            general.dungeonItemSpawnCooldownsUntilEpochMillis = new LinkedHashMap<>();

        // Creative players may place as many gates as they want. A previously stored
        // survival cooldown is ignored while Creative is active and is not extended.
        boolean creative = player.getAbilities().instabuild;
        long now = System.currentTimeMillis();
        if (!creative) {
            long nextAllowed = general.dungeonItemSpawnCooldownsUntilEpochMillis.getOrDefault(cooldownKey, 0L);
            if (nextAllowed > now) {
                long seconds = (nextAllowed - now + 999L) / 1000L;
                player.displayClientMessage(Component.literal("Este objeto estará listo para crear otra entrada en "
                        + (seconds / 60L) + " min " + (seconds % 60L) + " s."), true);
                return false;
            }
        }

        GateTemplateSnapshot gateTemplate = chooseGateTemplate(world.getServer().getLevel(MIRROR_MINES));
        BlockPos gateOrigin = gateOriginAtSurface(pos, gateTemplate);
        if (!hasGateSpace(world, gateOrigin, gateTemplate)) {
            player.displayClientMessage(Component.literal(
                    "No hay espacio suficiente para abrir la Gate de Minas. Despeja el área y asegúrate de que haya suelo sólido bajo toda la entrada.")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!createGate(world, gateOrigin, "mines", player.getUUID(), null, PortalSource.ITEM, gateTemplate)) {
            player.displayClientMessage(Component.literal(
                    "No se ha podido crear la Gate de Minas en ese lugar. Prueba en otra superficie despejada.")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }

        if (!creative) {
            general.dungeonItemSpawnCooldownsUntilEpochMillis.put(cooldownKey, now + 300_000L);
            ConfigManager.saveGeneral();
            player.displayClientMessage(Component.literal(
                    "Entrada de Minas creada. El sigilo tendrá 5 minutos de espera antes de volver a abrir otra."), true);
        } else {
            player.displayClientMessage(Component.literal(
                    "Entrada de Minas creada. El modo Creativo no tiene cooldown para el sigilo.")
                    .withStyle(ChatFormatting.GOLD), true);
        }
        return true;
    }

    public static boolean isSupportedDungeon(String id) {
        return id != null && id.equalsIgnoreCase("mines");
    }

    public static List<String> supportedDungeonIds() {
        return List.of("mines");
    }

    /** Creates a new entrance two blocks in front of the administrator. */
    public static String openDungeon(ServerPlayer player, String dungeonId) {
        if (!isSupportedDungeon(dungeonId)) return "ERROR: Dungeon desconocida. Disponible: mines.";
        if (!player.serverLevel().dimension().equals(Level.OVERWORLD))
            return "ERROR: Abre la entrada desde el Overworld.";
        ServerLevel world = player.serverLevel();
        GateTemplateSnapshot gateTemplate = chooseGateTemplate(player.getServer().getLevel(MIRROR_MINES));
        BlockPos playerPos = player.blockPosition();
        BlockPos base = null;
        for (int distance = 1; distance <= 4 && base == null; distance++) {
            BlockPos anchor = playerPos.relative(player.getDirection(), distance);
            BlockPos candidate = gateOriginAtSurface(anchor, gateTemplate);
            if (hasGateSpace(world, candidate, gateTemplate)) base = candidate;
        }
        if (base == null) return "ERROR: No hay espacio libre y suelo sólido delante de ti para colocar la entrada.";
        return createGate(world, base, dungeonId, null, null, PortalSource.ADMIN, gateTemplate)
                ? "OK: Entrada de administrador abierta delante de ti. Tienes 3 días de Minecraft para que alguien entre."
                : "ERROR: No se pudo crear la entrada.";
    }

    private static BlockPos gateOriginAtSurface(BlockPos anchor, GateTemplateSnapshot template) {
        if (template == null) return anchor;
        return anchor.offset(-template.width() / 2, 0, -template.length() / 2);
    }

    private static boolean hasGateSpace(ServerLevel world, BlockPos base) {
        return hasGateSpace(world, base, null);
    }

    private static boolean hasGateSpace(ServerLevel world, BlockPos base, GateTemplateSnapshot template) {
        if (template == null) {
            // Six solid foundation blocks and a clear 6×5×5 volume for the classic entrance.
            for (int dx = -2; dx <= 3; dx++)
                if (!world.getBlockState(base.offset(dx, -1, 0)).isSolid()) return false;
            for (int dx = -2; dx <= 3; dx++)
                for (int dy = 0; dy <= 4; dy++)
                    for (int dz = -2; dz <= 2; dz++)
                        if (!world.getBlockState(base.offset(dx, dy, dz)).canBeReplaced()) return false;
            return true;
        }

        // Custom gate templates need a solid support under the complete footprint and a clear volume.
        for (int x = 0; x < template.width(); x++)
            for (int z = 0; z < template.length(); z++)
                if (!world.getBlockState(base.offset(x, -1, z)).isSolid()) return false;
        for (int x = 0; x < template.width(); x++)
            for (int y = 0; y < template.height(); y++)
                for (int z = 0; z < template.length(); z++)
                    if (!world.getBlockState(base.offset(x, y, z)).canBeReplaced()) return false;
        return true;
    }

    private static boolean createGate(ServerLevel world, BlockPos base, String dungeonId,
                                      UUID ownerUuid, ServerPlayer notificationTarget, PortalSource source) {
        return createGate(world, base, dungeonId, ownerUuid, notificationTarget, source, null);
    }

    private static boolean createGate(ServerLevel world, BlockPos base, String dungeonId,
                                      UUID ownerUuid, ServerPlayer notificationTarget, PortalSource source,
                                      GateTemplateSnapshot gateTemplate) {
        MinecraftServer server = world.getServer();
        if (!isSupportedDungeon(dungeonId) || server.getLevel(DUNGEONS) == null) return false;
        if (!hasGateSpace(world, base, gateTemplate)) return false;

        UUID id = UUID.randomUUID();
        Instance instance = new Instance(id, world.dimension(), base.immutable(), nextSlot++ * 256, 0,
                "Mina Abandonada", "1");
        instance.ownerUuid = ownerUuid;
        instance.source = source == null ? PortalSource.ADMIN : source;
        instance.dungeonType = dungeonId.toLowerCase(Locale.ROOT);
        instance.createdAtGameTime = world.getGameTime();
        if (gateTemplate != null) {
            instance.customGate = true;
            instance.gateMinX = gateTemplate.minX();
            instance.gateMinY = gateTemplate.minY();
            instance.gateMinZ = gateTemplate.minZ();
            instance.gateMaxX = gateTemplate.maxX();
            instance.gateMaxY = gateTemplate.maxY();
            instance.gateMaxZ = gateTemplate.maxZ();
            instance.gateTriggerBlock = gateTemplate.teleportBlock();
        }
        INSTANCES.put(id, instance);
        if (instance.customGate) placeGate(world, base, instance);
        else placeGate(world, base, id);
        ArmorStand label = new ArmorStand(EntityType.ARMOR_STAND, world);
        if (gateTemplate == null) {
            label.setPos(base.getX() + 1.0, base.getY() + 5.2, base.getZ() - 0.8);
        } else {
            label.setPos(base.getX() + gateTemplate.width() / 2.0,
                    base.getY() + gateTemplate.height() + 0.2,
                    base.getZ() + gateTemplate.length() / 2.0);
        }
        label.setInvisible(true);
        label.setNoGravity(true);
        label.setCustomNameVisible(true);
        String sourceLabel = switch (instance.source) {
            case TIME -> "TIEMPO";
            case ITEM -> "OBJETO";
            case ADMIN -> "ADMIN";
        };
        label.setCustomName(Component.literal("Mina Abandonada · " + sourceLabel + " · Dificultad 1")
                .withStyle(ChatFormatting.GOLD));
        world.addFreshEntity(label);
        instance.labelUuid = label.getUUID();
        if (notificationTarget != null) notificationTarget.displayClientMessage(
                Component.literal("Ha aparecido una entrada a la Mina Abandonada a entre 50 y 500 bloques de ti.")
                        .withStyle(ChatFormatting.GOLD), true);
        saveInstances(server);
        return true;
    }

    private static void placeGate(ServerLevel world, BlockPos base, Instance instance) {
        ServerLevel mirror = world.getServer().getLevel(MIRROR_MINES);
        if (!instance.customGate || mirror == null) return;
        ResourceLocation triggerId = ResourceLocation.tryParse(instance.gateTriggerBlock);
        Block trigger = triggerId == null || !BuiltInRegistries.BLOCK.containsKey(triggerId)
                ? Blocks.AIR : BuiltInRegistries.BLOCK.get(triggerId);
        int width = instance.gateMaxX - instance.gateMinX + 1;
        int height = instance.gateMaxY - instance.gateMinY + 1;
        int length = instance.gateMaxZ - instance.gateMinZ + 1;
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                for (int z = 0; z < length; z++) {
                    BlockPos sourcePos = new BlockPos(instance.gateMinX + x,
                            instance.gateMinY + y, instance.gateMinZ + z);
                    BlockState state = mirror.getBlockState(sourcePos);
                    if (state.is(MiModMod.MX_MARKER) || state.is(MiModMod.MN_MARKER)
                            || state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.REDSTONE_BLOCK)
                            || state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.DIAMOND_BLOCK))
                        state = Blocks.AIR.defaultBlockState();
                    BlockPos destination = base.offset(x, y, z);
                    world.setBlock(destination, state, 3);
                    if (trigger != Blocks.AIR && state.is(trigger))
                        GATE_LINKS.put(key(world, destination), instance.id);
                }
            }
        }
    }

    private static void placeGate(ServerLevel world, BlockPos base, UUID id) {
        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
            BlockPos p = base.offset(dx, dy, 0);
            world.setBlock(p, MiModMod.DUNGEON_GATE.defaultBlockState(), 3);
            GATE_LINKS.put(key(world, p), id);
        }
        placeGateFrame(world, base);
    }

    /** Distinctive abandoned-mine arch around the glowing entrance. */
    private static void placeGateFrame(ServerLevel world, BlockPos base) {
        // Front-facing abandoned-mine entrance: deepslate, polished andesite and copper.
        for (int dz = -2; dz <= 2; dz++) {
            for (int dy = 0; dy <= 3; dy++) {
                for (int dx : new int[]{-2, -1, 2, 3}) {
                    Block frame = (dx == -2 || dx == 3)
                            ? MiModMod.DUNGEON_FRAME_ANDESITE : MiModMod.DUNGEON_FRAME;
                    if (dy == 3) frame = MiModMod.DUNGEON_FRAME_CAP;
                    world.setBlock(base.offset(dx, dy, dz), frame.defaultBlockState(), 3);
                }
            }
            for (int dx = -2; dx <= 3; dx++) {
                Block lintel = dz == -2 || dz == 2 ? MiModMod.DUNGEON_FRAME_ANDESITE : MiModMod.DUNGEON_FRAME_CAP;
                world.setBlock(base.offset(dx, 4, dz), lintel.defaultBlockState(), 3);
            }
        }
        for (int dx = -1; dx <= 2; dx++)
            world.setBlock(base.offset(dx, 4, -2), MiModMod.DUNGEON_FRAME_COPPER.defaultBlockState(), 3);
        world.setBlock(base.offset(-2, 2, -2), MiModMod.DUNGEON_FRAME_COPPER.defaultBlockState(), 3);
        world.setBlock(base.offset(3, 2, -2), MiModMod.DUNGEON_FRAME_COPPER.defaultBlockState(), 3);
        // Solid rear and sides: the glowing gate is only reachable through the front face.
        for (int dx = -1; dx <= 2; dx++) for (int dy = 0; dy <= 2; dy++) {
            world.setBlock(base.offset(dx, dy, 1), MiModMod.DUNGEON_FRAME.defaultBlockState(), 3);
            world.setBlock(base.offset(dx, dy, 2), MiModMod.DUNGEON_FRAME_ANDESITE.defaultBlockState(), 3);
        }
        for (int dy = 0; dy <= 2; dy++) for (int dz = -1; dz <= 2; dz++) {
            world.setBlock(base.offset(-1, dy, dz), MiModMod.DUNGEON_FRAME.defaultBlockState(), 3);
            world.setBlock(base.offset(2, dy, dz), MiModMod.DUNGEON_FRAME.defaultBlockState(), 3);
        }
    }

    public static void onGateTouched(Level level, BlockPos pos, Entity entity) {
        if (!(entity instanceof ServerPlayer player) || !(level instanceof ServerLevel source)) return;
        UUID id = GATE_LINKS.get(key(source, pos));
        if (id == null) return;
        Instance instance = INSTANCES.get(id);
        if (instance == null) return;
        MinecraftServer server = source.getServer();
        if (source.dimension().equals(DUNGEONS)) {
            ServerLevel originWorld = server.getLevel(instance.originDimension);
            if (originWorld != null) {
                BlockPos exit = instance.customGate
                        ? findCustomGateExit(originWorld, instance)
                        : findPortalFrontExit(originWorld, instance.origin);
                player.teleportTo(originWorld, exit.getX() + 0.5, exit.getY(),
                        exit.getZ() + 0.5, Set.of(), 0.0F, 0.0F);
            }
            restorePlayerMode(player);
            return;
        }
        ServerLevel dungeon = server.getLevel(DUNGEONS);
        if (dungeon == null) return;
        if (!instance.started) {
            instance.started = true;
            buildDungeon(server, dungeon, instance);
            saveInstances(server);
        }
        if (ConfigManager.general().dungeonForceAdventureMode) forceAdventure(player);
        player.teleportTo(dungeon, instance.spawnPoint.getX() + 0.5, instance.spawnPoint.getY(),
                instance.spawnPoint.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot());
        player.displayClientMessage(Component.literal("Expedición: Mina Abandonada · dificultad 1 · sin modificadores.")
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static BlockPos findCustomGateExit(ServerLevel world, Instance instance) {
        int width = instance.gateMaxX - instance.gateMinX + 1;
        int length = instance.gateMaxZ - instance.gateMinZ + 1;
        BlockPos origin = instance.origin;
        for (int distance = 1; distance <= 6; distance++) {
            for (int offset = 0; offset < Math.max(width, length); offset++) {
                BlockPos[] candidates = {
                        origin.offset(offset, 0, -distance),
                        origin.offset(width - 1 - offset, 0, length - 1 + distance),
                        origin.offset(-distance, 0, offset),
                        origin.offset(width - 1 + distance, 0, length - 1 - offset)
                };
                for (BlockPos feet : candidates) {
                    BlockPos head = feet.above();
                    if (world.getBlockState(feet.below()).isSolid()
                            && world.getBlockState(feet).getCollisionShape(world, feet).isEmpty()
                            && world.getBlockState(head).getCollisionShape(world, head).isEmpty()
                            && world.getBlockState(feet).getFluidState().isEmpty()
                            && world.getBlockState(head).getFluidState().isEmpty()) return feet;
                }
            }
        }
        return origin.offset(width / 2, 0, length + 2);
    }

    private static BlockPos findPortalFrontExit(ServerLevel world, BlockPos portalBase) {
        for (int distance = 6; distance <= 9; distance++) {
            for (int dy = -2; dy <= 2; dy++) {
                BlockPos feet = portalBase.offset(1, dy, -distance);
                BlockPos head = feet.above();
                if (world.getBlockState(feet.below()).isSolid()
                        && world.getBlockState(feet).getCollisionShape(world, feet).isEmpty()
                        && world.getBlockState(head).getCollisionShape(world, head).isEmpty()
                        && world.getBlockState(feet).getFluidState().isEmpty()
                        && world.getBlockState(head).getFluidState().isEmpty()) return feet;
            }
        }
        return portalBase.offset(1, 0, -7);
    }

    /**
     * Each expedition gets a connected, irregular footprint of 12-20 rooms.
     * The abstract 4×5 graph only chooses branch directions; it does not set room coordinates.
     */
    private static final int GRID_WIDTH = 4;
    private static final int GRID_HEIGHT = 5;

    private record DoorwayInfo(int bottomOffset, int clearHeight, BlockState frameState, int horizontalOffset) {}

    private record RoomPlacement(BlockPos origin, int width, int height, int length,
                                 Map<RoomSide, DoorwayInfo> doorways) {
        BlockPos center() { return origin.offset(width / 2, 1, length / 2); }
        int minX() { return origin.getX(); }
        int maxX() { return origin.getX() + width - 1; }
        int minZ() { return origin.getZ(); }
        int maxZ() { return origin.getZ() + length - 1; }
        DoorwayInfo doorway(RoomSide side) { return doorways.get(side); }
    }

    private record PlacedLayout(Map<Integer, RoomPlacement> placements,
                                List<RoomPlacement> rooms, int minX, int maxX, int minZ, int maxZ) {}
    private record MineFootprint(int minX, int maxX, int minZ, int maxZ) {
        boolean intersects(MineFootprint other) {
            return minX <= other.maxX() && maxX >= other.minX()
                    && minZ <= other.maxZ() && maxZ >= other.minZ();
        }
    }

    /** Layout is grown from connected doorways; this validates room footprints and every 5-wide tunnel. */
    private static PlacedLayout tryPlaceRoomLayout(RoomLayout layout, Map<Integer, GeneralConfig.DungeonRoomPoolEntry> chosen,
                                                    int centerX, int centerZ, int corridorMin, int corridorMax) {
        Map<Integer, RoomPlacement> placements = new LinkedHashMap<>();
        List<RoomPlacement> rooms = new ArrayList<>();
        List<MineFootprint> tunnels = new ArrayList<>();
        GeneralConfig.DungeonRoomPoolEntry rootTemplate = chosen.get(layout.startCell());
        if (rootTemplate == null) return null;
        Map<RoomSide, DoorwayInfo> rootDoorways = layout.doorways().getOrDefault(layout.startCell(), Map.of());
        RoomPlacement root = placementAt(centerX - roomWidth(rootTemplate) / 2,
                centerZ - roomLength(rootTemplate) / 2, rootTemplate, rootDoorways);
        placements.put(layout.startCell(), root);
        rooms.add(root);

        for (RoomEdge edge : layout.connections()) {
            RoomPlacement parent = placements.get(edge.first());
            GeneralConfig.DungeonRoomPoolEntry childTemplate = chosen.get(edge.second());
            if (parent == null || childTemplate == null) return null;
            int gap = randomBetween(corridorMin, corridorMax);
            int childX, childZ;
            DoorwayInfo parentDoorway = parent.doorway(edge.firstSide());
            Map<RoomSide, DoorwayInfo> childDoorways =
                    layout.doorways().getOrDefault(edge.second(), Map.of());
            DoorwayInfo childDoorway = childDoorways.get(edge.firstSide().opposite());
            if (parentDoorway == null || childDoorway == null) return null;
            boolean northSouth = edge.firstSide() == RoomSide.NORTH || edge.firstSide() == RoomSide.SOUTH;
            int parentDoorAlong = northSouth
                    ? parent.center().getX() + parentDoorway.horizontalOffset()
                    : parent.center().getZ() + parentDoorway.horizontalOffset();
            switch (edge.firstSide()) {
                case EAST -> {
                    childX = parent.maxX() + 1 + gap;
                    childZ = parentDoorAlong - childDoorway.horizontalOffset() - roomLength(childTemplate) / 2;
                }
                case WEST -> {
                    childX = parent.minX() - gap - roomWidth(childTemplate);
                    childZ = parentDoorAlong - childDoorway.horizontalOffset() - roomLength(childTemplate) / 2;
                }
                case SOUTH -> {
                    childX = parentDoorAlong - childDoorway.horizontalOffset() - roomWidth(childTemplate) / 2;
                    childZ = parent.maxZ() + 1 + gap;
                }
                case NORTH -> {
                    childX = parentDoorAlong - childDoorway.horizontalOffset() - roomWidth(childTemplate) / 2;
                    childZ = parent.minZ() - gap - roomLength(childTemplate);
                }
                default -> throw new IllegalStateException("Unknown room direction");
            }
            RoomPlacement child = placementAt(childX, childZ, childTemplate, childDoorways);
            if (!insideMineBuildBounds(child, centerX, centerZ)) return null;
            for (RoomPlacement previous : rooms) {
                if (roomsOverlapWithClearance(child, previous, 1)) return null;
            }
            for (MineFootprint previousTunnel : tunnels) {
                if (roomIntersectsFootprint(child, previousTunnel)) return null;
            }
            MineFootprint newTunnel = tunnelFootprint(parent, child, edge.firstSide());
            for (RoomPlacement previous : rooms) {
                if (previous == parent) continue;
                if (roomIntersectsFootprint(previous, newTunnel)) return null;
            }
            for (MineFootprint previousTunnel : tunnels) {
                if (newTunnel.intersects(previousTunnel)) return null;
            }
            tunnels.add(newTunnel);
            placements.put(edge.second(), child);
            rooms.add(child);
        }

        int minX = rooms.stream().mapToInt(RoomPlacement::minX).min().orElse(centerX);
        int maxX = rooms.stream().mapToInt(RoomPlacement::maxX).max().orElse(centerX);
        int minZ = rooms.stream().mapToInt(RoomPlacement::minZ).min().orElse(centerZ);
        int maxZ = rooms.stream().mapToInt(RoomPlacement::maxZ).max().orElse(centerZ);
        return new PlacedLayout(placements, rooms, minX, maxX, minZ, maxZ);
    }

    private static int roomWidth(GeneralConfig.DungeonRoomPoolEntry entry) {
        return entry.maxX - entry.minX + 1;
    }

    private static int roomLength(GeneralConfig.DungeonRoomPoolEntry entry) {
        return entry.maxZ - entry.minZ + 1;
    }

    private static RoomPlacement placementAt(int x, int z, GeneralConfig.DungeonRoomPoolEntry template,
                                              Map<RoomSide, DoorwayInfo> doorways) {
        // Translate the template's actual Mirror elevation into the dungeon. This lets rooms
        // designed on different Mirror floors stay on those floors instead of forcing every
        // doorway to one shared Y level. Corridors interpolate between their two door heights.
        int translatedOriginY = 68 + (template.minY - 64);
        return new RoomPlacement(new BlockPos(x, translatedOriginY, z), roomWidth(template),
                template.maxY - template.minY + 1, roomLength(template), Map.copyOf(doorways));
    }

    private static boolean insideMineBuildBounds(RoomPlacement room, int centerX, int centerZ) {
        // clearArea reserves a 105×132 half-footprint around each instance slot.
        int minY = room.origin().getY();
        int maxY = minY + room.height() - 1;
        return room.minX() >= centerX - 100 && room.maxX() <= centerX + 100
                && room.minZ() >= centerZ - 127 && room.maxZ() <= centerZ + 127
                && minY >= -60 && maxY <= 315;
    }

    private static boolean roomsOverlapWithClearance(RoomPlacement a, RoomPlacement b, int clearance) {
        return a.minX() <= b.maxX() + clearance && a.maxX() + clearance >= b.minX()
                && a.minZ() <= b.maxZ() + clearance && a.maxZ() + clearance >= b.minZ();
    }

    private static MineFootprint tunnelFootprint(RoomPlacement from, RoomPlacement to, RoomSide side) {
        DoorwayInfo doorway = from.doorway(side);
        if (doorway == null) return new MineFootprint(0, -1, 0, -1);
        return switch (side) {
            case EAST -> {
                int centerZ = from.center().getZ() + doorway.horizontalOffset();
                yield new MineFootprint(from.maxX(), to.minX(), centerZ - TUNNEL_HALF_WIDTH, centerZ + TUNNEL_HALF_WIDTH);
            }
            case WEST -> {
                int centerZ = from.center().getZ() + doorway.horizontalOffset();
                yield new MineFootprint(to.maxX(), from.minX(), centerZ - TUNNEL_HALF_WIDTH, centerZ + TUNNEL_HALF_WIDTH);
            }
            case SOUTH -> {
                int centerX = from.center().getX() + doorway.horizontalOffset();
                yield new MineFootprint(centerX - TUNNEL_HALF_WIDTH, centerX + TUNNEL_HALF_WIDTH, from.maxZ(), to.minZ());
            }
            case NORTH -> {
                int centerX = from.center().getX() + doorway.horizontalOffset();
                yield new MineFootprint(centerX - TUNNEL_HALF_WIDTH, centerX + TUNNEL_HALF_WIDTH, to.maxZ(), from.minZ());
            }
        };
    }

    private static boolean roomIntersectsFootprint(RoomPlacement room, MineFootprint footprint) {
        return room.minX() <= footprint.maxX() && room.maxX() >= footprint.minX()
                && room.minZ() <= footprint.maxZ() && room.maxZ() >= footprint.minZ();
    }

    private static int configRangeValue(Map<String, Integer> values, String dungeonId, int fallback) {
        if (values == null) return fallback;
        return values.getOrDefault(dungeonId.toLowerCase(Locale.ROOT), fallback);
    }

    public static String roomGenerationSettings(String dungeonId) {
        if (!isSupportedDungeon(dungeonId)) return "ERROR: Dungeon desconocida.";
        GeneralConfig config = ConfigManager.general();
        return "Salas por expedición: " + configRangeValue(config.dungeonRoomCountMin, dungeonId, 12)
                + "–" + configRangeValue(config.dungeonRoomCountMax, dungeonId, 20)
                + ". Las dimensiones de las salas dependen de sus plantillas del Mirror.";
    }

    public static boolean setRoomCountRange(String dungeonId, int min, int max) {
        if (!isSupportedDungeon(dungeonId) || min < 3 || max > GRID_WIDTH * GRID_HEIGHT || min > max) return false;
        GeneralConfig config = ConfigManager.general();
        if (config.dungeonRoomCountMin == null) config.dungeonRoomCountMin = new LinkedHashMap<>();
        if (config.dungeonRoomCountMax == null) config.dungeonRoomCountMax = new LinkedHashMap<>();
        config.dungeonRoomCountMin.put(dungeonId.toLowerCase(Locale.ROOT), min);
        config.dungeonRoomCountMax.put(dungeonId.toLowerCase(Locale.ROOT), max);
        ConfigManager.saveGeneral();
        return true;
    }

    private static void migrateCorridorDefaults() {
        GeneralConfig config = ConfigManager.general();
        if (config.dungeonCorridorLengthMin == null) config.dungeonCorridorLengthMin = new LinkedHashMap<>();
        if (config.dungeonCorridorLengthMax == null) config.dungeonCorridorLengthMax = new LinkedHashMap<>();
        int oldMin = configRangeValue(config.dungeonCorridorLengthMin, "mines", 3);
        int oldMax = configRangeValue(config.dungeonCorridorLengthMax, "mines", 7);
        if (oldMin == 3 && oldMax == 7) {
            config.dungeonCorridorLengthMin.put("mines", 7);
            config.dungeonCorridorLengthMax.put("mines", 22);
            ConfigManager.saveGeneral();
        }
    }

    public static String corridorGenerationSettings(String dungeonId) {
        if (!isSupportedDungeon(dungeonId)) return "ERROR: Dungeon desconocida.";
        migrateCorridorDefaults();
        GeneralConfig config = ConfigManager.general();
        return "Longitud de pasillos: " + configRangeValue(config.dungeonCorridorLengthMin, dungeonId, 7)
                + "–" + configRangeValue(config.dungeonCorridorLengthMax, dungeonId, 22) + " bloques.";
    }

    public static boolean setCorridorLengthRange(String dungeonId, int min, int max) {
        if (!isSupportedDungeon(dungeonId) || min < 7 || max > 22 || min > max) return false;
        GeneralConfig config = ConfigManager.general();
        if (config.dungeonCorridorLengthMin == null) config.dungeonCorridorLengthMin = new LinkedHashMap<>();
        if (config.dungeonCorridorLengthMax == null) config.dungeonCorridorLengthMax = new LinkedHashMap<>();
        config.dungeonCorridorLengthMin.put(dungeonId.toLowerCase(Locale.ROOT), min);
        config.dungeonCorridorLengthMax.put(dungeonId.toLowerCase(Locale.ROOT), max);
        ConfigManager.saveGeneral();
        return true;
    }

    private static int randomBetween(int min, int max) {
        return min >= max ? min : min + RANDOM.nextInt(max - min + 1);
    }

    private static boolean isValidRoomTemplate(GeneralConfig.DungeonRoomPoolEntry entry) {
        if (entry == null) return false;
        int width = entry.maxX - entry.minX + 1;
        int height = entry.maxY - entry.minY + 1;
        int length = entry.maxZ - entry.minZ + 1;
        return width >= 11 && width <= 31 && height >= 7 && height <= 32
                && length >= 11 && length <= 31;
    }

    private static void buildDungeon(MinecraftServer server, ServerLevel target, Instance in) {
        ServerLevel mirror = server.getLevel(MIRROR_MINES);
        if (mirror == null) return;
        clearArea(target, in);
        in.exitGates.clear();

        List<GeneralConfig.DungeonRoomPoolEntry> selectable = getDungeonRoomPool().stream()
                .filter(entry -> entry != null && (entry.weight > 0.0 || isSpawnTemplate(entry))
                        && isValidRoomTemplate(entry))
                .toList();
        if (selectable.isEmpty()) {
            MiModMod.LOGGER.error("[mi_mod] Mines room pool has no valid enabled templates (W 11-31, H 7-16, L 11-31)");
            return;
        }

        GeneralConfig config = ConfigManager.general();
        int roomsMin = Math.max(3, configRangeValue(config.dungeonRoomCountMin, "mines", 12));
        int roomsMax = Math.min(GRID_WIDTH * GRID_HEIGHT, configRangeValue(config.dungeonRoomCountMax, "mines", 20));
        if (roomsMin > roomsMax) { roomsMin = 12; roomsMax = 20; }
        migrateCorridorDefaults();
        int corridorMin = Math.max(7, configRangeValue(config.dungeonCorridorLengthMin, "mines", 7));
        int corridorMax = Math.min(22, configRangeValue(config.dungeonCorridorLengthMax, "mines", 22));
        if (corridorMin > corridorMax) { corridorMin = 7; corridorMax = 22; }

        int roomCount = randomBetween(roomsMin, roomsMax);
        RoomLayout layout = null;
        PlacedLayout placed = null;
        int bestRoomCount = 0;
        // The graph is randomized on every attempt. Reject entire candidates if a room or tunnel
        // would overlap, and retry until a complete layout fits the reserved instance footprint.
        for (int attempt = 0; attempt < 48; attempt++) {
            RoomLayout candidate = generateRoomLayout(roomCount, selectable, mirror);
            PlacedLayout candidatePlacement = tryPlaceRoomLayout(
                    candidate, candidate.templates(), in.x, in.z, corridorMin, corridorMax);
            if (candidatePlacement != null && candidate.cells().size() > bestRoomCount) {
                layout = candidate;
                placed = candidatePlacement;
                bestRoomCount = candidate.cells().size();
            }
            if (candidatePlacement != null && candidate.cells().size() >= roomCount) break;
        }
        if (layout == null || placed == null) {
            MiModMod.LOGGER.error("[mi_mod] could not find a collision-free Mines room layout");
            return;
        }

        List<Integer> roomCells = layout.cells();
        int startCell = layout.startCell();
        List<RoomEdge> connections = layout.connections();
        Map<Integer, GeneralConfig.DungeonRoomPoolEntry> chosenRooms = layout.templates();
        Map<Integer, Set<RoomSide>> templateOpenings = layout.openings();
        Map<Integer, RoomPlacement> placements = placed.placements();
        List<RoomPlacement> allRooms = placed.rooms();
        List<RoomPlacement> enemyRooms = new ArrayList<>();
        if (roomCells.size() < roomCount) {
            MiModMod.LOGGER.warn("[mi_mod] Mines only placed {} of {} requested rooms after collision-safe retries",
                    roomCells.size(), roomCount);
        }

        for (int cell : roomCells) {
            GeneralConfig.DungeonRoomPoolEntry template = chosenRooms.get(cell);
            RoomPlacement placement = placements.get(cell);
            if (placement == null) continue;
            copyRoom(mirror, target, new BlockPos(template.minX, template.minY, template.minZ),
                    new BlockPos(template.maxX, template.maxY, template.maxZ), placement.origin());
            placeRoomSpawnProof(target, placement);
            if ("enemy".equalsIgnoreCase(template.category)) enemyRooms.add(placement);
        }

        in.spawnPoint = findSafeSpawn(target, placements.get(startCell));

        List<Map.Entry<Integer, RoomSide>> exitCandidates = new ArrayList<>();
        for (int cell : roomCells) {
            for (RoomSide side : templateOpenings.getOrDefault(cell, Set.of())) {
                boolean alreadyConnected = connections.stream().anyMatch(edge ->
                        edge.contains(cell) && edge.sideFrom(cell) == side);
                if (!alreadyConnected) exitCandidates.add(Map.entry(cell, side));
            }
        }
        Map<Integer, Set<RoomSide>> exitSides = new HashMap<>();
        for (Map.Entry<Integer, RoomSide> exit : exitCandidates)
            exitSides.computeIfAbsent(exit.getKey(), ignored -> EnumSet.noneOf(RoomSide.class))
                    .add(exit.getValue());
        int exitCount = exitCandidates.size();

        for (int cell : roomCells) {
            RoomPlacement room = placements.get(cell);
            if (room == null) continue;
            for (RoomSide side : RoomSide.values()) {
                boolean connected = connections.stream()
                        .anyMatch(edge -> edge.contains(cell) && edge.sideFrom(cell) == side)
                        || exitSides.getOrDefault(cell, Set.of()).contains(side);
                setRoomDoorway(target, room, side, connected);
            }
            int expectedConnections = templateOpenings.getOrDefault(cell, Set.of()).size();
            int actualConnections = roomDegree(connections, cell)
                    + (int) exitCandidates.stream().filter(exit -> exit.getKey() == cell).count();
            if (expectedConnections != actualConnections) {
                MiModMod.LOGGER.error("[mi_mod] room {} has {} doorways but {} connections",
                        cell, expectedConnections, actualConnections);
            }
        }

        // Every parent→child edge received its own independent gap during placement.
        for (RoomEdge edge : connections) {
            RoomPlacement first = placements.get(edge.first());
            RoomPlacement second = placements.get(edge.second());
            if (first == null || second == null) continue;
            switch (edge.firstSide()) {
                default -> buildTunnelSegment(target, first, edge.firstSide(), second);
            }
        }

        for (Map.Entry<Integer, RoomSide> exit : exitCandidates) {
            ExitGate gate = gateAtRoomSide(placements.get(exit.getKey()), exit.getValue());
            in.exitGates.add(gate);
            placeExitGate(target, in.id, gate);
        }

        int totalWidth = placed.maxX() - placed.minX() + 1;
        int totalLength = placed.maxZ() - placed.minZ() + 1;
        placeDungeonRoof(target, placed.minX(), placed.minZ(), totalWidth, totalLength);

        spawnMineEnemies(target, in, enemyRooms, allRooms);
        long enemyRoomCount = chosenRooms.values().stream()
                .filter(room -> "enemy".equalsIgnoreCase(room.category)).count();
        MiModMod.LOGGER.info("[mi_mod] generated irregular Mines expedition with {} rooms ({} enemy rooms), {} exits; each corridor {}–{} blocks",
                roomCells.size(), enemyRoomCount, exitCount, corridorMin, corridorMax);
        MiModMod.LOGGER.info("[mi_mod] connection rule: every detected room doorway is matched to exactly one room tunnel or exit gate; one-door templates are eligible as leaf rooms");
    }

    /**
     * Finds a player-sized, dry, non-colliding space with a solid floor inside the entrance room.
     * If a custom template has no usable opening, a small safe spawn point is carved at its center.
     */
    private static BlockPos findSafeSpawn(ServerLevel world, RoomPlacement room) {
        BlockPos origin = room.origin();
        for (int radius = 0; radius <= Math.max(room.width(), room.length()) / 2; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy = 1; dy <= room.height() - 2; dy++) {
                        int x = room.width() / 2 + dx;
                        int z = room.length() / 2 + dz;
                        if (x < 1 || x >= room.width() - 1 || z < 1 || z >= room.length() - 1) continue;
                        BlockPos feet = origin.offset(x, dy, z);
                        if (isSafeSpawnPosition(world, feet)) return feet;
                    }
                }
            }
        }
        BlockPos fallback = origin.offset(room.width() / 2, 1, room.length() / 2);
        BlockPos floor = fallback.below();
        if (!world.getBlockState(floor).isSolid())
            world.setBlock(floor, Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
        world.setBlock(fallback, Blocks.AIR.defaultBlockState(), 3);
        world.setBlock(fallback.above(), Blocks.AIR.defaultBlockState(), 3);
        MiModMod.LOGGER.warn("[mi_mod] entrance template had no safe spawn; carved a floor-level fallback at {}", fallback);
        return fallback;
    }

    private static boolean isSafeSpawnPosition(ServerLevel world, BlockPos feet) {
        if (feet.getY() <= world.getMinBuildHeight() || feet.getY() + 1 >= world.getMaxBuildHeight())
            return false;
        var feetState = world.getBlockState(feet);
        var headState = world.getBlockState(feet.above());
        var floorState = world.getBlockState(feet.below());
        return feetState.getCollisionShape(world, feet).isEmpty()
                && headState.getCollisionShape(world, feet.above()).isEmpty()
                && feetState.getFluidState().isEmpty()
                && headState.getFluidState().isEmpty()
                && floorState.isSolid();
    }

    private static GeneralConfig.DungeonRoomPoolEntry chooseRoomTemplate(
            List<GeneralConfig.DungeonRoomPoolEntry> pool) {
        double totalWeight = pool.stream().mapToDouble(entry -> Math.max(0.0, entry.weight)).sum();
        if (totalWeight <= 0.0)
            return pool.stream().max(Comparator.comparingDouble(entry -> entry.weight)).orElse(pool.get(0));
        double roll = RANDOM.nextDouble() * totalWeight;
        for (GeneralConfig.DungeonRoomPoolEntry entry : pool) {
            roll -= Math.max(0.0, entry.weight);
            if (roll < 0.0) return entry;
        }
        return pool.get(pool.size() - 1);
    }

    private record RoomTemplateInfo(GeneralConfig.DungeonRoomPoolEntry entry,
                                    Map<RoomSide, DoorwayInfo> doorways) {
        Set<RoomSide> openings() { return doorways.keySet(); }
    }
    private record RoomExpansion(int parent, int child, RoomSide side, List<RoomTemplateInfo> childTemplates) {}
    private record RoomLayout(List<Integer> cells, int startCell,
                               Map<Integer, GeneralConfig.DungeonRoomPoolEntry> templates,
                               Map<Integer, Set<RoomSide>> openings,
                               Map<Integer, Map<RoomSide, DoorwayInfo>> doorways,
                               List<RoomEdge> connections) {}

    /** Detects each side's own door height, elevation and frame material inside its Mx/Mn volume. */
    private static RoomTemplateInfo detectTemplateInfo(ServerLevel mirror,
                                                        GeneralConfig.DungeonRoomPoolEntry entry) {
        EnumMap<RoomSide, DoorwayInfo> doorways = new EnumMap<>(RoomSide.class);
        int centerX = entry.minX + (entry.maxX - entry.minX + 1) / 2;
        int centerZ = entry.minZ + (entry.maxZ - entry.minZ + 1) / 2;
        int roomHeight = entry.maxY - entry.minY + 1;

        for (RoomSide side : RoomSide.values()) {
            int sideLength = (side == RoomSide.NORTH || side == RoomSide.SOUTH)
                    ? entry.maxX - entry.minX + 1 : entry.maxZ - entry.minZ + 1;
            int maxOffset = sideLength / 2 - TUNNEL_HALF_WIDTH - 1;
            boolean foundDoorway = false;
            for (int horizontalOffset = -maxOffset; horizontalOffset <= maxOffset && !foundDoorway;
                 horizontalOffset++) {
                for (int bottomOffset = 1; bottomOffset <= roomHeight - MIN_DOORWAY_HEIGHT - 1;
                     bottomOffset++) {
                    if (!isDoorwayRowClear(mirror, entry, side, centerX, centerZ,
                            horizontalOffset, bottomOffset)) continue;
                    if (bottomOffset > 1 && isDoorwayRowClear(mirror, entry, side, centerX, centerZ,
                            horizontalOffset, bottomOffset - 1)) continue;

                    int clearHeight = 0;
                    for (int yOffset = bottomOffset;
                         yOffset <= roomHeight - 2 && clearHeight < MAX_TUNNEL_HEIGHT; yOffset++) {
                        if (!isDoorwayRowClear(mirror, entry, side, centerX, centerZ,
                                horizontalOffset, yOffset)) break;
                        clearHeight++;
                    }
                    if (clearHeight < MIN_DOORWAY_HEIGHT) continue;

                    BlockState frame = sampleDoorFrameBlock(mirror, entry, side,
                            centerX, centerZ, horizontalOffset, bottomOffset, clearHeight);
                    doorways.put(side, new DoorwayInfo(bottomOffset, clearHeight, frame, horizontalOffset));
                    foundDoorway = true;
                    break;
                }
            }
        }
        return new RoomTemplateInfo(entry, Map.copyOf(doorways));
    }

    private static boolean isDoorwayRowClear(ServerLevel world,
                                             GeneralConfig.DungeonRoomPoolEntry entry,
                                             RoomSide side, int centerX, int centerZ,
                                             int horizontalOffset, int yOffset) {
        for (int offset = -TUNNEL_CLEAR_HALF_WIDTH; offset <= TUNNEL_CLEAR_HALF_WIDTH; offset++) {
            BlockPos pos = doorwayWallPosition(entry, side, centerX, centerZ,
                    horizontalOffset, offset, yOffset);
            BlockState state = world.getBlockState(pos);
            if (!state.getCollisionShape(world, pos).isEmpty() || !state.getFluidState().isEmpty()) return false;
        }
        return true;
    }

    private static BlockPos doorwayWallPosition(GeneralConfig.DungeonRoomPoolEntry entry,
                                                 RoomSide side, int centerX, int centerZ,
                                                 int horizontalOffset, int openingOffset, int yOffset) {
        return switch (side) {
            case NORTH -> new BlockPos(centerX + horizontalOffset + openingOffset, entry.minY + yOffset, entry.minZ);
            case SOUTH -> new BlockPos(centerX + horizontalOffset + openingOffset, entry.minY + yOffset, entry.maxZ);
            case WEST -> new BlockPos(entry.minX, entry.minY + yOffset, centerZ + horizontalOffset + openingOffset);
            case EAST -> new BlockPos(entry.maxX, entry.minY + yOffset, centerZ + horizontalOffset + openingOffset);
        };
    }

    private static BlockState sampleDoorFrameBlock(ServerLevel world,
                                                    GeneralConfig.DungeonRoomPoolEntry entry,
                                                    RoomSide side, int centerX, int centerZ,
                                                    int horizontalOffset, int bottomOffset, int clearHeight) {
        Map<Block, Integer> counts = new HashMap<>();
        // Door jambs: the two blocks either side of the three-block clear passage.
        for (int y = bottomOffset; y < bottomOffset + clearHeight; y++) {
            for (int offset : new int[]{-TUNNEL_HALF_WIDTH, TUNNEL_HALF_WIDTH}) {
                BlockPos pos = doorwayWallPosition(entry, side, centerX, centerZ,
                        horizontalOffset, offset, y);
                addFrameCandidate(world, counts, world.getBlockState(pos), pos);
            }
        }
        // Lintel: blocks immediately above the opening, including its centre.
        int lintelY = bottomOffset + clearHeight;
        for (int offset = -TUNNEL_CLEAR_HALF_WIDTH; offset <= TUNNEL_CLEAR_HALF_WIDTH; offset++) {
            BlockPos pos = doorwayWallPosition(entry, side, centerX, centerZ,
                    horizontalOffset, offset, lintelY);
            addFrameCandidate(world, counts, world.getBlockState(pos), pos);
        }
        Block frameBlock = counts.entrySet().stream()
                .max(Map.Entry.<Block, Integer>comparingByValue())
                .map(Map.Entry::getKey).orElse(Blocks.DEEPSLATE_BRICKS);
        return frameBlock.defaultBlockState();
    }

    private static void addFrameCandidate(ServerLevel world, Map<Block, Integer> counts,
                                          BlockState state, BlockPos pos) {
        if (state.getCollisionShape(world, pos).isEmpty() || !state.getFluidState().isEmpty()) return;
        if (state.is(MiModMod.MX_MARKER) || state.is(MiModMod.MN_MARKER)
                || state.is(MiModMod.MINE_ORE_MARKER)) return;
        counts.merge(state.getBlock(), 1, Integer::sum);
    }

    private static int neighborForSide(int index, RoomSide side) {
        int row = index / GRID_WIDTH;
        int col = index % GRID_WIDTH;
        return switch (side) {
            case NORTH -> row > 0 ? index - GRID_WIDTH : -1;
            case SOUTH -> row < GRID_HEIGHT - 1 ? index + GRID_WIDTH : -1;
            case WEST -> col > 0 ? index - 1 : -1;
            case EAST -> col < GRID_WIDTH - 1 ? index + 1 : -1;
        };
    }

    private static boolean hasUnoccupiedExit(RoomTemplateInfo template, int cell,
                                              int parent, Set<Integer> selected) {
        for (RoomSide side : template.openings()) {
            int next = neighborForSide(cell, side);
            if (next >= 0 && next != parent && !selected.contains(next)) return true;
        }
        return false;
    }

    private static RoomTemplateInfo chooseRoomByChance(List<RoomTemplateInfo> pool) {
        double totalWeight = pool.stream()
                .mapToDouble(info -> Math.max(0.0, info.entry().weight)).sum();
        if (totalWeight <= 0.0)
            return pool.stream()
                    .max(Comparator.comparingDouble(info -> info.entry().weight))
                    .orElse(pool.get(0));
        double roll = RANDOM.nextDouble() * totalWeight;
        for (RoomTemplateInfo info : pool) {
            roll -= Math.max(0.0, info.entry().weight);
            if (roll < 0.0) return info;
        }
        return pool.get(pool.size() - 1);
    }

    /**
     * Grow a random connected topology. A room can only connect through its own Mirror doorway;
     * physical placement and corridor distances are computed independently afterwards.
     */
    private static boolean isSpawnTemplate(GeneralConfig.DungeonRoomPoolEntry entry) {
        return entry != null && ("spawn".equalsIgnoreCase(entry.id)
                || "spawn".equalsIgnoreCase(entry.displayName));
    }

    private static RoomLayout generateRoomLayout(int desiredCount,
            List<GeneralConfig.DungeonRoomPoolEntry> pool, ServerLevel mirror) {
        List<RoomTemplateInfo> detected = pool.stream()
                .filter(entry -> entry != null && (entry.weight > 0.0 || isSpawnTemplate(entry)))
                .map(entry -> detectTemplateInfo(mirror, entry))
                .toList();
        RoomTemplateInfo spawnTemplate = detected.stream()
                .filter(info -> isSpawnTemplate(info.entry()))
                .findFirst().orElse(null);
        if (spawnTemplate != null && spawnTemplate.openings().isEmpty())
            MiModMod.LOGGER.warn("[mi_mod] SPAWN room has no connected doorway; it will still be placed as the entrance room");
        List<RoomTemplateInfo> templates = detected.stream()
                .filter(info -> !isSpawnTemplate(info.entry()))
                .filter(info -> !info.openings().isEmpty())
                .toList();
        if (templates.isEmpty() && spawnTemplate == null)
            throw new IllegalStateException("No enabled room template has an open doorway");

        List<Integer> centralCells = new ArrayList<>(List.of(5, 6, 9, 10));
        Collections.shuffle(centralCells, RANDOM);
        int startCell = centralCells.get(0);
        List<RoomTemplateInfo> roots;
        if (spawnTemplate != null) {
            // SPAWN is the sole entrance room in this expedition, regardless of its weight.
            roots = List.of(spawnTemplate);
        } else {
            roots = templates.stream()
                    .filter(info -> info.openings().stream().filter(side -> neighborForSide(startCell, side) >= 0).count() >= 2)
                    .toList();
            if (roots.isEmpty()) roots = templates.stream()
                    .filter(info -> info.openings().stream().anyMatch(side -> neighborForSide(startCell, side) >= 0))
                    .toList();
            if (roots.isEmpty()) throw new IllegalStateException("No room has an opening facing an available grid cell");
        }

        List<Integer> cells = new ArrayList<>();
        Map<Integer, GeneralConfig.DungeonRoomPoolEntry> chosen = new HashMap<>();
        Map<Integer, Set<RoomSide>> openings = new HashMap<>();
        Map<Integer, Map<RoomSide, DoorwayInfo>> doorways = new HashMap<>();
        List<RoomEdge> connections = new ArrayList<>();
        Set<Integer> selected = new HashSet<>();
        RoomTemplateInfo root = chooseRoomByChance(roots);
        cells.add(startCell);
        selected.add(startCell);
        chosen.put(startCell, root.entry());
        openings.put(startCell, root.openings());
        doorways.put(startCell, root.doorways());

        while (cells.size() < desiredCount) {
            List<RoomExpansion> frontier = new ArrayList<>();
            for (int parent : cells) {
                Set<RoomSide> parentOpenings = openings.getOrDefault(parent, Set.of());
                for (RoomSide side : parentOpenings) {
                    int child = neighborForSide(parent, side);
                    if (child < 0 || selected.contains(child)) continue;
                    List<RoomTemplateInfo> compatible = templates.stream()
                            .filter(info -> info.openings().contains(side.opposite()))
                            .toList();
                    if (!compatible.isEmpty())
                        frontier.add(new RoomExpansion(parent, child, side, compatible));
                }
            }
            if (frontier.isEmpty()) break;

            RoomExpansion next = frontier.get(RANDOM.nextInt(frontier.size()));
            RoomTemplateInfo template = chooseRoomByChance(next.childTemplates());
            cells.add(next.child());
            selected.add(next.child());
            chosen.put(next.child(), template.entry());
            openings.put(next.child(), template.openings());
            doorways.put(next.child(), template.doorways());
            connections.add(new RoomEdge(next.parent(), next.child(), next.side()));
        }

        return new RoomLayout(cells, startCell, chosen, openings, doorways, connections);
    }


    private static List<Integer> gridNeighbours(int index) {
        List<Integer> neighbours = new ArrayList<>(4);
        for (RoomSide side : RoomSide.values()) {
            int next = neighborForSide(index, side);
            if (next >= 0) neighbours.add(next);
        }
        return neighbours;
    }

    private static boolean hasRoomConnection(List<RoomEdge> connections, int first, int second) {
        for (RoomEdge edge : connections) {
            if (edge.contains(first) && edge.contains(second)) return true;
        }
        return false;
    }

    private static int roomDegree(List<RoomEdge> connections, int index) {
        int degree = 0;
        for (RoomEdge edge : connections) if (edge.contains(index)) degree++;
        return degree;
    }

    private static RoomSide directionBetween(int from, int to) {
        int rowDifference = to / GRID_WIDTH - from / GRID_WIDTH;
        int colDifference = to % GRID_WIDTH - from % GRID_WIDTH;
        if (rowDifference < 0) return RoomSide.NORTH;
        if (rowDifference > 0) return RoomSide.SOUTH;
        if (colDifference < 0) return RoomSide.WEST;
        return RoomSide.EAST;
    }

    private static void setRoomDoorway(ServerLevel world, RoomPlacement room,
                                       RoomSide side, boolean connected) {
        BlockPos origin = room.origin();
        int maxX = origin.getX() + room.width() - 1;
        int maxZ = origin.getZ() + room.length() - 1;
        int alongLength = (side == RoomSide.NORTH || side == RoomSide.SOUTH)
                ? room.width() : room.length();
        DoorwayInfo doorway = room.doorway(side);
        int doorwayStart = doorway == null ? -1 : doorway.bottomOffset();
        int doorwayHeight = doorway == null ? 0 : doorway.clearHeight();
        BlockState frameState = doorway == null ? Blocks.DEEPSLATE_BRICKS.defaultBlockState()
                : doorway.frameState();

        for (int along = 0; along < alongLength; along++) {
            int offset = along - alongLength / 2;
            for (int dy = 1; dy <= room.height() - 1; dy++) {
                BlockPos pos = switch (side) {
                    case NORTH -> new BlockPos(origin.getX() + along, origin.getY() + dy, origin.getZ());
                    case SOUTH -> new BlockPos(origin.getX() + along, origin.getY() + dy, maxZ);
                    case WEST -> new BlockPos(origin.getX(), origin.getY() + dy, origin.getZ() + along);
                    case EAST -> new BlockPos(maxX, origin.getY() + dy, origin.getZ() + along);
                };
                boolean passage = connected && doorway != null
                        && Math.abs(offset - doorway.horizontalOffset()) <= TUNNEL_CLEAR_HALF_WIDTH
                        && dy >= doorwayStart && dy < doorwayStart + doorwayHeight;
                if (passage) {
                    for (int depth = 0; depth <= 1; depth++) {
                        BlockPos inner = switch (side) {
                            case NORTH -> pos.offset(0, 0, depth);
                            case SOUTH -> pos.offset(0, 0, -depth);
                            case WEST -> pos.offset(depth, 0, 0);
                            case EAST -> pos.offset(-depth, 0, 0);
                        };
                        world.setBlock(inner, Blocks.AIR.defaultBlockState(), 3);
                    }
                    continue;
                }

                if (world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) {
                    boolean lintel = connected && doorway != null
                            && dy == doorwayStart + doorwayHeight
                            && Math.abs(offset - doorway.horizontalOffset()) <= TUNNEL_HALF_WIDTH;
                    world.setBlock(pos, lintel ? Blocks.DEEPSLATE_TILES.defaultBlockState() : frameState, 3);
                }
            }
        }
    }

    private static ExitGate gateAtRoomSide(RoomPlacement room, RoomSide side) {
        BlockPos origin = room.origin();
        int centerX = origin.getX() + room.width() / 2;
        int centerZ = origin.getZ() + room.length() / 2;
        int maxX = origin.getX() + room.width() - 1;
        int maxZ = origin.getZ() + room.length() - 1;
        DoorwayInfo doorway = room.doorway(side);
        int doorwayY = origin.getY() + (doorway == null ? 1 : doorway.bottomOffset());
        int horizontalOffset = doorway == null ? 0 : doorway.horizontalOffset();
        return switch (side) {
            case NORTH -> new ExitGate(new BlockPos(centerX + horizontalOffset - 1, doorwayY, origin.getZ()), true);
            case SOUTH -> new ExitGate(new BlockPos(centerX + horizontalOffset - 1, doorwayY, maxZ), true);
            case WEST -> new ExitGate(new BlockPos(origin.getX(), doorwayY, centerZ + horizontalOffset - 1), false);
            case EAST -> new ExitGate(new BlockPos(maxX, doorwayY, centerZ + horizontalOffset - 1), false);
        };
    }

    private static void placeExitGate(ServerLevel world, UUID instanceId, ExitGate gate) {
        for (int width = 0; width < 3; width++) {
            for (int dy = 0; dy < 4; dy++) {
                BlockPos pos = gate.base().offset(gate.spansX() ? width : 0, dy, gate.spansX() ? 0 : width);
                world.setBlock(pos, MiModMod.DUNGEON_GATE.defaultBlockState(), 3);
                GATE_LINKS.put(key(world, pos), instanceId);
            }
        }
    }

    private static void removeExitGate(ServerLevel world, ExitGate gate) {
        for (int width = 0; width < 3; width++) {
            for (int dy = 0; dy < 4; dy++) {
                BlockPos pos = gate.base().offset(gate.spansX() ? width : 0, dy, gate.spansX() ? 0 : width);
                // Only clear our portal blocks. This also safely removes older 2×3 gates
                // without accidentally deleting neighbouring room blocks after the size upgrade.
                if (world.getBlockState(pos).is(MiModMod.DUNGEON_GATE))
                    world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                GATE_LINKS.remove(key(world, pos));
            }
        }
    }

    private static void buildTunnelSegment(ServerLevel world, RoomPlacement from,
                                            RoomSide side, RoomPlacement to) {
        DoorwayInfo fromDoor = from.doorway(side);
        DoorwayInfo toDoor = to.doorway(side.opposite());
        if (fromDoor == null || toDoor == null) {
            MiModMod.LOGGER.warn("[mi_mod] tunnel skipped because one connected room has no detected doorway: {} -> {}",
                    side, side.opposite());
            return;
        }

        int x1, z1, x2, z2;
        switch (side) {
            case EAST -> {
                x1 = from.maxX(); z1 = from.center().getZ() + fromDoor.horizontalOffset();
                x2 = to.minX(); z2 = to.center().getZ() + toDoor.horizontalOffset();
            }
            case WEST -> {
                x1 = from.minX(); z1 = from.center().getZ() + fromDoor.horizontalOffset();
                x2 = to.maxX(); z2 = to.center().getZ() + toDoor.horizontalOffset();
            }
            case SOUTH -> {
                x1 = from.center().getX() + fromDoor.horizontalOffset(); z1 = from.maxZ();
                x2 = to.center().getX() + toDoor.horizontalOffset(); z2 = to.minZ();
            }
            case NORTH -> {
                x1 = from.center().getX() + fromDoor.horizontalOffset(); z1 = from.minZ();
                x2 = to.center().getX() + toDoor.horizontalOffset(); z2 = to.maxZ();
            }
            default -> throw new IllegalStateException("Unknown tunnel direction");
        }
        if (x1 != x2 && z1 != z2) return;

        int dx = Integer.compare(x2, x1), dz = Integer.compare(z2, z1);
        int length = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        if (length <= 0) return;

        int startFloorY = from.origin().getY() + fromDoor.bottomOffset() - 1;
        int endFloorY = to.origin().getY() + toDoor.bottomOffset() - 1;
        BlockState startFrame = fromDoor.frameState();
        BlockState endFrame = toDoor.frameState();

        for (int step = 0; step <= length; step++) {
            double progress = (double) step / (double) length;
            int cx = x1 + dx * step, cz = z1 + dz * step;
            int floorY = interpolateTunnelValue(startFloorY, endFloorY, progress);
            int clearHeight = Math.max(MIN_DOORWAY_HEIGHT,
                    interpolateTunnelValue(fromDoor.clearHeight(), toDoor.clearHeight(), progress));

            for (int width = -TUNNEL_HALF_WIDTH; width <= TUNNEL_HALF_WIDTH; width++) {
                int px = cx + (dx == 0 ? width : 0);
                int pz = cz + (dz == 0 ? width : 0);
                world.setBlock(new BlockPos(px, floorY, pz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);

                for (int h = 1; h <= clearHeight; h++) {
                    BlockPos space = new BlockPos(px, floorY + h, pz);
                    if (Math.abs(width) == TUNNEL_HALF_WIDTH) {
                        world.setBlock(space, blendFrameBlock(startFrame, endFrame, progress, space), 3);
                    } else {
                        world.setBlock(space, Blocks.AIR.defaultBlockState(), 3);
                    }
                }

                // A two-layer roof follows the gradual changes in both door height and floor level.
                world.setBlock(new BlockPos(px, floorY + clearHeight + 1, pz),
                        Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
                world.setBlock(new BlockPos(px, floorY + clearHeight + 2, pz),
                        Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
            }
        }
    }

    private static int interpolateTunnelValue(int start, int end, double progress) {
        return (int) Math.round(start + (end - start) * progress);
    }

    private static BlockState blendFrameBlock(BlockState start, BlockState end,
                                               double progress, BlockPos position) {
        if (start.getBlock() == end.getBlock() || progress <= 0.0) return start;
        if (progress >= 1.0) return end;
        long hash = (long) position.getX() * 341873128712L
                ^ (long) position.getY() * 132897987541L
                ^ (long) position.getZ() * 42317861L;
        double sample = Math.floorMod(hash, 10_000L) / 10_000.0;
        return sample < progress ? end : start;
    }

    private static void buildConnector(ServerLevel world, int x, int y, int z, boolean northSouth) {
        for (int a = 0; a < TUNNEL_HALF_WIDTH * 2 + 1; a++)
            for (int b = -TUNNEL_HALF_WIDTH; b <= TUNNEL_HALF_WIDTH; b++) {
            int px = northSouth ? x + b : x + a;
            int pz = northSouth ? z + a : z + b;
            world.setBlock(new BlockPos(px, y, pz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            for (int h = 1; h <= 4; h++) {
                world.setBlock(new BlockPos(px, y + h, pz), Blocks.AIR.defaultBlockState(), 3);
                if (Math.abs(b) == TUNNEL_HALF_WIDTH)
                    world.setBlock(new BlockPos(px, y + h, pz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            }
            world.setBlock(new BlockPos(px, y + 5, pz),
                    Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
            world.setBlock(new BlockPos(px, y + 6, pz),
                    Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
        }
    }

    private static void copyRoom(ServerLevel mirror, ServerLevel target, Room room, BlockPos destination) {
        copyRoom(mirror, target, room.min, room.max, destination);
    }

    private static void copyRoom(ServerLevel mirror, ServerLevel target, BlockPos min, BlockPos max,
                                  BlockPos destination) {
        for (int x = 0; x <= max.getX() - min.getX(); x++)
            for (int y = 0; y <= max.getY() - min.getY(); y++)
                for (int z = 0; z <= max.getZ() - min.getZ(); z++) {
                    BlockPos sourcePos = min.offset(x, y, z);
                    var state = mirror.getBlockState(sourcePos);
                    // Template bounds are metadata only; never place their invisible markers in the dungeon.
                    if (state.is(MiModMod.MX_MARKER) || state.is(MiModMod.MN_MARKER)) {
                        state = Blocks.AIR.defaultBlockState();
                    } else if (state.getLightEmission() > 0) {
                        state = Blocks.AIR.defaultBlockState();
                    } else if (state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.GOLD_BLOCK)) {
                        state = Blocks.DEEPSLATE_TILES.defaultBlockState();
                    } else if (state.is(Blocks.REDSTONE_BLOCK) || state.is(Blocks.DIAMOND_BLOCK)) {
                        state = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
                    } else if (state.is(MiModMod.MINE_ORE_MARKER)) {
                        state = chooseDungeonMineOre();
                    }
                    BlockPos targetPos = destination.offset(x, y, z);
                    target.setBlock(targetPos, state, 3);
                    if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL)) {
                        populateDungeonContainer(target, targetPos);
                    }
                }
    }

    /** Converts a placed marker immediately outside the mine mirror dimension. */
    public static void convertPlacedMineMarker(Level level, BlockPos pos) {
        if (level.isClientSide || level.dimension().equals(MIRROR_MINES)) return;
        level.setBlock(pos, chooseDungeonMineOre(), 3);
    }

    /** Replaces a template marker with a weighted vanilla ore when a room is copied. */
    private static net.minecraft.world.level.block.state.BlockState chooseDungeonMineOre() {
        List<GeneralConfig.OreConversionEntry> entries = ConfigManager.general().dungeonMineOreConversions;
        if (entries == null || entries.isEmpty()) return Blocks.COAL_ORE.defaultBlockState();
        double total = entries.stream().filter(e -> e != null && e.block != null && !e.block.isBlank())
                .mapToDouble(e -> Math.max(0.0, e.chancePercent)).sum();
        if (total <= 0.0) return Blocks.COAL_ORE.defaultBlockState();
        double roll = RANDOM.nextDouble() * total;
        for (GeneralConfig.OreConversionEntry entry : entries) {
            if (entry == null || entry.block == null || entry.block.isBlank()) continue;
            roll -= Math.max(0.0, entry.chancePercent);
            if (roll < 0.0) {
                try {
                    var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(entry.block));
                    if (block != Blocks.AIR) return block.defaultBlockState();
                } catch (Exception ignored) {
                    MiModMod.LOGGER.warn("[mi_mod] invalid dungeon ore block id: {}", entry.block);
                }
                break;
            }
        }
        return Blocks.COAL_ORE.defaultBlockState();
    }

    /**
     * Every copied mine container gets its own table. Each entry is rolled independently,
     * and successful stacks are placed in randomly selected, distinct inventory slots.
     */
    private static void populateDungeonContainer(ServerLevel world, BlockPos pos) {
        var blockEntity = world.getBlockEntity(pos);
        if (!(blockEntity instanceof Container container)) return;

        List<GeneralConfig.DungeonLootEntry> pool;
        if (world.getBlockState(pos).is(Blocks.BARREL))
            pool = ConfigManager.general().dungeonMineBarrelLoot;
        else if (world.getBlockState(pos).is(Blocks.CHEST))
            pool = ConfigManager.general().dungeonMineChestLoot;
        else return;

        container.clearContent();
        if (pool == null || pool.isEmpty()) return;
        List<Integer> availableSlots = new ArrayList<>();
        for (int slot = 0; slot < container.getContainerSize(); slot++) availableSlots.add(slot);
        Collections.shuffle(availableSlots, RANDOM);
        int nextSlot = 0;

        for (GeneralConfig.DungeonLootEntry entry : pool) {
            if (entry == null || entry.item == null || entry.item.isBlank()
                    || entry.chancePercent <= 0 || RANDOM.nextDouble() * 100.0 >= entry.chancePercent)
                continue;
            if (nextSlot >= availableSlots.size()) break;

            Item item;
            try {
                item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.item));
            } catch (Exception ignored) {
                continue;
            }
            if (item == Items.AIR) continue;

            int min = Math.max(1, Math.min(entry.minCount, entry.maxCount));
            int max = Math.max(min, Math.max(entry.minCount, entry.maxCount));
            int count = min + RANDOM.nextInt(max - min + 1);
            ItemStack stack = new ItemStack(item, Math.min(count, item.getDefaultMaxStackSize()));
            applyDungeonLootEnchantment(world, stack, entry.enchantment);
            container.setItem(availableSlots.get(nextSlot++), stack);
        }
        container.setChanged();
    }

    private static void applyDungeonLootEnchantment(ServerLevel world, ItemStack stack, String specification) {
        if (specification == null || specification.isBlank()) return;
        String[] parts = specification.split(":");
        if (parts.length != 3) return;
        try {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(parts[0], parts[1]);
            int level = Math.max(1, Integer.parseInt(parts[2]));
            var key = ResourceKey.create(Registries.ENCHANTMENT, id);
            var enchantments = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            var enchantment = enchantments.get(key);
            enchantment.ifPresent(holder -> stack.enchant(holder, level));
        } catch (Exception exception) {
            MiModMod.LOGGER.warn("[mi_mod] invalid dungeon loot enchantment: {}", specification);
        }
    }

    private static void spawnMineEnemies(ServerLevel world, Instance in,
                                         List<RoomPlacement> enemyRooms,
                                         List<RoomPlacement> allRooms) {
        int configuredCount = Math.max(1, ConfigManager.general().dungeonMineMobCount);
        List<RoomPlacement> spawnRooms = !enemyRooms.isEmpty() ? enemyRooms : allRooms;
        if (spawnRooms.isEmpty()) {
            MiModMod.LOGGER.warn("[mi_mod] no generated rooms available for Mine mob spawning");
            return;
        }
        int total = enemyRooms.isEmpty() ? configuredCount * 4
                : Math.max(enemyRooms.size(), configuredCount * 4);
        int spawned = 0;
        for (int i = 0; i < total; i++) {
            Entity entity = switch (RANDOM.nextInt(4)) {
                case 0 -> EntityType.ZOMBIE.create(world);
                case 1 -> EntityType.SKELETON.create(world);
                case 2 -> EntityType.SPIDER.create(world);
                default -> EntityType.CAVE_SPIDER.create(world);
            };
            if (!(entity instanceof Mob mob)) continue;
            RoomPlacement room = spawnRooms.get(RANDOM.nextInt(spawnRooms.size()));
            if (!moveMobToSafeRoomPosition(world, room, mob)) {
                MiModMod.LOGGER.warn("[mi_mod] skipped {}: no safe position inside room {}",
                        BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()), room.origin());
                continue;
            }
            DungeonMineMobManager.apply(mob);
            if (world.addFreshEntity(mob)) spawned++;
        }
        MiModMod.LOGGER.info("[mi_mod] Mine dungeon spawned {}/{} mobs inside room templates", spawned, total);
    }

    /**
     * Dungeon enemies may only spawn in dark spaces. The one-block safety margin
     * prevents a mob from appearing immediately beside a torch or another light source.
     */
    private static boolean isDarkEnoughToSpawn(ServerLevel world, AABB mobBox) {
        AABB lightCheck = mobBox.inflate(1.0);
        int minX = (int) Math.floor(lightCheck.minX + 1.0E-4);
        int maxX = (int) Math.floor(lightCheck.maxX - 1.0E-4);
        int minY = (int) Math.floor(lightCheck.minY + 1.0E-4);
        int maxY = (int) Math.floor(lightCheck.maxY - 1.0E-4);
        int minZ = (int) Math.floor(lightCheck.minZ + 1.0E-4);
        int maxZ = (int) Math.floor(lightCheck.maxZ - 1.0E-4);

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (world.getBrightness(LightLayer.BLOCK, new BlockPos(x, y, z)) > 0) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Keeps the entire mob collision box inside the selected room's own width, height and length. */
    private static boolean moveMobToSafeRoomPosition(ServerLevel world, RoomPlacement room, Mob mob) {
        BlockPos origin = room.origin();
        int floorY = origin.getY();
        double roomMinX = origin.getX() + 1.0;
        double roomMaxX = origin.getX() + room.width() - 1.0;
        double roomMinZ = origin.getZ() + 1.0;
        double roomMaxZ = origin.getZ() + room.length() - 1.0;
        double roomFloorY = floorY + 1.0;
        double roomCeilingY = origin.getY() + room.height() - 1.0;

        for (int attempt = 0; attempt < 320; attempt++) {
            int dx = 1 + RANDOM.nextInt(Math.max(1, room.width() - 2));
            int dz = 1 + RANDOM.nextInt(Math.max(1, room.length() - 2));
            BlockPos feet = origin.offset(dx, 1, dz);
            if (!world.getBlockState(feet.below()).isSolid()
                    || !world.getBlockState(feet).getCollisionShape(world, feet).isEmpty()
                    || !world.getBlockState(feet).getFluidState().isEmpty()) continue;

            mob.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5,
                    RANDOM.nextFloat() * 360.0F, 0.0F);
            AABB box = mob.getBoundingBox();
            if (box.minX < roomMinX || box.maxX > roomMaxX
                    || box.minZ < roomMinZ || box.maxZ > roomMaxZ
                    || box.minY < roomFloorY || box.maxY > roomCeilingY) continue;

            boolean clear = true;
            int minY = (int) Math.floor(box.minY + 1.0E-4);
            int maxY = (int) Math.floor(box.maxY - 1.0E-4);
            for (int y = minY; y <= maxY && clear; y++) {
                for (int x = (int) Math.floor(box.minX + 1.0E-4);
                     x <= (int) Math.floor(box.maxX - 1.0E-4) && clear; x++) {
                    for (int z = (int) Math.floor(box.minZ + 1.0E-4);
                         z <= (int) Math.floor(box.maxZ - 1.0E-4); z++) {
                        BlockPos pos = new BlockPos(x, y, z);
                        if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()
                                || !world.getBlockState(pos).getFluidState().isEmpty()) {
                            clear = false;
                            break;
                        }
                    }
                }
            }
            if (!clear || !world.noCollision(mob) || !isDarkEnoughToSpawn(world, box)) continue;

            boolean supported = true;
            int minX = (int) Math.floor(box.minX + 1.0E-4);
            int maxX = (int) Math.floor(box.maxX - 1.0E-4);
            int minZ = (int) Math.floor(box.minZ + 1.0E-4);
            int maxZ = (int) Math.floor(box.maxZ - 1.0E-4);
            for (int x = minX; x <= maxX && supported; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!world.getBlockState(new BlockPos(x, floorY, z)).isSolid()) {
                        supported = false;
                        break;
                    }
                }
            }
            if (supported) return true;
        }
        return false;
    }

    /**
     * Removes every built-in and registered custom Mines room template once.
     * Gate templates use a separate pool and are intentionally preserved.
     */
    private static void clearMineRoomTemplatesIfNeeded(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_rooms_cleared.version");
        try {
            if (Files.exists(versionFile) && Files.readString(versionFile).trim().equals("1")) return;
        } catch (Exception exception) {
            MiModMod.LOGGER.warn("[mi_mod] could not read room reset version; clearing Mine templates again", exception);
        }

        List<RoomBounds> boundsToClear = new ArrayList<>();
        for (Room builtin : Room.values()) {
            boundsToClear.add(new RoomBounds(builtin.min, builtin.max));
        }

        List<GeneralConfig.DungeonRoomPoolEntry> registered =
                ConfigManager.getMineDungeonRoomTemplatesForReset();
        for (GeneralConfig.DungeonRoomPoolEntry entry : registered) {
            boundsToClear.add(new RoomBounds(
                    new BlockPos(entry.minX, entry.minY, entry.minZ),
                    new BlockPos(entry.maxX, entry.maxY, entry.maxZ)));
        }

        Set<String> seenBounds = new HashSet<>();
        int cleared = 0;
        for (RoomBounds bounds : boundsToClear) {
            if (!isSafeRoomTemplateBounds(bounds)) {
                MiModMod.LOGGER.warn("[mi_mod] skipped unsafe room-template bounds during reset: {} to {}",
                        bounds.min(), bounds.max());
                continue;
            }
            String key = bounds.min().toShortString() + "|" + bounds.max().toShortString();
            if (!seenBounds.add(key)) continue;
            clearMirrorRoomTemplate(world, bounds);
            cleared++;
        }

        ConfigManager.clearMineDungeonRoomPools();
        try {
            Files.createDirectories(versionFile.getParent());
            Files.writeString(versionFile, "1");
        } catch (Exception exception) {
            MiModMod.LOGGER.error("[mi_mod] could not save Mine room reset version", exception);
        }
        MiModMod.LOGGER.info("[mi_mod] cleared Mine room templates: {} template regions and {} registered entries; automatic room recreation disabled",
                cleared, registered.size());
    }

    private static boolean isSafeRoomTemplateBounds(RoomBounds bounds) {
        int width = bounds.max().getX() - bounds.min().getX() + 1;
        int height = bounds.max().getY() - bounds.min().getY() + 1;
        int length = bounds.max().getZ() - bounds.min().getZ() + 1;
        return width >= 11 && width <= 31 && height >= 7 && height <= 32
                && length >= 11 && length <= 31;
    }

    private static void clearMirrorRoomTemplate(ServerLevel world, RoomBounds bounds) {
        BlockPos min = bounds.min();
        BlockPos max = bounds.max();
        AABB entityBounds = new AABB(
                min.getX() - 2, min.getY() - 2, min.getZ() - 2,
                max.getX() + 3, max.getY() + 6, max.getZ() + 3);
        for (ArmorStand stand : world.getEntitiesOfClass(ArmorStand.class, entityBounds)) {
            stand.discard();
        }

        // Remove the room volume, including its Mx/Mn corner markers.
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }

        // The original built-in blueprints used a yellow-glass outline one block outside the volume.
        int y = min.getY();
        for (int x = min.getX() - 1; x <= max.getX() + 1; x++) {
            for (int z : new int[]{min.getZ() - 1, max.getZ() + 1}) {
                BlockPos outline = new BlockPos(x, y, z);
                if (world.getBlockState(outline).is(Blocks.YELLOW_STAINED_GLASS))
                    world.setBlock(outline, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        for (int z = min.getZ(); z <= max.getZ(); z++) {
            for (int x : new int[]{min.getX() - 1, max.getX() + 1}) {
                BlockPos outline = new BlockPos(x, y, z);
                if (world.getBlockState(outline).is(Blocks.YELLOW_STAINED_GLASS))
                    world.setBlock(outline, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    /** Four intentionally distinct ore-room variants: 17 wide × 26 long × 11 high. */
    private record MineOreRoomVariant(String id, String displayName, BlockPos min, BlockPos max,
                                      Map<RoomSide, Integer> doorwayOffsets,
                                      double weight, boolean hiddenBarrels) {
        int width() { return max.getX() - min.getX() + 1; }
        int height() { return max.getY() - min.getY() + 1; }
        int length() { return max.getZ() - min.getZ() + 1; }
    }

    private static List<MineOreRoomVariant> mineOreRoomVariantsAt(int rowZ) {
        Map<RoomSide, Integer> four = Map.of(
                RoomSide.NORTH, 0, RoomSide.EAST, 0,
                RoomSide.SOUTH, 0, RoomSide.WEST, 0);
        Map<RoomSide, Integer> threeT = Map.of(
                RoomSide.NORTH, 0, RoomSide.EAST, -8, RoomSide.WEST, -8);
        Map<RoomSide, Integer> twoEnds = Map.of(RoomSide.NORTH, 0, RoomSide.SOUTH, 0);
        Map<RoomSide, Integer> oneEnd = Map.of(RoomSide.NORTH, 0);
        return List.of(
                new MineOreRoomVariant("minerales_4", "Sala de minerales · 4 entradas",
                        new BlockPos(0, 64, rowZ), new BlockPos(16, 74, rowZ + 25), four, 1.0, false),
                new MineOreRoomVariant("minerales_3", "Sala de minerales · 3 entradas en T",
                        new BlockPos(23, 64, rowZ), new BlockPos(39, 74, rowZ + 25), threeT, 2.0, false),
                new MineOreRoomVariant("minerales_2", "Sala de minerales · 2 entradas",
                        new BlockPos(46, 64, rowZ), new BlockPos(62, 74, rowZ + 25), twoEnds, 3.0, false),
                new MineOreRoomVariant("minerales_1", "Sala de minerales · 1 entrada y 3 barriles ocultos",
                        new BlockPos(69, 64, rowZ), new BlockPos(85, 74, rowZ + 25), oneEnd, 4.0, true)
        );
    }

    private static void buildMineOreVariantTemplatesIfNeeded(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_ore_variants.version");
        boolean installed = false;
        int savedRowZ = 48;
        try {
            if (Files.exists(versionFile)) {
                String marker = Files.readString(versionFile).trim();
                installed = marker.equals("1") || marker.startsWith("1:");
                if (marker.startsWith("1:")) savedRowZ = Integer.parseInt(marker.substring(2));
            }
        } catch (Exception exception) {
            MiModMod.LOGGER.warn("[mi_mod] could not read ore variant template version", exception);
        }

        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        // Keep the templates on the same row if a previous world had to use a later free area.
        GeneralConfig.DungeonRoomPoolEntry savedFirstRoom = pool.stream()
                .filter(entry -> entry != null && "minerales_4".equalsIgnoreCase(entry.id))
                .findFirst().orElse(null);
        if (savedFirstRoom != null) savedRowZ = savedFirstRoom.minZ;

        List<MineOreRoomVariant> variants = mineOreRoomVariantsAt(savedRowZ);
        if (!installed) {
            int freeRow = -1;
            for (int candidateZ = 48; candidateZ <= 448; candidateZ += 34) {
                List<MineOreRoomVariant> candidate = mineOreRoomVariantsAt(candidateZ);
                if (candidate.stream().allMatch(variant -> isMineOreRoomRegionAir(world, variant))) {
                    variants = candidate;
                    freeRow = candidateZ;
                    break;
                }
            }
            if (freeRow < 0) {
                MiModMod.LOGGER.error("[mi_mod] no free area found in Mirror for the four new ore room templates");
                return;
            }
            for (MineOreRoomVariant variant : variants) buildMineOreRoomTemplate(world, variant);
        }
        for (MineOreRoomVariant variant : variants) {
            GeneralConfig.DungeonRoomPoolEntry entry = pool.stream()
                    .filter(candidate -> candidate != null && variant.id().equalsIgnoreCase(candidate.id))
                    .findFirst().orElse(null);
            if (entry == null) {
                entry = new GeneralConfig.DungeonRoomPoolEntry(
                        variant.id(), variant.displayName(), "ore",
                        variant.min().getX(), variant.min().getY(), variant.min().getZ(),
                        variant.max().getX(), variant.max().getY(), variant.max().getZ(),
                        variant.weight());
                pool.add(entry);
            }
        }
        ConfigManager.saveGeneral();

        int verified = 0;
        for (MineOreRoomVariant variant : variants) {
            GeneralConfig.DungeonRoomPoolEntry entry = pool.stream()
                    .filter(candidate -> candidate != null && variant.id().equalsIgnoreCase(candidate.id))
                    .findFirst().orElse(null);
            if (entry == null) continue;
            int detected = detectTemplateInfo(world, entry).openings().size();
            if (detected == variant.doorwayOffsets().size()) verified++;
            else MiModMod.LOGGER.error("[mi_mod] ore template {} expected {} doorways but detected {}",
                    variant.id(), variant.doorwayOffsets().size(), detected);
        }

        if (!installed) {
            try {
                Files.createDirectories(versionFile.getParent());
                Files.writeString(versionFile, "1:" + variants.get(0).min().getZ());
            } catch (Exception exception) {
                MiModMod.LOGGER.error("[mi_mod] could not save ore variant template version", exception);
            }
        }
        MiModMod.LOGGER.info("[mi_mod] registered {} Mine ore room variants with doorway counts 4/3/2/1", verified);
    }

    private static boolean isMineOreRoomRegionAir(ServerLevel world, MineOreRoomVariant variant) {
        for (BlockPos pos : BlockPos.betweenClosed(variant.min(), variant.max()))
            if (!world.getBlockState(pos).isAir()) return false;
        return true;
    }

    private static void buildMineOreRoomTemplate(ServerLevel world, MineOreRoomVariant variant) {
        BlockPos min = variant.min();
        int width = variant.width(), length = variant.length(), height = variant.height();

        for (int dx = 0; dx < width; dx++) for (int dz = 0; dz < length; dz++) {
            world.setBlock(min.offset(dx, 0, dz), mineFloorState(dx, dz), 3);
            world.setBlock(min.offset(dx, height - 1, dz), mineWallState(dx, height - 1, dz), 3);
            for (int dy = 1; dy < height - 1; dy++)
                if (dx <= 1 || dx >= width - 2 || dz <= 1 || dz >= length - 2)
                    world.setBlock(min.offset(dx, dy, dz), mineWallState(dx, dy, dz), 3);
        }

        // Repeating spruce frames, braces and lanterns run along the long axis.
        for (int supportZ : new int[]{3, 9, 16, 22}) {
            for (int postX : new int[]{3, width - 4})
                for (int dy = 1; dy <= 8; dy++)
                    world.setBlock(min.offset(postX, dy, supportZ), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
            BlockState beam = Blocks.SPRUCE_LOG.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X);
            for (int dx = 3; dx <= width - 4; dx++) world.setBlock(min.offset(dx, 8, supportZ), beam, 3);
            world.setBlock(min.offset(width / 2, 7, supportZ), Blocks.CHAIN.defaultBlockState(), 3);
            world.setBlock(min.offset(width / 2, 6, supportZ), Blocks.LANTERN.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), 3);
        }

        // Abundant Mena X Tier I seams along the perimeter walls.
        for (RoomSide side : RoomSide.values()) {
            int sideLength = (side == RoomSide.NORTH || side == RoomSide.SOUTH) ? width : length;
            int[] seamCentres = sideLength == width
                    ? new int[]{3, 6, 10, 13}
                    : new int[]{3, 7, 11, 16, 20, 23};
            for (int centre : seamCentres) for (int alongDelta = -1; alongDelta <= 1; alongDelta++) {
                int along = centre + alongDelta;
                for (int dy : new int[]{1, 2, 3}) {
                    if (isOrePositionInsideDoorway(variant, side, along, dy)) continue;
                    BlockPos orePos = switch (side) {
                        case NORTH -> min.offset(along, dy, 2);
                        case SOUTH -> min.offset(along, dy, length - 3);
                        case WEST -> min.offset(2, dy, along);
                        case EAST -> min.offset(width - 3, dy, along);
                    };
                    if (Math.floorMod(along * 17 + dy * 11 + side.ordinal() * 5, 5) != 0)
                        world.setBlock(orePos, MiModMod.MINE_ORE_MARKER.defaultBlockState(), 3);
                }
            }
        }

        // Three independent caches are embedded behind Tier I ore blocks; mining the ore exposes the barrel.
        if (variant.hiddenBarrels()) {
            placeBuriedOreBarrel(world, min.offset(1, 1, 7), min.offset(2, 1, 7), Direction.EAST);
            placeBuriedOreBarrel(world, min.offset(width - 2, 1, 18),
                    min.offset(width - 3, 1, 18), Direction.WEST);
            placeBuriedOreBarrel(world, min.offset(11, 1, length - 2),
                    min.offset(11, 1, length - 3), Direction.NORTH);
        }

        // Exact 3×4 entrances. The T-room's side doors are offset towards the north entrance.
        for (Map.Entry<RoomSide, Integer> opening : variant.doorwayOffsets().entrySet()) {
            RoomSide side = opening.getKey();
            int offset = opening.getValue();
            int alongCentre = (side == RoomSide.NORTH || side == RoomSide.SOUTH)
                    ? min.getX() + width / 2 + offset : min.getZ() + length / 2 + offset;
            for (int jambOffset : new int[]{-2, 2}) for (int dy = 1; dy <= 4; dy++) {
                BlockPos jamb = switch (side) {
                    case NORTH -> new BlockPos(alongCentre + jambOffset, min.getY() + dy, min.getZ());
                    case SOUTH -> new BlockPos(alongCentre + jambOffset, min.getY() + dy, variant.max().getZ());
                    case WEST -> new BlockPos(min.getX(), min.getY() + dy, alongCentre + jambOffset);
                    case EAST -> new BlockPos(variant.max().getX(), min.getY() + dy, alongCentre + jambOffset);
                };
                world.setBlock(jamb, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
            }
            for (int lintelOffset = -2; lintelOffset <= 2; lintelOffset++) {
                BlockPos lintel = switch (side) {
                    case NORTH -> new BlockPos(alongCentre + lintelOffset, min.getY() + 5, min.getZ());
                    case SOUTH -> new BlockPos(alongCentre + lintelOffset, min.getY() + 5, variant.max().getZ());
                    case WEST -> new BlockPos(min.getX(), min.getY() + 5, alongCentre + lintelOffset);
                    case EAST -> new BlockPos(variant.max().getX(), min.getY() + 5, alongCentre + lintelOffset);
                };
                world.setBlock(lintel, Blocks.SPRUCE_LOG.defaultBlockState(), 3);
            }
            clearOreRoomDoorOpening(world, variant, side, offset);
        }

        for (int dx : new int[]{2, width - 3}) for (int dz : new int[]{2, length - 3}) {
            world.setBlock(min.offset(dx, 7, dz), Blocks.COBWEB.defaultBlockState(), 3);
            if ((dx + dz) % 2 == 0)
                world.setBlock(min.offset(dx, 1, dz), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 3);
        }

        markOreRoomTemplateBounds(world, variant);
        ArmorStand label = new ArmorStand(EntityType.ARMOR_STAND, world);
        label.setPos((min.getX() + variant.max().getX()) / 2.0 + 0.5,
                min.getY() + 9.0, (min.getZ() + variant.max().getZ()) / 2.0 + 0.5);
        label.setInvisible(true);
        label.setNoGravity(true);
        label.setCustomNameVisible(true);
        label.setCustomName(Component.literal(variant.displayName() + " · PLANTILLA EDITABLE")
                .withStyle(ChatFormatting.GOLD));
        world.addFreshEntity(label);
    }

    private static BlockState mineFloorState(int x, int z) {
        int pattern = Math.floorMod(x * 13 + z * 7, 17);
        if (pattern == 0 || pattern == 1) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        if (pattern <= 6) return Blocks.COBBLESTONE.defaultBlockState();
        if (pattern == 7) return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        return Blocks.STONE.defaultBlockState();
    }

    private static BlockState mineWallState(int x, int y, int z) {
        int pattern = Math.floorMod(x * 19 + y * 7 + z * 11, 13);
        if (pattern == 0 || pattern == 1) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        if (pattern <= 5) return Blocks.COBBLESTONE.defaultBlockState();
        if (pattern == 6) return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        return Blocks.STONE.defaultBlockState();
    }

    private static boolean isOrePositionInsideDoorway(MineOreRoomVariant variant,
                                                       RoomSide side, int along, int yOffset) {
        Integer doorwayOffset = variant.doorwayOffsets().get(side);
        if (doorwayOffset == null || yOffset < 1 || yOffset > 4) return false;
        int centre = (side == RoomSide.NORTH || side == RoomSide.SOUTH)
                ? variant.width() / 2 : variant.length() / 2;
        return Math.abs((along - centre) - doorwayOffset) <= 1;
    }

    private static void clearOreRoomDoorOpening(ServerLevel world, MineOreRoomVariant variant,
                                                RoomSide side, int doorwayOffset) {
        BlockPos min = variant.min();
        int width = variant.width(), length = variant.length();
        int centre = (side == RoomSide.NORTH || side == RoomSide.SOUTH)
                ? min.getX() + width / 2 : min.getZ() + length / 2;
        for (int alongOffset = -1; alongOffset <= 1; alongOffset++) for (int dy = 1; dy <= 4; dy++) {
            int along = centre + doorwayOffset + alongOffset;
            for (int depth = 0; depth <= 1; depth++) {
                BlockPos pos = switch (side) {
                    case NORTH -> min.offset(along - min.getX(), dy, depth);
                    case SOUTH -> min.offset(along - min.getX(), dy, length - 1 - depth);
                    case WEST -> min.offset(depth, dy, along - min.getZ());
                    case EAST -> min.offset(width - 1 - depth, dy, along - min.getZ());
                };
                world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    private static void placeBuriedOreBarrel(ServerLevel world, BlockPos barrelPos,
                                             BlockPos coveringOrePos, Direction facing) {
        world.setBlock(barrelPos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, facing), 3);
        world.setBlock(coveringOrePos, MiModMod.MINE_ORE_MARKER.defaultBlockState(), 3);
    }

    private static void markOreRoomTemplateBounds(ServerLevel world, MineOreRoomVariant variant) {
        BlockPos min = variant.min(), max = variant.max();
        for (int x = min.getX() - 1; x <= max.getX() + 1; x++) {
            world.setBlock(new BlockPos(x, min.getY(), min.getZ() - 1), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x, min.getY(), max.getZ() + 1), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
        }
        for (int z = min.getZ(); z <= max.getZ(); z++) {
            world.setBlock(new BlockPos(min.getX() - 1, min.getY(), z), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
            world.setBlock(new BlockPos(max.getX() + 1, min.getY(), z), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
        }
        world.setBlock(min, MiModMod.MX_MARKER.defaultBlockState(), 3);
        world.setBlock(max, MiModMod.MN_MARKER.defaultBlockState(), 3);
    }

    /** Version of the starter blueprints written into the mirror dimension. */
    private static final int MIRROR_TEMPLATE_VERSION = 1;

    private static void buildMirrorTemplatesIfMissing(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_templates.version");
        int installedVersion = 0;
        try {
            if (Files.exists(versionFile)) {
                installedVersion = Integer.parseInt(Files.readString(versionFile).trim());
            }
        } catch (Exception exception) {
            MiModMod.LOGGER.warn("[mi_mod] could not read mirror template version; refreshing starter rooms", exception);
        }

        // First installation of these blueprints refreshes the old skeletal prototypes once.
        // After the version marker is saved, future server starts leave all player edits untouched.
        if (installedVersion < MIRROR_TEMPLATE_VERSION) {
            MiModMod.LOGGER.info("[mi_mod] generating first editable Mine mirror rooms");
            for (Room room : Room.values()) buildRoom(world, room);
            try {
                Files.createDirectories(versionFile.getParent());
                Files.writeString(versionFile, Integer.toString(MIRROR_TEMPLATE_VERSION));
            } catch (Exception exception) {
                MiModMod.LOGGER.error("[mi_mod] could not persist mirror template version; rooms may be regenerated next start", exception);
            }
        }
    }

    private static boolean isMinMarker(BlockState state) {
        return state.is(MiModMod.MX_MARKER) || state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.GOLD_BLOCK);
    }

    private static boolean isMaxMarker(BlockState state) {
        return state.is(MiModMod.MN_MARKER) || state.is(Blocks.REDSTONE_BLOCK) || state.is(Blocks.DIAMOND_BLOCK);
    }

    private static boolean isLegacyMarker(BlockState state) {
        return state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.GOLD_BLOCK)
                || state.is(Blocks.REDSTONE_BLOCK) || state.is(Blocks.DIAMOND_BLOCK);
    }

    private static long markerDistanceSquared(BlockPos first, BlockPos second) {
        long dx = (long) first.getX() - second.getX();
        long dy = (long) first.getY() - second.getY();
        long dz = (long) first.getZ() - second.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private static void upgradeLiquidMirrorTemplatesIfNeeded(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_liquid_bases.version");
        int installedVersion = 0;
        try {
            if (Files.exists(versionFile)) installedVersion = Integer.parseInt(Files.readString(versionFile).trim());
        } catch (Exception exception) {
            MiModMod.LOGGER.warn("[mi_mod] could not read liquid template version; refreshing only liquid rooms", exception);
        }
        if (installedVersion >= 1) return;

        // Upgrade only original built-in marker bounds. If the owner already resized one of
        // these named templates, preserve their custom dimensions and blocks.
        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        for (Room builtin : List.of(Room.PARKOUR, Room.FLOODED)) {
            int oldMinY = builtin.min.getY() + 1;
            BlockPos oldMin = new BlockPos(builtin.min.getX(), oldMinY, builtin.min.getZ());
            BlockPos oldMax = builtin.max;
            boolean originalMarkers = isMinMarker(world.getBlockState(oldMin))
                    && isMaxMarker(world.getBlockState(oldMax));
            GeneralConfig.DungeonRoomPoolEntry entry = pool.stream()
                    .filter(candidate -> candidate != null && builtin.id.equalsIgnoreCase(candidate.id))
                    .findFirst().orElse(null);
            boolean originalConfig = entry == null
                    || (entry.minX == builtin.min.getX()
                    && (entry.minY == oldMinY || entry.minY == builtin.min.getY())
                    && entry.minZ == builtin.min.getZ() && entry.maxX == builtin.max.getX()
                    && entry.maxY == builtin.max.getY() && entry.maxZ == builtin.max.getZ());
            if (!originalMarkers || !originalConfig) {
                MiModMod.LOGGER.info("[mi_mod] preserving customized {} liquid template", builtin.id);
                continue;
            }
            clearTemplateOutlineRow(world, builtin, oldMinY);
            buildRoom(world, builtin);
            if (entry != null) {
                entry.minX = builtin.min.getX(); entry.minY = builtin.min.getY(); entry.minZ = builtin.min.getZ();
                entry.maxX = builtin.max.getX(); entry.maxY = builtin.max.getY(); entry.maxZ = builtin.max.getZ();
            }
        }
        ConfigManager.saveGeneral();
        try {
            Files.createDirectories(versionFile.getParent());
            Files.writeString(versionFile, "1");
        } catch (Exception exception) {
            MiModMod.LOGGER.error("[mi_mod] could not save liquid template version", exception);
        }
        MiModMod.LOGGER.info("[mi_mod] upgraded only the built-in lava and water room bases");
    }

    private static void clearTemplateOutlineRow(ServerLevel world, Room room, int oldY) {
        int minX = room.min.getX(), maxX = room.max.getX();
        int minZ = room.min.getZ(), maxZ = room.max.getZ();
        for (int x = minX - 1; x <= maxX + 1; x++) {
            for (int z : new int[]{minZ - 1, maxZ + 1}) {
                BlockPos pos = new BlockPos(x, oldY, z);
                if (world.getBlockState(pos).is(Blocks.YELLOW_STAINED_GLASS))
                    world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        for (int z = minZ; z <= maxZ; z++) {
            for (int x : new int[]{minX - 1, maxX + 1}) {
                BlockPos pos = new BlockPos(x, oldY, z);
                if (world.getBlockState(pos).is(Blocks.YELLOW_STAINED_GLASS))
                    world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    private static void buildAdditionalMirrorTemplatesIfMissing(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_branch_templates.version");
        if (Files.exists(versionFile)) return;
        for (Room room : List.of(Room.BRANCH3, Room.BEND2, Room.DEAD_END1)) {
            boolean hasMarkers = (world.getBlockState(room.min).is(MiModMod.MX_MARKER)
                    || world.getBlockState(room.min).is(Blocks.EMERALD_BLOCK)
                    || world.getBlockState(room.min).is(Blocks.GOLD_BLOCK))
                    && (world.getBlockState(room.max).is(MiModMod.MN_MARKER)
                    || world.getBlockState(room.max).is(Blocks.REDSTONE_BLOCK)
                    || world.getBlockState(room.max).is(Blocks.DIAMOND_BLOCK));
            if (!hasMarkers) buildRoom(world, room);
        }
        try {
            Files.createDirectories(versionFile.getParent());
            Files.writeString(versionFile, "1");
        } catch (Exception exception) {
            MiModMod.LOGGER.error("[mi_mod] could not save additional Mirror template version", exception);
        }
    }

    /** Adds the new industrial/mining templates to existing worlds without touching edited old rooms. */
    private static void buildIndustrialMirrorTemplatesIfMissing(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_industrial_templates.version");
        if (Files.exists(versionFile)) return;
        for (Room room : List.of(Room.STOCKPILE, Room.SHAFT, Room.RAIL_TUNNEL,
                Room.CAVERN, Room.SMELTERY, Room.FLOODED)) {
            boolean hasMarkers = world.getBlockState(room.min).is(MiModMod.MX_MARKER)
                    && world.getBlockState(room.max).is(MiModMod.MN_MARKER);
            if (!hasMarkers) buildRoom(world, room);
        }
        try {
            Files.createDirectories(versionFile.getParent());
            Files.writeString(versionFile, "1");
        } catch (Exception exception) {
            MiModMod.LOGGER.error("[mi_mod] could not save industrial Mirror template version", exception);
        }
    }

    /**
     * Rebuilds the built-in parkour template once when its original bounds are still in use.
     * Player-resized/custom parkour templates are preserved.
     */
    private static void upgradeParkourMirrorTemplateIfNeeded(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_parkour_vertical.version");
        int installedVersion = 0;
        try {
            if (Files.exists(versionFile)) installedVersion = Integer.parseInt(Files.readString(versionFile).trim());
        } catch (Exception exception) {
            MiModMod.LOGGER.warn("[mi_mod] could not read parkour template version", exception);
        }
        if (installedVersion >= 1) return;

        BlockPos oldMin = new BlockPos(64, 63, 0);
        BlockPos oldMax = new BlockPos(78, 70, 14);
        Room parkour = Room.PARKOUR;
        GeneralConfig.DungeonRoomPoolEntry entry = getDungeonRoomPool().stream()
                .filter(candidate -> candidate != null && candidate.id.equalsIgnoreCase("parkour"))
                .findFirst().orElse(null);
        boolean defaultBounds = entry == null
                || ((entry.minX == oldMin.getX() && (entry.minY == oldMin.getY() || entry.minY == oldMin.getY() + 1)
                        && entry.minZ == oldMin.getZ() && entry.maxX == oldMax.getX()
                        && entry.maxY == oldMax.getY() && entry.maxZ == oldMax.getZ())
                    || (entry.minX == parkour.min.getX() && entry.minY == parkour.min.getY()
                        && entry.minZ == parkour.min.getZ() && entry.maxX == parkour.max.getX()
                        && entry.maxY == parkour.max.getY() && entry.maxZ == parkour.max.getZ()));
        boolean legacyMin = isMinMarker(world.getBlockState(oldMin))
                || isMinMarker(world.getBlockState(oldMin.above()));
        boolean legacyMarkers = legacyMin && isMaxMarker(world.getBlockState(oldMax));
        boolean currentMarkers = isMinMarker(world.getBlockState(parkour.min))
                && isMaxMarker(world.getBlockState(parkour.max));

        if (defaultBounds && legacyMarkers) {
            MiModMod.LOGGER.info("[mi_mod] upgrading the original Parkour room to a larger two-level shaft");
            buildRoom(world, parkour);
            if (entry != null) updateRoomBounds(entry, new RoomBounds(parkour.min, parkour.max));
            ConfigManager.saveGeneral();
        } else if (defaultBounds && currentMarkers) {
            if (entry != null) updateRoomBounds(entry, new RoomBounds(parkour.min, parkour.max));
            ConfigManager.saveGeneral();
        } else {
            MiModMod.LOGGER.info("[mi_mod] preserving customized Parkour template bounds");
        }

        try {
            Files.createDirectories(versionFile.getParent());
            Files.writeString(versionFile, "1");
        } catch (Exception exception) {
            MiModMod.LOGGER.error("[mi_mod] could not save vertical parkour template version", exception);
        }
    }


    /**
     * Rebuilds the built-in Mines rooms with the full mineshaft architecture.
     * Only canonical built-in bounds are regenerated; player-resized room templates are kept.
     */
    private static void rebuildMineshaftMirrorTemplatesIfNeeded(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_full_mineshaft_redesign.version");
        try {
            if (Files.exists(versionFile) && Files.readString(versionFile).trim().equals("1")) return;
        } catch (Exception exception) {
            MiModMod.LOGGER.warn("[mi_mod] could not read full mineshaft redesign version", exception);
        }

        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        int rebuilt = 0;
        int preserved = 0;
        for (Room builtin : Room.values()) {
            GeneralConfig.DungeonRoomPoolEntry entry = pool.stream()
                    .filter(candidate -> candidate != null && builtin.id.equalsIgnoreCase(candidate.id))
                    .findFirst().orElse(null);
            if (entry == null) continue;

            boolean canonicalBounds = entry.minX == builtin.min.getX()
                    && (entry.minY == builtin.min.getY() || entry.minY == builtin.min.getY() + 1)
                    && entry.minZ == builtin.min.getZ()
                    && entry.maxX == builtin.max.getX()
                    && entry.maxY == builtin.max.getY()
                    && entry.maxZ == builtin.max.getZ();
            if (!canonicalBounds) {
                preserved++;
                MiModMod.LOGGER.info("[mi_mod] preserving customized {} room bounds during mineshaft redesign", builtin.id);
                continue;
            }

            updateRoomBounds(entry, new RoomBounds(builtin.min, builtin.max));
            buildRoom(world, builtin);
            rebuilt++;
        }

        ConfigManager.saveGeneral();
        try {
            Files.createDirectories(versionFile.getParent());
            Files.writeString(versionFile, "1");
        } catch (Exception exception) {
            MiModMod.LOGGER.error("[mi_mod] could not save full mineshaft redesign version", exception);
        }
        MiModMod.LOGGER.info("[mi_mod] rebuilt {} built-in Mines rooms with the mineshaft theme; preserved {} customized templates",
                rebuilt, preserved);
    }

    /**
     * Adds a complete editable mine entrance portal to the Mirror and registers it as
     * the default template for whatever percentage of the gate pool is still unassigned.
     */
    private static void buildDefaultMineshaftGateTemplateIfNeeded(ServerLevel world) {
        final String templateId = "portal_minas";
        final String triggerId = "mi_mod:dungeon_gate";
        List<GeneralConfig.DungeonGatePoolEntry> pool = getDungeonGatePool();
        GeneralConfig.DungeonGatePoolEntry existing = pool.stream()
                .filter(entry -> entry != null && templateId.equalsIgnoreCase(entry.id))
                .findFirst().orElse(null);
        if (existing != null) return;

        final int y = 64;
        final int z = 0;
        int x = 520;
        BlockPos min = new BlockPos(x, y, z);
        BlockPos max = new BlockPos(x + 8, y + 8, z + 8);
        boolean alreadyBuilt = world.getBlockState(min).is(MiModMod.MX_MARKER)
                && world.getBlockState(max).is(MiModMod.MN_MARKER)
                && gateContainsTrigger(world, new GateBounds(min, max), triggerId);

        if (!alreadyBuilt) {
            boolean foundSpace = false;
            for (int candidateX = 520; candidateX <= 760; candidateX += 12) {
                BlockPos candidateMin = new BlockPos(candidateX, y, z);
                BlockPos candidateMax = candidateMin.offset(8, 8, 8);
                boolean empty = true;
                for (BlockPos pos : BlockPos.betweenClosed(candidateMin, candidateMax)) {
                    if (!world.getBlockState(pos).isAir()) {
                        empty = false;
                        break;
                    }
                }
                if (empty) {
                    x = candidateX;
                    min = candidateMin;
                    max = candidateMax;
                    foundSpace = true;
                    break;
                }
            }
            if (!foundSpace) {
                MiModMod.LOGGER.error("[mi_mod] no free area found in Mirror for the default Mines gate template");
                return;
            }

            // Rough deepslate foundation and a short rail approach.
            for (int dx = 0; dx <= 8; dx++) for (int dz = 0; dz <= 8; dz++) {
                Block floor = dx == 0 || dx == 8 || dz == 0 || dz == 8
                        ? Blocks.POLISHED_DEEPSLATE : Blocks.COBBLED_DEEPSLATE;
                world.setBlock(min.offset(dx, 0, dz), floor.defaultBlockState(), 3);
            }
            for (int dz = 1; dz <= 4; dz++)
                world.setBlock(min.offset(4, 1, dz), Blocks.RAIL.defaultBlockState(), 3);

            // The rear wall and side buttresses make the portal look embedded in an old mine.
            for (int dy = 1; dy <= 7; dy++) {
                for (int dx = 0; dx <= 8; dx++) {
                    world.setBlock(min.offset(dx, dy, 8), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
                }
                for (int dz = 4; dz <= 8; dz++) {
                    world.setBlock(min.offset(0, dy, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                    world.setBlock(min.offset(8, dy, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                }
            }

            // Thick timber portal arch; the 3x4 luminous surface is the actual trigger.
            for (int dy = 1; dy <= 6; dy++) {
                world.setBlock(min.offset(2, dy, 5), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
                world.setBlock(min.offset(6, dy, 5), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
            }
            for (int dx = 2; dx <= 6; dx++) {
                world.setBlock(min.offset(dx, 1, 5), MiModMod.DUNGEON_FRAME_ANDESITE.defaultBlockState(), 3);
                world.setBlock(min.offset(dx, 7, 5), MiModMod.DUNGEON_FRAME_CAP.defaultBlockState(), 3);
            }
            for (int dy = 2; dy <= 5; dy++)
                for (int dx = 3; dx <= 5; dx++)
                    world.setBlock(min.offset(dx, dy, 5), MiModMod.DUNGEON_GATE.defaultBlockState(), 3);

            // Copper rivets, chains and warm hanging lanterns finish the mine entrance.
            for (int dy : new int[]{1, 6}) {
                world.setBlock(min.offset(2, dy, 5), MiModMod.DUNGEON_FRAME_COPPER.defaultBlockState(), 3);
                world.setBlock(min.offset(6, dy, 5), MiModMod.DUNGEON_FRAME_COPPER.defaultBlockState(), 3);
            }
            for (int dx : new int[]{1, 7}) {
                for (int dy = 5; dy <= 7; dy++)
                    world.setBlock(min.offset(dx, dy, 3), Blocks.CHAIN.defaultBlockState(), 3);
                world.setBlock(min.offset(dx, 4, 3), Blocks.LANTERN.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), 3);
            }
            for (int dx : new int[]{1, 7}) {
                world.setBlock(min.offset(dx, 1, 5), Blocks.COPPER_BLOCK.defaultBlockState(), 3);
                world.setBlock(min.offset(dx, 2, 5), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
            }

            world.setBlock(min, MiModMod.MX_MARKER.defaultBlockState(), 3);
            world.setBlock(max, MiModMod.MN_MARKER.defaultBlockState(), 3);

            ArmorStand label = new ArmorStand(EntityType.ARMOR_STAND, world);
            label.setPos(x + 4.5, y + 9.0, z + 4.5);
            label.setInvisible(true);
            label.setNoGravity(true);
            label.setCustomNameVisible(true);
            label.setCustomName(Component.literal("Portal de las Minas · PLANTILLA EDITABLE")
                    .withStyle(ChatFormatting.GOLD));
            world.addFreshEntity(label);
        }

        double assignedChance = pool.stream().filter(entry -> entry != null)
                .mapToDouble(entry -> Math.max(0.0, entry.chancePercent)).sum();
        double remainingChance = Math.max(0.0, 100.0 - assignedChance);
        pool.add(new GeneralConfig.DungeonGatePoolEntry(templateId, "Portal de las Minas",
                min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ(),
                remainingChance, triggerId));
        ConfigManager.saveGeneral();
        MiModMod.LOGGER.info("[mi_mod] registered Mirror portal_minas gate template with {}% probability",
                String.format(Locale.ROOT, "%.1f", remainingChance));
    }

    /**
     * Repeated timber frames, hanging lights, rubble and minecart rails give every built-in
     * Mines room the same abandoned-mineshaft identity without closing its doorways.
     */
    private static void buildMineshaftArchitecture(ServerLevel world, Room room) {
        int width = room.max.getX() - room.min.getX() + 1;
        int length = room.max.getZ() - room.min.getZ() + 1;
        int height = room.max.getY() - room.min.getY() + 1;
        int supportHeight = Math.min(5, height - 2);
        if (supportHeight < 4 || width < 9 || length < 9) return;

        BlockPos origin = room.min;
        int beamY = room.min.getY() + supportHeight;
        if (room == Room.RAIL_TUNNEL) {
            for (int along = 4; along < width - 3; along += 6) {
                boolean doorway = (room.openings.contains(RoomSide.NORTH)
                        || room.openings.contains(RoomSide.SOUTH))
                        && Math.abs(along - width / 2) <= TUNNEL_HALF_WIDTH + 1;
                for (int zOffset : new int[]{2, length - 3}) {
                    if (!doorway) {
                        for (int dy = 1; dy < supportHeight; dy++) {
                            world.setBlock(origin.offset(along, dy, zOffset),
                                    Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
                        }
                    }
                    world.setBlock(origin.offset(along, supportHeight, zOffset),
                            Blocks.SPRUCE_LOG.defaultBlockState(), 3);
                }
                for (int dz = 2; dz <= length - 3; dz++)
                    world.setBlock(origin.offset(along, supportHeight, dz),
                            Blocks.SPRUCE_WOOD.defaultBlockState(), 3);
                BlockPos lantern = origin.offset(along, supportHeight - 1, length / 2);
                if (world.getBlockState(lantern).isAir()) {
                    world.setBlock(lantern, Blocks.LANTERN.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), 3);
                }
            }
        } else {
            for (int zOffset = 3; zOffset < length - 2; zOffset += 6) {
                boolean sideDoorway = (room.openings.contains(RoomSide.EAST)
                        || room.openings.contains(RoomSide.WEST))
                        && Math.abs(zOffset - length / 2) <= TUNNEL_HALF_WIDTH + 1;
                for (int xOffset : new int[]{2, width - 3}) {
                    if (!sideDoorway) {
                        for (int dy = 1; dy < supportHeight; dy++)
                            world.setBlock(origin.offset(xOffset, dy, zOffset),
                                    Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
                    }
                    world.setBlock(origin.offset(xOffset, supportHeight, zOffset),
                            Blocks.SPRUCE_LOG.defaultBlockState(), 3);
                }
                for (int dx = 2; dx <= width - 3; dx++)
                    world.setBlock(origin.offset(dx, supportHeight, zOffset),
                            Blocks.SPRUCE_WOOD.defaultBlockState(), 3);

                BlockPos lantern = origin.offset(width / 2, supportHeight - 1, zOffset);
                if (world.getBlockState(lantern).isAir()) {
                    world.setBlock(lantern, Blocks.LANTERN.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), 3);
                }
            }
        }

        // Old track fragments are strongest in transit rooms and remain outside the doorway mouths.
        if (room == Room.CORRIDOR || room == Room.RAIL_TUNNEL) {
            if (room == Room.RAIL_TUNNEL) {
                for (int dx = 2; dx <= width - 3; dx++)
                    world.setBlock(origin.offset(dx, 1, length / 2), Blocks.RAIL.defaultBlockState(), 3);
            } else {
                for (int dx = 2; dx <= width - 3; dx++)
                    world.setBlock(origin.offset(dx, 1, length / 2), Blocks.RAIL.defaultBlockState(), 3);
            }
        } else if (room == Room.STOCKPILE) {
            for (int dx = 4; dx <= width - 5; dx++)
                world.setBlock(origin.offset(dx, 1, length / 2), Blocks.RAIL.defaultBlockState(), 3);
        }

        // Rubble and cobwebs stay at the perimeter and never overwrite ore markers or doorways.
        int[][] rubble = {{2,2},{2,length-3},{width-3,2},{width-3,length-3}};
        Block[] rubbleBlocks = {Blocks.GRAVEL, Blocks.TUFF, Blocks.COBBLED_DEEPSLATE, Blocks.MOSSY_COBBLESTONE};
        for (int i = 0; i < rubble.length; i++) {
            BlockPos debris = origin.offset(rubble[i][0], 1, rubble[i][1]);
            if (world.getBlockState(debris).isAir())
                world.setBlock(debris, rubbleBlocks[i].defaultBlockState(), 3);
            BlockPos web = origin.offset(rubble[i][0], height - 2, rubble[i][1]);
            if (world.getBlockState(web).isAir())
                world.setBlock(web, Blocks.COBWEB.defaultBlockState(), 3);
        }

        // Rough wall braces and occasional ceiling chains make the larger halls feel hand-dug.
        for (int xOffset : new int[]{1, width - 2}) {
            for (int zOffset = 3; zOffset < length - 2; zOffset += 6) {
                world.setBlock(origin.offset(xOffset, 3, zOffset), Blocks.SPRUCE_LOG.defaultBlockState(), 3);
            }
        }
    }

    /** Adds timber bracing, hanging lanterns and cobwebs to built-in templates in existing worlds. */
    private static void upgradeMineshaftMirrorTemplatesIfNeeded(ServerLevel world) {
        Path versionFile = world.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("mi_mod/mirror_mines_mineshaft_style.version");
        if (Files.exists(versionFile)) return;

        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        int decorated = 0;
        for (Room builtin : Room.values()) {
            GeneralConfig.DungeonRoomPoolEntry entry = pool.stream()
                    .filter(candidate -> candidate != null && candidate.id.equalsIgnoreCase(builtin.id))
                    .findFirst().orElse(null);
            if (entry == null) continue;
            RoomBounds bounds = findRoomBoundsNear(world, entry);
            if (bounds == null) {
                MiModMod.LOGGER.warn("[mi_mod] skipped mineshaft styling for {} because its Mx/Mn markers were not found", entry.id);
                continue;
            }
            updateRoomBounds(entry, bounds);
            RoomTemplateInfo detected = detectTemplateInfo(world, entry);
            RoomPlacement placement = new RoomPlacement(bounds.min(),
                    bounds.max().getX() - bounds.min().getX() + 1,
                    bounds.max().getY() - bounds.min().getY() + 1,
                    bounds.max().getZ() - bounds.min().getZ() + 1,
                    detected.doorways());
            decorateMineshaftRoom(world, placement);
            decorated++;
        }
        ConfigManager.saveGeneral();

        try {
            Files.createDirectories(versionFile.getParent());
            Files.writeString(versionFile, "1");
        } catch (Exception exception) {
            MiModMod.LOGGER.error("[mi_mod] could not save mineshaft styling version", exception);
        }
        MiModMod.LOGGER.info("[mi_mod] applied mine-shaft timber detailing to {} built-in Mirror templates", decorated);
    }

    /** Timber supports are placed on the walls, leaving each detected five-wide doorway clear. */
    private static void decorateMineshaftRoom(ServerLevel world, RoomPlacement room) {
        int supportHeight = Math.min(5, room.height() - 2);
        if (supportHeight < 4 || room.width() < 11 || room.length() < 11) return;
        BlockPos origin = room.origin();

        for (RoomSide side : RoomSide.values()) {
            int axisLength = (side == RoomSide.NORTH || side == RoomSide.SOUTH)
                    ? room.width() : room.length();
            DoorwayInfo doorway = room.doorway(side);
            int center = axisLength / 2;
            for (int along = 3; along < axisLength - 2; along += 6) {
                if (doorway != null && Math.abs(along - center) <= TUNNEL_HALF_WIDTH + 1) continue;

                BlockPos post = switch (side) {
                    case NORTH -> origin.offset(along, 1, 1);
                    case SOUTH -> origin.offset(along, 1, room.length() - 2);
                    case WEST -> origin.offset(1, 1, along);
                    case EAST -> origin.offset(room.width() - 2, 1, along);
                };
                for (int dy = 0; dy < supportHeight; dy++)
                    world.setBlock(post.above(dy), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);

                // Heavy cross-beams link the posts into the familiar mineshaft support frames.
                for (int offset = -2; offset <= 2; offset++) {
                    BlockPos beam = switch (side) {
                        case NORTH, SOUTH -> post.offset(offset, supportHeight - 1, 0);
                        case WEST, EAST -> post.offset(0, supportHeight - 1, offset);
                    };
                    if (beam.getX() > origin.getX() && beam.getX() < origin.getX() + room.width() - 1
                            && beam.getZ() > origin.getZ()
                            && beam.getZ() < origin.getZ() + room.length() - 1) {
                        world.setBlock(beam, Blocks.SPRUCE_WOOD.defaultBlockState(), 3);
                    }
                }

                // A hanging lantern on every other support marks the route without lighting it uniformly.
                if ((along / 6) % 2 == 0) {
                    BlockPos lantern = post.above(Math.max(1, supportHeight - 2));
                    world.setBlock(lantern, Blocks.LANTERN.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), 3);
                }
            }
        }

        // Cobwebs high in untouched corners reinforce the abandoned, underground atmosphere.
        for (int[] corner : new int[][]{{2,2},{2,room.length()-3},{room.width()-3,2},
                {room.width()-3,room.length()-3}}) {
            BlockPos web = origin.offset(corner[0], room.height() - 2, corner[1]);
            if (world.getBlockState(web).isAir())
                world.setBlock(web, Blocks.COBWEB.defaultBlockState(), 3);
        }
    }

    private static void buildRoom(ServerLevel world, Room room) {
        int minX = room.min.getX(), minY = room.min.getY(), minZ = room.min.getZ();
        int maxX = room.max.getX(), maxY = room.max.getY(), maxZ = room.max.getZ();

        // Remove the previous floating title for this blueprint before rebuilding it.
        AABB roomBox = new AABB(minX - 2, minY - 2, minZ - 2, maxX + 2, maxY + 5, maxZ + 2);
        for (ArmorStand oldLabel : world.getEntitiesOfClass(ArmorStand.class, roomBox)) {
            if (oldLabel.getCustomName() != null
                    && oldLabel.getCustomName().getString().contains(room.display)) {
                oldLabel.discard();
            }
        }

        buildTemplateShell(world, room);
        switch (room) {
            case ORE -> buildOreRoom(world, room);
            case ENEMY -> buildEnemyRoom(world, room);
            case PARKOUR -> buildVerticalParkourRoom(world, room);
            case CORRIDOR -> buildCorridorRoom(world, room);
            case CROSSROADS, BRANCH3 -> buildCrossroadsRoom(world, room);
            case BEND2 -> buildOreRoom(world, room);
            case DEAD_END1 -> buildParkourRoom(world, room);
            case STOCKPILE -> buildStockpileRoom(world, room);
            case SHAFT -> buildShaftRoom(world, room);
            case RAIL_TUNNEL -> buildRailTunnelRoom(world, room);
            case CAVERN -> buildCavernRoom(world, room);
            case SMELTERY -> buildSmelteryRoom(world, room);
            case FLOODED -> buildFloodedRoom(world, room);
        }

        buildMineshaftArchitecture(world, room);
        markTemplateBounds(world, room);
        ArmorStand label = new ArmorStand(EntityType.ARMOR_STAND, world);
        label.setPos((minX + maxX) / 2.0 + 0.5, minY + 4.5, (minZ + maxZ) / 2.0 + 0.5);
        label.setInvisible(true);
        label.setNoGravity(true);
        label.setCustomNameVisible(true);
        label.setCustomName(Component.literal(room.display + " · PLANTILLA EDITABLE")
                .withStyle(ChatFormatting.GOLD));
        world.addFreshEntity(label);
    }

    /** Migrates legacy emerald/redstone and gold/diamond corners to Mx/Mn. */
    private static void migrateMirrorTemplateMarkers(ServerLevel world) {
        int converted = 0;
        for (Room room : Room.values()) {
            if (migrateMarker(world, room.min, true)) converted++;
            if (migrateMarker(world, room.max, false)) converted++;
        }
        GeneralConfig config = ConfigManager.general();
        if (config.dungeonRoomPools != null) {
            List<GeneralConfig.DungeonRoomPoolEntry> rooms = config.dungeonRoomPools.get("mines");
            if (rooms != null) for (GeneralConfig.DungeonRoomPoolEntry entry : rooms) {
                if (entry == null) continue;
                if (migrateMarker(world, new BlockPos(entry.minX, entry.minY, entry.minZ), true)) converted++;
                if (migrateMarker(world, new BlockPos(entry.maxX, entry.maxY, entry.maxZ), false)) converted++;
            }
        }
        if (config.dungeonGatePools != null) for (GeneralConfig.DungeonGatePoolEntry entry : config.dungeonGatePools) {
            if (entry == null) continue;
            if (migrateMarker(world, new BlockPos(entry.minX, entry.minY, entry.minZ), true)) converted++;
            if (migrateMarker(world, new BlockPos(entry.maxX, entry.maxY, entry.maxZ), false)) converted++;
        }
        if (converted > 0) MiModMod.LOGGER.info("[mi_mod] migrated {} Mirror template markers to Mx/Mn", converted);
    }

    private static boolean migrateMarker(ServerLevel world, BlockPos pos, boolean start) {
        var state = world.getBlockState(pos);
        if (start && (state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.GOLD_BLOCK))) {
            world.setBlock(pos, MiModMod.MX_MARKER.defaultBlockState(), 3);
            return true;
        }
        if (!start && (state.is(Blocks.REDSTONE_BLOCK) || state.is(Blocks.DIAMOND_BLOCK))) {
            world.setBlock(pos, MiModMod.MN_MARKER.defaultBlockState(), 3);
            return true;
        }
        return false;
    }

    /** Creates a chamber with only the doorways listed by its Mirror template. */
    private static void buildTemplateShell(ServerLevel world, Room room) {
        int minX = room.min.getX(), minY = room.min.getY(), minZ = room.min.getZ();
        int maxX = room.max.getX(), maxY = room.max.getY(), maxZ = room.max.getZ();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++)
                    world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(x, minY, z), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
                world.setBlock(new BlockPos(x, maxY, z), Blocks.TUFF.defaultBlockState(), 3);
            }
        }
        for (int y = minY + 1; y < maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                world.setBlock(new BlockPos(x, y, minZ), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
                world.setBlock(new BlockPos(x, y, maxZ), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
            }
            for (int z = minZ; z <= maxZ; z++) {
                world.setBlock(new BlockPos(minX, y, z), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
                world.setBlock(new BlockPos(maxX, y, z), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
            }
        }
        for (RoomSide side : room.openings) {
            int bottomOffset = doorwayBottomOffset(room, side);
            for (int offset = -TUNNEL_CLEAR_HALF_WIDTH; offset <= TUNNEL_CLEAR_HALF_WIDTH; offset++)
                for (int dy = bottomOffset; dy < bottomOffset + DEFAULT_DOORWAY_HEIGHT; dy++)
                    world.setBlock(doorwayPosition(room, side, offset, dy), Blocks.AIR.defaultBlockState(), 3);
            for (int sideOffset : new int[]{-TUNNEL_HALF_WIDTH, TUNNEL_HALF_WIDTH})
                for (int dy = bottomOffset; dy < bottomOffset + DEFAULT_DOORWAY_HEIGHT; dy++)
                    world.setBlock(doorwayPosition(room, side, sideOffset, dy),
                            Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            for (int offset = -TUNNEL_CLEAR_HALF_WIDTH; offset <= TUNNEL_CLEAR_HALF_WIDTH; offset++)
                world.setBlock(doorwayPosition(room, side, offset, bottomOffset + DEFAULT_DOORWAY_HEIGHT),
                        Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
        }
        for (int x : new int[]{minX + 1, maxX - 1}) {
            for (int z : new int[]{minZ + 1, maxZ - 1}) {
                for (int y = minY + 1; y <= maxY - 1; y++)
                    world.setBlock(new BlockPos(x, y, z), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
            }
        }
    }

    /** One raised north exit turns the built-in parkour room into an upper mine level. */
    private static int doorwayBottomOffset(Room room, RoomSide side) {
        return room == Room.PARKOUR && side == RoomSide.NORTH ? 9 : 1;
    }

    private static BlockPos doorwayPosition(Room room, RoomSide side, int offset, int yOffset) {
        int centerX = room.min.getX() + (room.max.getX() - room.min.getX() + 1) / 2;
        int centerZ = room.min.getZ() + (room.max.getZ() - room.min.getZ() + 1) / 2;
        return switch (side) {
            case NORTH -> new BlockPos(centerX + offset, room.min.getY() + yOffset, room.min.getZ());
            case SOUTH -> new BlockPos(centerX + offset, room.min.getY() + yOffset, room.max.getZ());
            case WEST -> new BlockPos(room.min.getX(), room.min.getY() + yOffset, centerZ + offset);
            case EAST -> new BlockPos(room.max.getX(), room.min.getY() + yOffset, centerZ + offset);
        };
    }

    private static void markTemplateBounds(ServerLevel world, Room room) {
        int minX = room.min.getX(), minY = room.min.getY(), minZ = room.min.getZ();
        int maxX = room.max.getX(), maxZ = room.max.getZ();

        // A bright outline sits one block outside the copied volume, so it remains visible in the mirror
        // but is never copied into generated dungeon instances.
        for (int x = minX - 1; x <= maxX + 1; x++) {
            world.setBlock(new BlockPos(x, minY, minZ - 1), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x, minY, maxZ + 1), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
        }
        for (int z = minZ; z <= maxZ; z++) {
            world.setBlock(new BlockPos(minX - 1, minY, z), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
            world.setBlock(new BlockPos(maxX + 1, minY, z), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
        }

        // Corner markers keep the exact copy origin and opposite corner obvious.
        world.setBlock(room.min, MiModMod.MX_MARKER.defaultBlockState(), 3);
        world.setBlock(room.max, MiModMod.MN_MARKER.defaultBlockState(), 3);
    }

    private static void buildOreRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();

        // Timber-like mine supports and overhead braces.
        for (int dz : new int[]{3, 7, 11}) {
            for (int dx : new int[]{3, 11}) {
                for (int dy = 1; dy <= 4; dy++)
                    world.setBlock(new BlockPos(x + dx, y + dy, z + dz), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
            }
            for (int dx = 3; dx <= 11; dx++)
                world.setBlock(new BlockPos(x + dx, y + 4, z + dz), Blocks.SPRUCE_LOG.defaultBlockState(), 3);
        }

        // Mena X markers are deliberately used instead of real ores: they convert randomly only
        // when this room is copied into a playable dungeon.
        int[][] veins = {
                {2,1,1},{3,1,1},{2,2,1},{3,2,1},{11,1,1},{12,1,1},{11,2,1},{12,2,1},
                {2,1,13},{3,1,13},{2,2,13},{3,2,13},{11,1,13},{12,1,13},{11,2,13},{12,2,13},
                {1,1,2},{1,1,3},{1,2,2},{1,2,3},{1,1,11},{1,1,12},{1,2,11},{1,2,12},
                {13,1,2},{13,1,3},{13,2,2},{13,2,3},{13,1,11},{13,1,12},{13,2,11},{13,2,12}
        };
        for (int[] vein : veins) {
            world.setBlock(new BlockPos(x + vein[0], y + vein[1], z + vein[2]),
                    MiModMod.MINE_ORE_MARKER.defaultBlockState(), 3);
        }

        // A clear central working lane gives room to move and lets the player add their own supports.
        for (int dz = 4; dz <= 10; dz++)
            world.setBlock(new BlockPos(x + 7, y + 1, z + dz), Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + 7, y + 1, z + 7), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
    }

    private static void buildEnemyRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();

        // Low central fighting dais and scattered cover.
        for (int dx = 5; dx <= 9; dx++)
            for (int dz = 5; dz <= 9; dz++)
                world.setBlock(new BlockPos(x + dx, y + 1, z + dz), Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState(), 3);
        for (int[] p : new int[][]{{3,3},{11,3},{3,11},{11,11}}) {
            for (int dy = 1; dy <= 3; dy++)
                world.setBlock(new BlockPos(x + p[0], y + dy, z + p[1]), Blocks.POLISHED_BASALT.defaultBlockState(), 3);
        }

        // Alternating cover barricades leave several routes through the arena.
        for (int dx = 4; dx <= 6; dx++)
            world.setBlock(new BlockPos(x + dx, y + 1, z + 4), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
        for (int dx = 8; dx <= 10; dx++)
            world.setBlock(new BlockPos(x + dx, y + 1, z + 10), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
        for (int dz = 5; dz <= 7; dz++)
            world.setBlock(new BlockPos(x + 10, y + 1, z + dz), Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState(), 3);

        // A barred storage cage and cobwebbed corners create a mine-ruin atmosphere.
        for (int dx = 2; dx <= 4; dx++) {
            for (int dz = 2; dz <= 4; dz++) {
                if (dx == 2 || dx == 4 || dz == 2 || dz == 4)
                    for (int dy = 1; dy <= 3; dy++)
                        world.setBlock(new BlockPos(x + dx, y + dy, z + dz), Blocks.IRON_BARS.defaultBlockState(), 3);
            }
        }
        world.setBlock(new BlockPos(x + 3, y + 1, z + 2), Blocks.AIR.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + 2, y + 4, z + 2), Blocks.COBWEB.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + 12, y + 4, z + 2), Blocks.COBWEB.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + 2, y + 4, z + 12), Blocks.COBWEB.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + 12, y + 4, z + 12), Blocks.COBWEB.defaultBlockState(), 3);
    }

    private static void buildStockpileRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();
        int width = room.max.getX() - x + 1, length = room.max.getZ() - z + 1;
        // Timber racks, ore crates and a central loading lane.
        for (int dx = 3; dx < width - 2; dx += 6) {
            for (int dz : new int[]{3, length - 4}) {
                for (int dy = 1; dy <= 4; dy++)
                    world.setBlock(new BlockPos(x + dx, y + dy, z + dz), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
                world.setBlock(new BlockPos(x + dx, y + 4, z + dz + 1),
                        Blocks.SPRUCE_LOG.defaultBlockState(), 3);
            }
        }
        for (int dx : new int[]{3, width - 5}) for (int dz : new int[]{4, length - 5}) {
            world.setBlock(new BlockPos(x + dx, y + 1, z + dz), Blocks.BARREL.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x + dx + 1, y + 1, z + dz), MiModMod.MINE_ORE_MARKER.defaultBlockState(), 3);
        }
        for (int dx = 5; dx < width - 4; dx++)
            world.setBlock(new BlockPos(x + dx, y + 1, z + length / 2), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + width / 2, y + 1, z + length / 2), Blocks.RAIL.defaultBlockState(), 3);
    }

    private static void buildShaftRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();
        int cx = (room.min.getX() + room.max.getX()) / 2;
        int cz = (room.min.getZ() + room.max.getZ()) / 2;
        // A deep-looking, fenced extraction shaft with a hanging cage and pulley.
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            if (Math.abs(dx) == 4 || Math.abs(dz) == 4) {
                world.setBlock(new BlockPos(cx + dx, y + 1, cz + dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                world.setBlock(new BlockPos(cx + dx, y + 2, cz + dz), Blocks.IRON_BARS.defaultBlockState(), 3);
            } else {
                world.setBlock(new BlockPos(cx + dx, y + 1, cz + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
            }
        }
        for (int dy = 2; dy <= Math.min(10, room.max.getY() - y - 1); dy++) {
            world.setBlock(new BlockPos(cx - 2, y + dy, cz - 2), Blocks.CHAIN.defaultBlockState(), 3);
            world.setBlock(new BlockPos(cx + 2, y + dy, cz - 2), Blocks.CHAIN.defaultBlockState(), 3);
            world.setBlock(new BlockPos(cx - 2, y + dy, cz + 2), Blocks.CHAIN.defaultBlockState(), 3);
            world.setBlock(new BlockPos(cx + 2, y + dy, cz + 2), Blocks.CHAIN.defaultBlockState(), 3);
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (dx == 0 || dz == 0)
                world.setBlock(new BlockPos(cx + dx, y + 2, cz + dz), Blocks.AIR.defaultBlockState(), 3);
        world.setBlock(new BlockPos(cx, y + 1, cz), Blocks.CHAIN.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + 2, y + 1, z + 2), Blocks.BARREL.defaultBlockState(), 3);
    }

    private static void buildRailTunnelRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();
        int width = room.max.getX() - x + 1, cz = (room.min.getZ() + room.max.getZ()) / 2;
        for (int dx = 2; dx < width - 2; dx++) {
            world.setBlock(new BlockPos(x + dx, y + 1, cz), Blocks.RAIL.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RailBlock.SHAPE,
                            net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST), 3);
            for (int side : new int[]{-3, 3})
                world.setBlock(new BlockPos(x + dx, y + 1, cz + side), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            if (dx % 6 == 2) {
                for (int dz : new int[]{-4, 4}) {
                    for (int dy = 1; dy <= 4; dy++)
                        world.setBlock(new BlockPos(x + dx, y + dy, cz + dz), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
                }
                for (int dz = -4; dz <= 4; dz++)
                    world.setBlock(new BlockPos(x + dx, y + 4, cz + dz), Blocks.SPRUCE_LOG.defaultBlockState(), 3);
            }
        }
        world.setBlock(new BlockPos(x + 3, y + 1, cz + 4), Blocks.CHEST.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + width - 4, y + 1, cz - 4), Blocks.COBWEB.defaultBlockState(), 3);
    }

    private static void buildCavernRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();
        int width = room.max.getX() - x + 1, length = room.max.getZ() - z + 1;
        // Rough cave outcrops and irregular ore-bearing walls, leaving a broad central floor.
        for (int dx = 1; dx < width - 1; dx++) for (int dz = 1; dz < length - 1; dz++) {
            int edge = Math.min(Math.min(dx, width - 1 - dx), Math.min(dz, length - 1 - dz));
            if (edge <= 2 && ((dx * 7 + dz * 11) % 5 != 0)) {
                world.setBlock(new BlockPos(x + dx, y + 1, z + dz), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
                if ((dx + dz) % 3 == 0)
                    world.setBlock(new BlockPos(x + dx, y + 2, z + dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            }
        }
        for (int[] vein : new int[][]{{2,2},{3,2},{2,3},{width-4,length-4},{width-3,length-4},{width-4,length-3},
                {2,length-4},{3,length-4},{width-4,2},{width-3,2}}) {
            int vx = vein[0], vz = vein[1];
            if (vx > 0 && vx < width - 1 && vz > 0 && vz < length - 1)
                world.setBlock(new BlockPos(x + vx, y + 1, z + vz), MiModMod.MINE_ORE_MARKER.defaultBlockState(), 3);
        }
        for (int dx = 4; dx < width - 4; dx += 5) {
            world.setBlock(new BlockPos(x + dx, y + 1, z + 4), Blocks.MOSS_BLOCK.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x + dx, y + 1, z + length - 5), Blocks.MOSS_BLOCK.defaultBlockState(), 3);
        }
        world.setBlock(new BlockPos(x + width / 2, y + 1, z + length / 2), Blocks.AMETHYST_BLOCK.defaultBlockState(), 3);
    }

    private static void buildSmelteryRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();
        int width = room.max.getX() - x + 1, length = room.max.getZ() - z + 1;
        int cx = x + width / 2, cz = z + length / 2;
        // A neglected processing line: blast furnaces, anvils and cooled slag channels.
        for (int dx : new int[]{3, width - 4}) {
            world.setBlock(new BlockPos(x + dx, y + 1, cz), Blocks.BLAST_FURNACE.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x + dx, y + 2, cz), Blocks.CAMPFIRE.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x + dx, y + 1, cz - 2), Blocks.ANVIL.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x + dx, y + 1, cz + 2), Blocks.BARREL.defaultBlockState(), 3);
        }
        for (int dx = 4; dx < width - 4; dx++)
            world.setBlock(new BlockPos(x + dx, y + 1, cz), dx % 2 == 0
                    ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                    : Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
        for (int dz = 3; dz < length - 3; dz += 4) {
            world.setBlock(new BlockPos(cx, y + 1, z + dz), Blocks.COPPER_BLOCK.defaultBlockState(), 3);
        }
        world.setBlock(new BlockPos(cx, y + 1, cz), MiModMod.MINE_ORE_MARKER.defaultBlockState(), 3);
    }

    private static void buildFloodedRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();
        int width = room.max.getX() - x + 1, length = room.max.getZ() - z + 1;
        // Waterproof basin floor below the water layer, with a raised retaining ring on every side.
        for (int dx = 2; dx < width - 2; dx++) {
            for (int dz = 2; dz < length - 2; dz++) {
                world.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
                boolean rim = dx == 2 || dx == width - 3 || dz == 2 || dz == length - 3;
                if (rim) {
                    world.setBlock(new BlockPos(x + dx, y + 1, z + dz),
                            Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
                } else if ((dx + dz) % 7 != 0) {
                    world.setBlock(new BlockPos(x + dx, y + 1, z + dz), Blocks.WATER.defaultBlockState(), 3);
                }
            }
        }
        // Raised dry walkway across the contained pool.
        int cx = x + width / 2;
        for (int dz = 2; dz < length - 2; dz++) {
            world.setBlock(new BlockPos(cx, y + 1, z + dz), Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
            if (dz % 5 == 0) {
                world.setBlock(new BlockPos(cx - 2, y + 2, z + dz), Blocks.LANTERN.defaultBlockState(), 3);
                world.setBlock(new BlockPos(cx + 2, y + 2, z + dz), Blocks.LANTERN.defaultBlockState(), 3);
            }
        }
        world.setBlock(new BlockPos(x + 3, y + 1, z + 3), Blocks.BARREL.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + width - 4, y + 1, z + length - 4), Blocks.COBWEB.defaultBlockState(), 3);
    }

    /**
     * Larger two-level mine-shaft parkour chamber. The player starts on the lower level,
     * crosses the lava pit on rising timber/stone platforms, and reaches the raised north exit.
     */
    private static void buildVerticalParkourRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();
        int width = room.max.getX() - x + 1;
        int length = room.max.getZ() - z + 1;
        int cx = width / 2;

        // Deep lower excavation with a cobbled-deepslate retaining edge.
        for (int dx = 2; dx < width - 2; dx++) {
            for (int dz = 2; dz < length - 2; dz++) {
                world.setBlock(new BlockPos(x + dx, y, z + dz),
                        Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
                boolean rim = dx == 2 || dx == width - 3 || dz == 2 || dz == length - 3;
                world.setBlock(new BlockPos(x + dx, y + 1, z + dz), rim
                        ? Blocks.MOSSY_COBBLESTONE.defaultBlockState()
                        : Blocks.LAVA.defaultBlockState(), 3);
            }
        }

        // Safe starting apron at the lower south entrance.
        for (int dx = cx - 2; dx <= cx + 2; dx++)
            for (int dz = length - 3; dz < length - 1; dz++)
                world.setBlock(new BlockPos(x + dx, y + 1, z + dz),
                        Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);

        // Stepping route rises one block at a time toward the north-level doorway.
        placeParkourPlatform(world, x + cx - 1, y + 2, z + length - 5, Blocks.SPRUCE_PLANKS);
        placeParkourPlatform(world, x + cx + 1, y + 3, z + length - 8, Blocks.COBBLED_DEEPSLATE);
        placeParkourPlatform(world, x + cx - 1, y + 4, z + length - 11, Blocks.STRIPPED_SPRUCE_WOOD);
        placeParkourPlatform(world, x + cx + 1, y + 5, z + length - 14, Blocks.SPRUCE_PLANKS);
        placeParkourPlatform(world, x + cx - 1, y + 6, z + length - 17, Blocks.COBBLED_DEEPSLATE);
        placeParkourPlatform(world, x + cx + 1, y + 7, z + 5, Blocks.STRIPPED_SPRUCE_WOOD);

        // Upper landing joins the north doorway, whose floor is eight blocks above the lower floor.
        for (int dx = cx - 2; dx <= cx + 2; dx++)
            for (int dz = 0; dz <= 4; dz++)
                world.setBlock(new BlockPos(x + dx, y + 8, z + dz),
                        Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);

        // Suspended chains mark the depth of the shaft without obstructing the jump route.
        int supportX = x + 2;
        for (int dz : new int[]{5, length - 6}) {
            for (int dy = 5; dy <= 10; dy++)
                world.setBlock(new BlockPos(supportX, y + dy, z + dz),
                        Blocks.CHAIN.defaultBlockState(), 3);
            world.setBlock(new BlockPos(supportX, y + 4, z + dz),
                    Blocks.LANTERN.defaultBlockState(), 3);
        }
    }

    private static void buildParkourRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();

        // A solid lower floor and retaining ring keep the lava inside the basin.
        for (int dx = 2; dx <= 12; dx++) {
            for (int dz = 2; dz <= 12; dz++) {
                world.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
                boolean rim = dx == 2 || dx == 12 || dz == 2 || dz == 12;
                world.setBlock(new BlockPos(x + dx, y + 1, z + dz), rim
                        ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                        : Blocks.LAVA.defaultBlockState(), 3);
            }
        }

        // West-to-east stepping route stays one block above the contained lava.
        placeParkourPlatform(world, x + 2, y + 2, z + 6, Blocks.POLISHED_BLACKSTONE_BRICKS);
        placeParkourPlatform(world, x + 4, y + 3, z + 3, Blocks.POLISHED_DEEPSLATE);
        placeParkourPlatform(world, x + 6, y + 4, z + 8, Blocks.COBBLED_DEEPSLATE);
        placeParkourPlatform(world, x + 8, y + 5, z + 4, Blocks.POLISHED_BLACKSTONE_BRICKS);
        placeParkourPlatform(world, x + 10, y + 3, z + 9, Blocks.POLISHED_DEEPSLATE);
        placeParkourPlatform(world, x + 12, y + 2, z + 6, Blocks.POLISHED_BLACKSTONE_BRICKS);

        // A few suspended chains give the room vertical depth without lighting it.
        for (int dx : new int[]{4, 7, 10})
            for (int dy = 3; dy <= 5; dy++)
                world.setBlock(new BlockPos(x + dx, y + dy, z + 7), Blocks.CHAIN.defaultBlockState(), 3);
    }

    private static void placeParkourPlatform(ServerLevel world, int x, int y, int z, Block material) {
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++)
                world.setBlock(new BlockPos(x + dx, y, z + dz), material.defaultBlockState(), 3);
    }

    private static void buildCorridorRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();

        // Central five-wide route with repeating mine supports.
        for (int dx = 1; dx <= 13; dx++) {
            for (int dz = 5; dz <= 9; dz++)
                world.setBlock(new BlockPos(x + dx, y + 1, z + dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
        }
        for (int dx : new int[]{3, 7, 11}) {
            for (int dz : new int[]{4, 10}) {
                for (int dy = 1; dy <= 4; dy++)
                    world.setBlock(new BlockPos(x + dx, y + dy, z + dz), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), 3);
                world.setBlock(new BlockPos(x + dx, y + 4, z + 7), Blocks.SPRUCE_LOG.defaultBlockState(), 3);
            }
        }

        // Shallow side niches make the corridor feel mined rather than perfectly rectangular.
        for (int dx : new int[]{2, 6, 10, 12}) {
            for (int dz : new int[]{2, 12}) {
                world.setBlock(new BlockPos(x + dx, y + 1, z + dz), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
                world.setBlock(new BlockPos(x + dx, y + 2, z + dz), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
            }
        }

        // One camouflaged maintenance panel prototype: matching trapdoors are set flush with
        // the side wall; the player can turn this into a proper hidden entrance or replace it.
        world.setBlock(new BlockPos(x + 7, y + 2, z + 1), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + 7, y + 3, z + 1), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
        world.setBlock(new BlockPos(x + 7, y + 2, z + 2), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
    }

    private static void buildCrossroadsRoom(ServerLevel world, Room room) {
        int x = room.min.getX(), y = room.min.getY(), z = room.min.getZ();

        // Four clear branches meet at a raised central compass platform.
        for (int dx = 5; dx <= 9; dx++)
            for (int dz = 5; dz <= 9; dz++)
                world.setBlock(new BlockPos(x + dx, y + 1, z + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
        for (int dx = 6; dx <= 8; dx++)
            for (int dz = 6; dz <= 8; dz++)
                world.setBlock(new BlockPos(x + dx, y + 2, z + dz), Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);

        // Directional floor strips distinguish the four exits but leave them fully walkable.
        Block[] pathBlocks = {Blocks.COBBLED_DEEPSLATE, Blocks.POLISHED_BASALT, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.TUFF_BRICKS};
        for (int direction = 0; direction < 4; direction++) {
            for (int step = 1; step <= 5; step++) {
                for (int width = -1; width <= 1; width++) {
                    int px = x + 7 + (direction == 0 ? width : direction == 1 ? width : direction == 2 ? 0 : 0);
                    int pz = z + 7 + (direction == 0 ? -step : direction == 1 ? step : direction == 2 ? 0 : 0);
                    if (direction == 2) { px = x + 7 - step; pz = z + 7 + width; }
                    if (direction == 3) { px = x + 7 + step; pz = z + 7 + width; }
                    world.setBlock(new BlockPos(px, y + 1, pz),
                            pathBlocks[direction].defaultBlockState(), 3);
                }
            }
        }

        // Heavy corner pillars and overhead beams define the hub silhouette.
        for (int dx : new int[]{2, 12}) {
            for (int dz : new int[]{2, 12}) {
                for (int dy = 1; dy <= 4; dy++)
                    world.setBlock(new BlockPos(x + dx, y + dy, z + dz), Blocks.POLISHED_BASALT.defaultBlockState(), 3);
            }
        }
        for (int dx = 3; dx <= 11; dx++) {
            world.setBlock(new BlockPos(x + dx, y + 5, z + 2), Blocks.POLISHED_BASALT.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x + dx, y + 5, z + 12), Blocks.POLISHED_BASALT.defaultBlockState(), 3);
        }
    }

    private enum Room {
        ORE("minerales", "Sala de minerales", new BlockPos(0,64,0), new BlockPos(14,70,14),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        ENEMY("enemigos", "Sala de enemigos", new BlockPos(32,64,0), new BlockPos(46,70,14),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        PARKOUR("parkour", "Parkour", new BlockPos(64,63,0), new BlockPos(84,80,24),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        CORRIDOR("pasillo", "Pasillo", new BlockPos(96,64,0), new BlockPos(110,70,14),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        CROSSROADS("cruce", "Cruce", new BlockPos(128,64,0), new BlockPos(142,70,14),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        BRANCH3("branch3", "Ramificación de 3 salidas", new BlockPos(160,64,0), new BlockPos(174,70,14),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.WEST)),
        BEND2("bend2", "Curva de 2 salidas", new BlockPos(192,64,0), new BlockPos(206,70,14),
                Set.of(RoomSide.NORTH, RoomSide.EAST)),
        DEAD_END1("deadend1", "Fondo de 1 salida", new BlockPos(224,64,0), new BlockPos(238,70,14),
                Set.of(RoomSide.NORTH)),
        STOCKPILE("stockpile", "Almacén minero", new BlockPos(272,64,0), new BlockPos(294,72,16),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        SHAFT("shaft", "Pozo de extracción", new BlockPos(304,64,0), new BlockPos(318,76,14),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        RAIL_TUNNEL("rail_tunnel", "Galería ferroviaria", new BlockPos(336,64,0), new BlockPos(366,71,12),
                Set.of(RoomSide.EAST, RoomSide.WEST)),
        CAVERN("cavern", "Caverna de mena", new BlockPos(384,64,0), new BlockPos(410,73,26),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        SMELTERY("smeltery", "Fundición abandonada", new BlockPos(432,64,0), new BlockPos(452,72,16),
                Set.of(RoomSide.NORTH, RoomSide.EAST, RoomSide.SOUTH, RoomSide.WEST)),
        FLOODED("flooded", "Galería inundada", new BlockPos(480,63,0), new BlockPos(496,72,22),
                Set.of(RoomSide.NORTH, RoomSide.SOUTH));
        final String id, display;
        final BlockPos min, max;
        final Set<RoomSide> openings;
        Room(String id, String display, BlockPos min, BlockPos max, Set<RoomSide> openings) {
            this.id=id; this.display=display; this.min=min; this.max=max; this.openings=Set.copyOf(openings);
        }
        static Room byId(String id) { for (Room r : values()) if (r.id.equalsIgnoreCase(id)) return r; return null; }
    }

    public static void teleportToMirror(ServerPlayer player) {
        ServerLevel mirror = player.getServer().getLevel(MIRROR_MINES);
        if (mirror == null) { player.displayClientMessage(Component.literal("No se ha encontrado la dimensión espejo de Minas."), false); return; }
        MIRROR_RETURNS.put(player.getUUID(), new ReturnPoint(player.serverLevel().dimension(), player.blockPosition(), player.getYRot(), player.getXRot()));
        player.teleportTo(mirror, 7.5, 65.0, 7.5, Set.of(), player.getYRot(), player.getXRot());
        player.displayClientMessage(Component.literal("Mirror: Mx (azul) marca la esquina inicial y Mn (rojo) la opuesta. Salas y portales se delimitan con ellos. Para portales, usa /dm dungeon mines mirror gate add <id> <peso> <bloque>.")
                .withStyle(ChatFormatting.GOLD), false);
    }

    public static void leaveMirror(ServerPlayer player) {
        ReturnPoint point = MIRROR_RETURNS.remove(player.getUUID());
        if (point == null) { player.displayClientMessage(Component.literal("No hay una posición de retorno guardada."), false); return; }
        ServerLevel world = player.getServer().getLevel(point.dimension);
        if (world != null) player.teleportTo(world, point.pos.getX() + 0.5, point.pos.getY(), point.pos.getZ() + 0.5,
                Set.of(), point.yaw, point.pitch);
    }

    private static List<GeneralConfig.DungeonGatePoolEntry> getDungeonGatePool() {
        GeneralConfig general = ConfigManager.general();
        if (general.dungeonGatePools == null) general.dungeonGatePools = new ArrayList<>();
        List<GeneralConfig.DungeonGatePoolEntry> pool = general.dungeonGatePools;
        List<GeneralConfig.DungeonGatePoolEntry> legacy = pool.stream()
                .filter(entry -> entry != null && (!Double.isFinite(entry.chancePercent) || entry.chancePercent < 0.0))
                .toList();
        if (!legacy.isEmpty()) {
            double total = legacy.stream().mapToDouble(entry -> Math.max(0.0, entry.weight)).sum();
            for (GeneralConfig.DungeonGatePoolEntry entry : legacy) {
                entry.chancePercent = total <= 0.0 ? 0.0 : Math.max(0.0, entry.weight) / total * 100.0;
                entry.weight = entry.chancePercent;
            }
            ConfigManager.saveGeneral();
        }
        for (GeneralConfig.DungeonGatePoolEntry entry : pool) {
            if (entry != null && Double.isFinite(entry.chancePercent) && entry.weight != entry.chancePercent)
                entry.weight = entry.chancePercent;
        }
        return pool;
    }

    public static List<String> gatePoolIds() {
        return getDungeonGatePool().stream()
                .filter(entry -> entry != null && entry.id != null)
                .map(entry -> entry.id).sorted().toList();
    }

    public static String gatePoolList() {
        List<GeneralConfig.DungeonGatePoolEntry> pool = getDungeonGatePool();
        StringBuilder out = new StringBuilder("Probabilidad de aparición de portales personalizados:");
        if (pool.isEmpty()) return out.append("\n(No hay portales personalizados; se utiliza la entrada clásica.)").toString();
        double total = pool.stream().filter(entry -> entry != null && entry.chancePercent > 0.0)
                .mapToDouble(entry -> entry.chancePercent).sum();
        for (GeneralConfig.DungeonGatePoolEntry entry : pool) {
            out.append("\n").append(entry.id).append(" · ").append(entry.displayName)
                    .append(" · ").append(entry.maxX - entry.minX + 1).append("×")
                    .append(entry.maxY - entry.minY + 1).append("×")
                    .append(entry.maxZ - entry.minZ + 1)
                    .append(" · activador ").append(entry.teleportBlock)
                    .append(" · probabilidad ").append(String.format(Locale.ROOT, "%.1f%%", entry.chancePercent));
        }
        out.append("\nTotal configurado: ").append(String.format(Locale.ROOT, "%.1f%%", total))
                .append(". El porcentaje restante usa la entrada clásica.");
        return out.toString();
    }

    public static boolean setGateChancePercent(String gateId, double chancePercent) {
        if (!Double.isFinite(chancePercent) || chancePercent < 0.0 || chancePercent > 100.0) return false;
        List<GeneralConfig.DungeonGatePoolEntry> pool = getDungeonGatePool();
        GeneralConfig.DungeonGatePoolEntry target = pool.stream()
                .filter(entry -> entry != null && entry.id != null && entry.id.equalsIgnoreCase(gateId))
                .findFirst().orElse(null);
        if (target == null) return false;
        double otherTotal = pool.stream().filter(entry -> entry != null && entry != target)
                .mapToDouble(entry -> Math.max(0.0, entry.chancePercent)).sum();
        if (otherTotal + chancePercent > 100.0001) return false;
        target.chancePercent = chancePercent;
        target.weight = chancePercent;
        ConfigManager.saveGeneral();
        return true;
    }

    public static String addCurrentMirrorGate(ServerPlayer player, String requestedId,
                                              double chancePercent, String requestedBlock) {
        if (requestedId == null || !requestedId.matches("[A-Za-z0-9_-]{1,48}"))
            return "ERROR: El nombre debe tener entre 1 y 48 caracteres y solo puede contener letras, números, guion o guion bajo.";
        if (!Double.isFinite(chancePercent) || chancePercent < 0.0 || chancePercent > 100.0)
            return "ERROR: La probabilidad debe estar entre 0 y 100%.";
        if (player == null || !player.serverLevel().dimension().equals(MIRROR_MINES))
            return "ERROR: Debes estar dentro de una plantilla de portal en la dimensión espejo.";

        ResourceLocation blockId = ResourceLocation.tryParse(requestedBlock);
        if (blockId == null || !BuiltInRegistries.BLOCK.containsKey(blockId))
            return "ERROR: No existe el bloque " + requestedBlock + ". Usa su identificador de registro.";
        Block trigger = BuiltInRegistries.BLOCK.get(blockId);
        if (trigger == Blocks.AIR || trigger == MiModMod.MX_MARKER || trigger == MiModMod.MN_MARKER
                || trigger == Blocks.EMERALD_BLOCK || trigger == Blocks.REDSTONE_BLOCK
                || trigger == Blocks.GOLD_BLOCK || trigger == Blocks.DIAMOND_BLOCK)
            return "ERROR: El activador debe ser un bloque normal dentro de la plantilla, no un marcador.";

        GateBounds bounds = findCurrentMarkedGate(player);
        if (bounds == null)
            return "ERROR: Colócate dentro de una plantilla delimitada por Mx y Mn. Cada dimensión debe medir entre 2 y 9 bloques.";
        boolean hasTrigger = false;
        for (BlockPos pos : BlockPos.betweenClosed(bounds.min(), bounds.max())) {
            if (pos.equals(bounds.min()) || pos.equals(bounds.max())) continue;
            if (player.serverLevel().getBlockState(pos).is(trigger)) {
                hasTrigger = true;
                break;
            }
        }
        if (!hasTrigger)
            return "ERROR: Coloca al menos un bloque " + blockId + " dentro de los límites; ese bloque activará el portal.";

        String id = requestedId.toLowerCase(Locale.ROOT);
        List<GeneralConfig.DungeonGatePoolEntry> pool = getDungeonGatePool();
        if (pool.stream().anyMatch(entry -> entry != null && id.equalsIgnoreCase(entry.id)))
            return "ERROR: Ya existe una plantilla de portal llamada " + id + ".";
        if (pool.stream().anyMatch(entry -> entry != null && sameBounds(entry, bounds)))
            return "ERROR: Esa construcción ya está registrada con otro nombre.";
        double currentTotal = pool.stream().filter(entry -> entry != null)
                .mapToDouble(entry -> Math.max(0.0, entry.chancePercent)).sum();
        if (currentTotal + chancePercent > 100.0001)
            return "ERROR: La suma de porcentajes de los portales no puede superar el 100%.";

        String display = id.replace('_', ' ');
        pool.add(new GeneralConfig.DungeonGatePoolEntry(id, display,
                bounds.min().getX(), bounds.min().getY(), bounds.min().getZ(),
                bounds.max().getX(), bounds.max().getY(), bounds.max().getZ(),
                chancePercent, blockId.toString()));
        ConfigManager.saveGeneral();
        return "OK: Portal " + id + " añadido con probabilidad " + chancePercent + "%, activador " + blockId
                + " y tamaño " + (bounds.max().getX() - bounds.min().getX() + 1) + "×"
                + (bounds.max().getY() - bounds.min().getY() + 1) + "×"
                + (bounds.max().getZ() - bounds.min().getZ() + 1) + ".";
    }

    public static String removeCurrentMirrorGate(ServerPlayer player) {
        GateBounds bounds = findCurrentMarkedGate(player);
        if (bounds == null)
            return "ERROR: Colócate dentro de una plantilla de portal delimitada por Mx y Mn.";
        GeneralConfig.DungeonGatePoolEntry target = getDungeonGatePool().stream()
                .filter(entry -> entry != null && sameBounds(entry, bounds))
                .findFirst().orElse(null);
        if (target == null) return "ERROR: Esa plantilla no está registrada en la pool de portales.";
        getDungeonGatePool().remove(target);
        ConfigManager.saveGeneral();
        return "OK: Portal " + target.id + " retirado de la pool. Su construcción permanece en el Mirror.";
    }

    public static String removeMirrorGate(String requestedId) {
        if (requestedId == null || requestedId.isBlank()) return "ERROR: Indica el nombre del portal.";
        GeneralConfig.DungeonGatePoolEntry target = getDungeonGatePool().stream()
                .filter(entry -> entry != null && entry.id != null && entry.id.equalsIgnoreCase(requestedId))
                .findFirst().orElse(null);
        if (target == null) return "ERROR: No existe una plantilla de portal llamada " + requestedId + ".";
        getDungeonGatePool().remove(target);
        ConfigManager.saveGeneral();
        return "OK: Portal " + target.id + " retirado de la pool. Su construcción permanece en el Mirror.";
    }

    private static GateBounds findCurrentMarkedGate(ServerPlayer player) {
        if (player == null || !player.serverLevel().dimension().equals(MIRROR_MINES)) return null;
        BlockPos playerPos = player.blockPosition();
        ServerLevel world = player.serverLevel();
        List<BlockPos> starts = new ArrayList<>();
        List<BlockPos> ends = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(playerPos.offset(-16, -12, -16),
                playerPos.offset(16, 12, 16))) {
            var state = world.getBlockState(pos);
            if (state.is(MiModMod.MX_MARKER) || state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.GOLD_BLOCK))
                starts.add(pos.immutable());
            else if (state.is(MiModMod.MN_MARKER) || state.is(Blocks.REDSTONE_BLOCK) || state.is(Blocks.DIAMOND_BLOCK))
                ends.add(pos.immutable());
        }
        GateBounds best = null;
        int bestVolume = Integer.MAX_VALUE;
        for (BlockPos min : starts) {
            boolean legacyMin = isLegacyMarker(world.getBlockState(min));
            if (playerPos.getX() < min.getX() || playerPos.getY() < min.getY()
                    || playerPos.getZ() < min.getZ()) continue;
            for (BlockPos max : ends) {
                if (legacyMin != isLegacyMarker(world.getBlockState(max))) continue;
                int width = max.getX() - min.getX() + 1;
                int height = max.getY() - min.getY() + 1;
                int length = max.getZ() - min.getZ() + 1;
                if (width < 2 || width > 9 || height < 2 || height > 9
                        || length < 2 || length > 9) continue;
                if (playerPos.getX() > max.getX() || playerPos.getY() > max.getY()
                        || playerPos.getZ() > max.getZ()) continue;
                int volume = width * height * length;
                if (volume < bestVolume) {
                    best = new GateBounds(min, max);
                    bestVolume = volume;
                }
            }
        }
        if (best != null) {
            migrateMarker(world, best.min(), true);
            migrateMarker(world, best.max(), false);
        }
        return best;
    }

    private static GateBounds findGateBoundsNear(ServerLevel world,
                                                        GeneralConfig.DungeonGatePoolEntry entry) {
        BlockPos expectedMin = new BlockPos(entry.minX, entry.minY, entry.minZ);
        BlockPos expectedMax = new BlockPos(entry.maxX, entry.maxY, entry.maxZ);
        List<BlockPos> starts = new ArrayList<>(), ends = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(expectedMin.offset(-16, -16, -16),
                expectedMin.offset(16, 16, 16))) {
            if (isMinMarker(world.getBlockState(pos))) starts.add(pos.immutable());
        }
        for (BlockPos pos : BlockPos.betweenClosed(expectedMax.offset(-16, -16, -16),
                expectedMax.offset(16, 16, 16))) {
            if (isMaxMarker(world.getBlockState(pos))) ends.add(pos.immutable());
        }
        GateBounds best = null;
        long bestDistance = Long.MAX_VALUE;
        for (BlockPos min : starts) {
            for (BlockPos max : ends) {
                if (isLegacyMarker(world.getBlockState(min)) != isLegacyMarker(world.getBlockState(max))) continue;
                int width = max.getX() - min.getX() + 1;
                int height = max.getY() - min.getY() + 1;
                int length = max.getZ() - min.getZ() + 1;
                if (width < 2 || width > 9 || height < 2 || height > 9
                        || length < 2 || length > 9) continue;
                long distance = markerDistanceSquared(min, expectedMin)
                        + markerDistanceSquared(max, expectedMax);
                if (distance < bestDistance) {
                    GateBounds candidate = new GateBounds(min, max);
                    if (gateContainsTrigger(world, candidate, entry.teleportBlock)) {
                        best = candidate;
                        bestDistance = distance;
                    }
                }
            }
        }
        return bestDistance <= 2048L ? best : null;
    }

    private static boolean gateContainsTrigger(ServerLevel mirror, GateBounds bounds, String triggerBlock) {
        ResourceLocation id = ResourceLocation.tryParse(triggerBlock);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return false;
        Block trigger = BuiltInRegistries.BLOCK.get(id);
        for (BlockPos pos : BlockPos.betweenClosed(bounds.min(), bounds.max())) {
            if (pos.equals(bounds.min()) || pos.equals(bounds.max())) continue;
            if (mirror.getBlockState(pos).is(trigger)) return true;
        }
        return false;
    }

    private static GeneralConfig.DungeonGatePoolEntry closestGateEntry(GateBounds bounds) {
        return getDungeonGatePool().stream()
                .filter(entry -> entry != null)
                .min(Comparator.comparingLong(entry ->
                        markerDistanceSquared(bounds.min(), new BlockPos(entry.minX, entry.minY, entry.minZ))
                        + markerDistanceSquared(bounds.max(), new BlockPos(entry.maxX, entry.maxY, entry.maxZ))))
                .filter(entry -> markerDistanceSquared(bounds.min(), new BlockPos(entry.minX, entry.minY, entry.minZ))
                        + markerDistanceSquared(bounds.max(), new BlockPos(entry.maxX, entry.maxY, entry.maxZ)) <= 2048L)
                .orElse(null);
    }

    private static void updateGateBounds(GeneralConfig.DungeonGatePoolEntry entry, GateBounds bounds) {
        entry.minX = bounds.min().getX(); entry.minY = bounds.min().getY(); entry.minZ = bounds.min().getZ();
        entry.maxX = bounds.max().getX(); entry.maxY = bounds.max().getY(); entry.maxZ = bounds.max().getZ();
    }

    public static String reloadCurrentMirrorGate(ServerPlayer player) {
        if (player == null || !player.serverLevel().dimension().equals(MIRROR_MINES))
            return "ERROR: Debes estar dentro de una plantilla de portal del Mirror.";
        GateBounds bounds = findCurrentMarkedGate(player);
        if (bounds == null) return "ERROR: No encuentro una pareja Mx/Mn válida alrededor de tu posición.";
        GeneralConfig.DungeonGatePoolEntry entry = getDungeonGatePool().stream()
                .filter(candidate -> candidate != null && sameBounds(candidate, bounds))
                .findFirst().orElseGet(() -> closestGateEntry(bounds));
        if (entry == null) return "ERROR: El portal está marcado, pero no coincide con ninguna plantilla registrada.";
        if (!gateContainsTrigger(player.serverLevel(), bounds, entry.teleportBlock))
            return "ERROR: No se ha encontrado el bloque activador configurado dentro de los nuevos límites.";
        updateGateBounds(entry, bounds);
        ConfigManager.saveGeneral();
        return "OK: Portal " + entry.id + " recargado y redimensionado.";
    }

    public static String reloadMirrorGate(String requestedId) {
        GeneralConfig.DungeonGatePoolEntry entry = getDungeonGatePool().stream()
                .filter(candidate -> candidate != null && candidate.id.equalsIgnoreCase(requestedId))
                .findFirst().orElse(null);
        if (entry == null) return "ERROR: No existe un portal llamado " + requestedId + ".";
        ServerLevel mirror = mirrorWorld();
        if (mirror == null) return "ERROR: No se encontró la dimensión Mirror.";
        GateBounds bounds = findGateBoundsNear(mirror, entry);
        if (bounds == null) return "ERROR: No se encontró el portal " + entry.id + " cerca de sus coordenadas guardadas.";
        updateGateBounds(entry, bounds);
        ConfigManager.saveGeneral();
        return "OK: Portal " + entry.id + " redimensionado a "
                + (bounds.max().getX() - bounds.min().getX() + 1) + "×"
                + (bounds.max().getY() - bounds.min().getY() + 1) + "×"
                + (bounds.max().getZ() - bounds.min().getZ() + 1) + ".";
    }

    public static String reloadAllMirrorGates() {
        ServerLevel mirror = mirrorWorld();
        if (mirror == null) return "ERROR: No se encontró la dimensión Mirror.";
        List<GeneralConfig.DungeonGatePoolEntry> pool = getDungeonGatePool();
        int updated = 0;
        for (GeneralConfig.DungeonGatePoolEntry entry : pool) {
            if (entry == null) continue;
            GateBounds bounds = findGateBoundsNear(mirror, entry);
            if (bounds == null) continue;
            updateGateBounds(entry, bounds);
            updated++;
        }
        ConfigManager.saveGeneral();
        return updated > 0 ? "OK: Recargados " + updated + " de " + pool.size() + " portales."
                : "ERROR: No se encontró ningún portal con Mx/Mn y activador válidos.";
    }

    private static boolean sameBounds(GeneralConfig.DungeonGatePoolEntry entry, GateBounds bounds) {
        return entry.minX == bounds.min().getX() && entry.minY == bounds.min().getY()
                && entry.minZ == bounds.min().getZ() && entry.maxX == bounds.max().getX()
                && entry.maxY == bounds.max().getY() && entry.maxZ == bounds.max().getZ();
    }

    private static boolean isValidGateTemplate(GeneralConfig.DungeonGatePoolEntry entry) {
        if (entry == null || entry.teleportBlock == null || entry.teleportBlock.isBlank()) return false;
        int width = entry.maxX - entry.minX + 1;
        int height = entry.maxY - entry.minY + 1;
        int length = entry.maxZ - entry.minZ + 1;
        return width >= 2 && width <= 9 && height >= 2 && height <= 9
                && length >= 2 && length <= 9;
    }

    private static boolean gateContainsTrigger(ServerLevel mirror, GeneralConfig.DungeonGatePoolEntry entry) {
        ResourceLocation blockId = ResourceLocation.tryParse(entry.teleportBlock);
        if (blockId == null || !BuiltInRegistries.BLOCK.containsKey(blockId)) return false;
        Block trigger = BuiltInRegistries.BLOCK.get(blockId);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(entry.minX, entry.minY, entry.minZ),
                new BlockPos(entry.maxX, entry.maxY, entry.maxZ))) {
            if ((pos.getX() == entry.minX && pos.getY() == entry.minY && pos.getZ() == entry.minZ)
                    || (pos.getX() == entry.maxX && pos.getY() == entry.maxY && pos.getZ() == entry.maxZ))
                continue;
            if (mirror.getBlockState(pos).is(trigger)) return true;
        }
        return false;
    }

    private static GateTemplateSnapshot chooseGateTemplate(ServerLevel mirror) {
        if (mirror == null) return null;
        List<GeneralConfig.DungeonGatePoolEntry> valid = getDungeonGatePool().stream()
                .filter(entry -> entry != null && entry.chancePercent > 0.0 && isValidGateTemplate(entry)
                        && gateContainsTrigger(mirror, entry))
                .toList();
        if (valid.isEmpty()) return null;

        double roll = RANDOM.nextDouble() * 100.0;
        for (GeneralConfig.DungeonGatePoolEntry entry : valid) {
            roll -= Math.max(0.0, entry.chancePercent);
            if (roll < 0.0) return snapshot(entry);
        }
        // No custom gate passed its percentage roll: use the classic entrance.
        return null;
    }

    private static GateTemplateSnapshot snapshot(GeneralConfig.DungeonGatePoolEntry entry) {
        return new GateTemplateSnapshot(entry.id, entry.minX, entry.minY, entry.minZ,
                entry.maxX, entry.maxY, entry.maxZ, entry.teleportBlock);
    }

    private static void triggerCustomGateAtPlayer(ServerPlayer player) {
        if (player == null || player.serverLevel().dimension().equals(DUNGEONS)
                || player.serverLevel().dimension().equals(MIRROR_MINES)) return;
        ServerLevel world = player.serverLevel();
        AABB box = player.getBoundingBox();
        int minX = net.minecraft.util.Mth.floor(box.minX);
        int maxX = net.minecraft.util.Mth.floor(box.maxX);
        int minY = net.minecraft.util.Mth.floor(box.minY) - 1;
        int maxY = net.minecraft.util.Mth.floor(box.maxY);
        int minZ = net.minecraft.util.Mth.floor(box.minZ);
        int maxZ = net.minecraft.util.Mth.floor(box.maxZ);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    UUID id = GATE_LINKS.get(key(world, pos));
                    Instance instance = id == null ? null : INSTANCES.get(id);
                    if (instance != null && instance.customGate
                            && instance.originDimension.equals(world.dimension())) {
                        onGateTouched(world, pos, player);
                        return;
                    }
                }
            }
        }
    }

    private record GateBounds(BlockPos min, BlockPos max) {}
    private record GateTemplateSnapshot(String id, int minX, int minY, int minZ,
                                        int maxX, int maxY, int maxZ, String teleportBlock) {
        int width() { return maxX - minX + 1; }
        int height() { return maxY - minY + 1; }
        int length() { return maxZ - minZ + 1; }
    }

    private static List<GeneralConfig.DungeonRoomPoolEntry> getDungeonRoomPool() {
        GeneralConfig general = ConfigManager.general();
        if (general.dungeonRoomPools == null) general.dungeonRoomPools = new LinkedHashMap<>();
        if (!general.dungeonRoomPools.containsKey("mines"))
            general.dungeonRoomPools.put("mines", new ArrayList<>());
        if (general.dungeonRoomPools.get("mines") == null)
            general.dungeonRoomPools.put("mines", new ArrayList<>());
        List<GeneralConfig.DungeonRoomPoolEntry> pool = general.dungeonRoomPools.get("mines");
        // An empty pool is intentional: new room templates are added one at a time by the owner.
        // Never repopulate the original built-in rooms automatically.
        boolean changed = false;

        // Older configs stored the same value as chancePercent. Treat it as a relative
        // weight instead of normalizing it to 100; this preserves every room's old ratio.
        for (GeneralConfig.DungeonRoomPoolEntry entry : pool) {
            if (entry == null) continue;
            if (!Double.isFinite(entry.weight) || entry.weight < 0.0) {
                if (Double.isFinite(entry.chancePercent) && entry.chancePercent >= 0.0) {
                    entry.weight = entry.chancePercent;
                } else {
                    Room builtin = Room.byId(entry.id);
                    entry.weight = builtin == null ? 0.0 : defaultRoomChance(builtin);
                }
                changed = true;
            }
            if (!Double.isFinite(entry.chancePercent) || entry.chancePercent != entry.weight) {
                // Keep the old JSON field synchronized for backwards compatibility.
                entry.chancePercent = entry.weight;
                changed = true;
            }
        }
        if (changed) ConfigManager.saveGeneral();
        return pool;
    }

    private static String roomCategory(Room room) {
        return switch (room) {
            case ENEMY -> "enemy";
            case CROSSROADS, BRANCH3 -> "crossroads";
            case CORRIDOR, BEND2, RAIL_TUNNEL -> "corridor";
            case PARKOUR, DEAD_END1 -> "parkour";
            case STOCKPILE -> "storage";
            case SHAFT -> "shaft";
            case CAVERN, ORE -> "ore";
            case SMELTERY -> "smeltery";
            case FLOODED -> "flooded";
        };
    }

    /** Default relative weights for built-in Mines room templates. */
    private static double defaultRoomChance(Room room) {
        return switch (room) {
            case ORE -> 12.0;
            case ENEMY -> 14.0;
            case PARKOUR -> 6.0;
            case CORRIDOR -> 12.0;
            case CROSSROADS -> 7.0;
            case BRANCH3 -> 5.0;
            case BEND2 -> 5.0;
            case DEAD_END1 -> 4.0;
            case STOCKPILE -> 7.0;
            case SHAFT -> 5.0;
            case RAIL_TUNNEL -> 6.0;
            case CAVERN -> 5.0;
            case SMELTERY -> 6.0;
            case FLOODED -> 6.0;
        };
    }

    public static List<String> roomPoolIds() {
        return getDungeonRoomPool().stream()
                .filter(entry -> entry != null)
                .map(entry -> entry.id)
                .filter(id -> id != null && !id.isBlank())
                .sorted()
                .toList();
    }

    public static String roomPoolList() {
        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        StringBuilder out = new StringBuilder(
                "Pesos de selección de salas en Mines (a mayor peso, más posibilidades):");
        if (pool.isEmpty()) return out.append("\n(vacío: añade o crea una sala desde el Mirror)").toString();
        for (GeneralConfig.DungeonRoomPoolEntry entry : pool) {
            out.append("\n").append(entry.id)
                    .append(" · ").append(entry.displayName)
                    .append(" · tipo ").append(entry.category)
                    .append(" · peso ").append(String.format(Locale.ROOT, "%.2f", entry.weight))
                    .append(" · tamaño ").append(entry.maxX - entry.minX + 1).append("×")
                    .append(entry.maxY - entry.minY + 1).append("×")
                    .append(entry.maxZ - entry.minZ + 1)
                    .append(" · ").append(new BlockPos(entry.minX, entry.minY, entry.minZ).toShortString());
        }
        out.append("\nEl peso 0 desactiva una plantilla. Los demás pesos se comparan entre sí; no tienen que sumar 100.");
        out.append("\nComandos: add, create, reload [sala|all], remove [sala], edit [sala] rename|chance.");
        return out.toString();
    }

    public static boolean setRoomWeight(String roomId, double weight) {
        if (!Double.isFinite(weight) || weight < 0.0 || weight > 1_000_000_000.0) return false;
        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        GeneralConfig.DungeonRoomPoolEntry target = pool.stream()
                .filter(entry -> entry != null && entry.id.equalsIgnoreCase(roomId))
                .findFirst().orElse(null);
        if (target == null) return false;
        double otherPositive = pool.stream().filter(entry -> entry != null && entry != target)
                .mapToDouble(entry -> Math.max(0.0, entry.weight)).sum();
        if (weight == 0.0 && otherPositive <= 0.0) return false;
        target.weight = weight;
        target.chancePercent = weight;
        ConfigManager.saveGeneral();
        return true;
    }

    public static String addCurrentMirrorRoom(ServerPlayer player, String requestedId, double weight) {
        if (requestedId == null || !requestedId.matches("[A-Za-z0-9_-]{1,48}"))
            return "ERROR: El nombre debe tener entre 1 y 48 caracteres y solo puede contener letras, números, guion o guion bajo.";
        if (!validRoomWeight(weight))
            return "ERROR: El peso debe ser un número entre 0 y 1.000.000.000.";

        String id = requestedId.toLowerCase(Locale.ROOT);
        if (player == null || !player.serverLevel().dimension().equals(MIRROR_MINES))
            return "ERROR: Debes estar en el Mirror, dentro de la sala que quieres añadir.";
        RoomBounds bounds = findCurrentMarkedRoom(player);
        if (bounds == null)
            return "ERROR: Colócate dentro de una sala delimitada por Mx y Mn. Tamaño válido: X/Z 11–31 y Y 7–32.";

        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        if (pool.stream().anyMatch(entry -> entry != null && entry.id.equalsIgnoreCase(id)))
            return "ERROR: Ya existe una sala con el nombre " + id + ".";
        if (pool.stream().anyMatch(entry -> entry != null && sameBounds(entry, bounds)))
            return "ERROR: Esa construcción ya está incluida en la pool con otro nombre.";

        String label = findRoomLabel(player.serverLevel(), bounds);
        String category = inferRoomCategory(label);
        String display = label == null || label.isBlank() ? id.replace('_', ' ') : label;
        GeneralConfig.DungeonRoomPoolEntry entry = new GeneralConfig.DungeonRoomPoolEntry(
                id, display, category,
                bounds.min().getX(), bounds.min().getY(), bounds.min().getZ(),
                bounds.max().getX(), bounds.max().getY(), bounds.max().getZ(),
                weight);
        pool.add(entry);
        ConfigManager.saveGeneral();
        return "OK: Sala " + id + " añadida con peso " + formatRoomWeight(weight) + ".";
    }

    /**
     * Creates a new room entry around the player. The player stands near the centre of the
     * floor; Mx and Mn are placed at opposite lower/upper corners automatically.
     */
    public static String createCurrentMirrorRoom(ServerPlayer player, String requestedId,
                                                  int sizeX, int sizeY, int sizeZ, double weight) {
        if (player == null || !player.serverLevel().dimension().equals(MIRROR_MINES))
            return "ERROR: Debes estar en la dimensión Mirror para crear una sala.";
        if (requestedId == null || !requestedId.matches("[A-Za-z0-9_-]{1,48}"))
            return "ERROR: El nombre debe tener entre 1 y 48 caracteres y solo puede contener letras, números, guion o guion bajo.";
        if (sizeX < 11 || sizeX > 31 || sizeY < 7 || sizeY > 32 || sizeZ < 11 || sizeZ > 31)
            return "ERROR: Tamaños permitidos: X 11–31, Y 7–32 y Z 11–31 bloques.";
        if (!validRoomWeight(weight))
            return "ERROR: El peso debe ser un número entre 0 y 1.000.000.000.";

        String id = requestedId.toLowerCase(Locale.ROOT);
        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        if (pool.stream().anyMatch(entry -> entry != null && entry.id.equalsIgnoreCase(id)))
            return "ERROR: Ya existe una sala con el nombre " + id + ". Usa otro nombre.";
        
        ServerLevel world = player.serverLevel();
        BlockPos playerPos = player.blockPosition();
        int minX = playerPos.getX() - sizeX / 2;
        int minY = playerPos.getY() - 1;
        int minZ = playerPos.getZ() - sizeZ / 2;
        BlockPos min = new BlockPos(minX, minY, minZ);
        BlockPos max = min.offset(sizeX - 1, sizeY - 1, sizeZ - 1);
        if (min.getY() < world.getMinBuildHeight() || max.getY() >= world.getMaxBuildHeight())
            return "ERROR: La altura de la sala queda fuera de los límites de construcción del mundo.";

        for (GeneralConfig.DungeonRoomPoolEntry entry : pool) {
            if (entry == null) continue;
            boolean overlaps = min.getX() <= entry.maxX && max.getX() >= entry.minX
                    && min.getY() <= entry.maxY && max.getY() >= entry.minY
                    && min.getZ() <= entry.maxZ && max.getZ() >= entry.minZ;
            if (overlaps)
                return "ERROR: El volumen calculado se solapa con la sala registrada " + entry.id
                        + ". Aléjate de las plantillas existentes y vuelve a intentarlo.";
        }

        world.setBlock(min, MiModMod.MX_MARKER.defaultBlockState(), 3);
        world.setBlock(max, MiModMod.MN_MARKER.defaultBlockState(), 3);
        GeneralConfig.DungeonRoomPoolEntry entry = new GeneralConfig.DungeonRoomPoolEntry(
                id, id.replace('_', ' '), "custom",
                min.getX(), min.getY(), min.getZ(),
                max.getX(), max.getY(), max.getZ(), weight);
        pool.add(entry);
        ConfigManager.saveGeneral();
        return "OK: Sala " + id + " creada y añadida a la pool. Límites Mx " + min.toShortString()
                + " y Mn " + max.toShortString() + "; tamaño " + sizeX + "×" + sizeY + "×" + sizeZ
                + "; peso " + formatRoomWeight(weight) + ".";
    }

    private static boolean validRoomWeight(double weight) {
        return Double.isFinite(weight) && weight >= 0.0 && weight <= 1_000_000_000.0;
    }

    private static String formatRoomWeight(double weight) {
        return String.format(Locale.ROOT, "%.2f", weight);
    }

    /** Resolves a registered room from the markers surrounding the player's current position. */
    private static GeneralConfig.DungeonRoomPoolEntry currentMirrorRoomEntry(ServerPlayer player) {
        if (player == null || !player.serverLevel().dimension().equals(MIRROR_MINES)) return null;
        RoomBounds bounds = findCurrentMarkedRoom(player);
        if (bounds == null) return null;
        return getDungeonRoomPool().stream()
                .filter(entry -> entry != null && sameBounds(entry, bounds))
                .findFirst()
                .orElseGet(() -> closestRoomEntry(bounds));
    }

    public static String describeCurrentMirrorRoomEdit(ServerPlayer player) {
        GeneralConfig.DungeonRoomPoolEntry entry = currentMirrorRoomEntry(player);
        if (entry == null) return "ERROR: Colócate dentro de una sala registrada del Mirror.";
        return "OK: Sala seleccionada: " + entry.id + ". Opciones: /dm dungeon mines mirror room edit rename <nuevo_nombre>"
                + " o /dm dungeon mines mirror room edit chance <peso>.";
    }

    public static String describeMirrorRoomEdit(String roomId) {
        GeneralConfig.DungeonRoomPoolEntry entry = getDungeonRoomPool().stream()
                .filter(candidate -> candidate != null && candidate.id.equalsIgnoreCase(roomId))
                .findFirst().orElse(null);
        if (entry == null) return "ERROR: No existe una sala llamada " + roomId + ".";
        return "OK: Sala seleccionada: " + entry.id + ". Opciones: /dm dungeon mines mirror room edit "
                + entry.id + " rename <nuevo_nombre> o /dm dungeon mines mirror room edit "
                + entry.id + " chance <peso>.";
    }

    private static boolean roomIdInUse(List<GeneralConfig.DungeonRoomPoolEntry> pool,
                                        String requestedId,
                                        GeneralConfig.DungeonRoomPoolEntry excluded) {
        for (GeneralConfig.DungeonRoomPoolEntry entry : pool) {
            if (entry != null && entry != excluded && entry.id.equalsIgnoreCase(requestedId)) return true;
        }
        return false;
    }

    public static String renameCurrentMirrorRoom(ServerPlayer player, String requestedName) {
        GeneralConfig.DungeonRoomPoolEntry entry = currentMirrorRoomEntry(player);
        if (entry == null) return "ERROR: Colócate dentro de una sala registrada del Mirror.";
        return renameRoomEntry(entry, requestedName);
    }

    public static String renameMirrorRoom(String roomId, String requestedName) {
        GeneralConfig.DungeonRoomPoolEntry entry = getDungeonRoomPool().stream()
                .filter(candidate -> candidate != null && candidate.id.equalsIgnoreCase(roomId))
                .findFirst().orElse(null);
        if (entry == null) return "ERROR: No existe una sala llamada " + roomId + ".";
        return renameRoomEntry(entry, requestedName);
    }

    private static String renameRoomEntry(GeneralConfig.DungeonRoomPoolEntry target, String requestedName) {
        if (requestedName == null || !requestedName.matches("[A-Za-z0-9_-]{1,48}"))
            return "ERROR: El nombre debe tener entre 1 y 48 caracteres y solo puede contener letras, números, guion o guion bajo.";
        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        String base = requestedName.toLowerCase(Locale.ROOT);
        String unique = base;
        if (roomIdInUse(pool, unique, target)) {
            int suffix = 1;
            do {
                unique = base + suffix++;
            } while (roomIdInUse(pool, unique, target));
        }
        String previous = target.id;
        target.id = unique;
        target.displayName = unique.replace('_', ' ');
        ConfigManager.saveGeneral();
        return unique.equals(base)
                ? "OK: Sala " + previous + " renombrada a " + unique + "."
                : "OK: El nombre ya existía; la sala " + previous + " se ha renombrado automáticamente a "
                        + unique + ".";
    }

    public static String setCurrentMirrorRoomWeight(ServerPlayer player, double weight) {
        GeneralConfig.DungeonRoomPoolEntry entry = currentMirrorRoomEntry(player);
        if (entry == null) return "ERROR: Colócate dentro de una sala registrada del Mirror.";
        if (!setRoomWeight(entry.id, weight))
            return "ERROR: Peso no válido o no puedes dejar todas las salas desactivadas.";
        return "OK: Peso de " + entry.id + " actualizado a " + formatRoomWeight(weight) + ".";
    }

    public static String setMirrorRoomWeight(String roomId, double weight) {
        if (!setRoomWeight(roomId, weight))
            return "ERROR: Sala desconocida, peso no válido o no puedes dejar todas las salas desactivadas.";
        return "OK: Peso de " + roomId + " actualizado a " + formatRoomWeight(weight) + ".";
    }

    /** Removes the room containing the player from the pool without deleting its Mirror blocks. */
    public static String removeCurrentMirrorRoom(ServerPlayer player) {
        GeneralConfig.DungeonRoomPoolEntry target = currentMirrorRoomEntry(player);
        if (target == null) return "ERROR: Colócate dentro de una sala registrada del Mirror.";
        return removeRoomPoolEntry(target);
    }

    /** Removes a named room from the pool, regardless of the player's current position. */
    public static String removeMirrorRoom(String requestedId) {
        if (requestedId == null || requestedId.isBlank())
            return "ERROR: Indica el nombre de la sala.";
        GeneralConfig.DungeonRoomPoolEntry target = getDungeonRoomPool().stream()
                .filter(entry -> entry != null && entry.id.equalsIgnoreCase(requestedId))
                .findFirst().orElse(null);
        if (target == null) return "ERROR: No existe una sala llamada " + requestedId + " en la pool.";
        return removeRoomPoolEntry(target);
    }

    private static String removeRoomPoolEntry(GeneralConfig.DungeonRoomPoolEntry target) {
        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        double otherPositive = pool.stream().filter(entry -> entry != target && entry.weight > 0)
                .mapToDouble(entry -> entry.weight).sum();
        if (target.weight > 0 && otherPositive <= 0)
            return "ERROR: No puedes quitar la última plantilla habilitada.";
        pool.remove(target);
        ConfigManager.saveGeneral();
        return "OK: Sala " + target.id + " retirada de la pool. Su construcción permanece en el Mirror.";
    }

    private static boolean sameBounds(GeneralConfig.DungeonRoomPoolEntry entry, RoomBounds bounds) {
        return entry.minX == bounds.min().getX() && entry.minY == bounds.min().getY()
                && entry.minZ == bounds.min().getZ() && entry.maxX == bounds.max().getX()
                && entry.maxY == bounds.max().getY() && entry.maxZ == bounds.max().getZ();
    }

    private static String builtinRoomId(RoomBounds bounds) {
        for (Room room : Room.values()) {
            if (room.min.equals(bounds.min()) && room.max.equals(bounds.max())) return room.id;
        }
        return null;
    }

    private static RoomBounds findCurrentMarkedRoom(ServerPlayer player) {
        if (!player.serverLevel().dimension().equals(MIRROR_MINES)) return null;
        BlockPos playerPos = player.blockPosition();
        ServerLevel world = player.serverLevel();
        BlockPos scanMin = playerPos.offset(-32, -32, -32);
        BlockPos scanMax = playerPos.offset(32, 32, 32);
        List<BlockPos> startCorners = new ArrayList<>();
        List<BlockPos> endCorners = new ArrayList<>();
        for (BlockPos cursor : BlockPos.betweenClosed(scanMin, scanMax)) {
            var state = world.getBlockState(cursor);
            if (state.is(MiModMod.MX_MARKER) || state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.GOLD_BLOCK))
                startCorners.add(cursor.immutable());
            else if (state.is(MiModMod.MN_MARKER) || state.is(Blocks.REDSTONE_BLOCK) || state.is(Blocks.DIAMOND_BLOCK))
                endCorners.add(cursor.immutable());
        }
        RoomBounds best = null;
        long bestVolume = Long.MAX_VALUE;
        for (BlockPos min : startCorners) {
            boolean legacyMin = world.getBlockState(min).is(Blocks.GOLD_BLOCK)
                    || world.getBlockState(min).is(Blocks.EMERALD_BLOCK);
            if (playerPos.getX() < min.getX() || playerPos.getY() < min.getY()
                    || playerPos.getZ() < min.getZ()) continue;
            for (BlockPos max : endCorners) {
                boolean legacyMax = world.getBlockState(max).is(Blocks.DIAMOND_BLOCK)
                        || world.getBlockState(max).is(Blocks.REDSTONE_BLOCK);
                // Do not mix a legacy marker with a new marker from a neighbouring template.
                if (legacyMin != legacyMax) continue;
                int width = max.getX() - min.getX() + 1;
                int height = max.getY() - min.getY() + 1;
                int length = max.getZ() - min.getZ() + 1;
                if (width < 11 || width > 31 || height < 7 || height > 32
                        || length < 11 || length > 31) continue;
                if (playerPos.getX() > max.getX() || playerPos.getY() > max.getY()
                        || playerPos.getZ() > max.getZ()) continue;
                long volume = (long) width * height * length;
                if (volume < bestVolume) {
                    best = new RoomBounds(min, max);
                    bestVolume = volume;
                }
            }
        }
        if (best != null) {
            // Migrate old player-created templates lazily without discarding their builds.
            migrateMarker(world, best.min(), true);
            migrateMarker(world, best.max(), false);
        }
        return best;
    }

    private static RoomBounds findRoomBoundsNear(ServerLevel world,
                                                        GeneralConfig.DungeonRoomPoolEntry entry) {
        BlockPos expectedMin = new BlockPos(entry.minX, entry.minY, entry.minZ);
        BlockPos expectedMax = new BlockPos(entry.maxX, entry.maxY, entry.maxZ);
        List<BlockPos> starts = new ArrayList<>();
        List<BlockPos> ends = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(expectedMin.offset(-32, -32, -32),
                expectedMin.offset(32, 32, 32))) {
            if (isMinMarker(world.getBlockState(pos))) starts.add(pos.immutable());
        }
        for (BlockPos pos : BlockPos.betweenClosed(expectedMax.offset(-32, -32, -32),
                expectedMax.offset(32, 32, 32))) {
            if (isMaxMarker(world.getBlockState(pos))) ends.add(pos.immutable());
        }
        RoomBounds best = null;
        long bestDistance = Long.MAX_VALUE;
        for (BlockPos min : starts) {
            boolean legacyMin = isLegacyMarker(world.getBlockState(min));
            for (BlockPos max : ends) {
                if (legacyMin != isLegacyMarker(world.getBlockState(max))) continue;
                int width = max.getX() - min.getX() + 1;
                int height = max.getY() - min.getY() + 1;
                int length = max.getZ() - min.getZ() + 1;
                if (width < 11 || width > 31 || height < 7 || height > 32
                        || length < 11 || length > 31) continue;
                long distance = markerDistanceSquared(min, expectedMin)
                        + markerDistanceSquared(max, expectedMax);
                if (distance < bestDistance) {
                    best = new RoomBounds(min, max);
                    bestDistance = distance;
                }
            }
        }
        return bestDistance <= 8192L ? best : null;
    }

    private static GeneralConfig.DungeonRoomPoolEntry closestRoomEntry(RoomBounds bounds) {
        return getDungeonRoomPool().stream()
                .filter(entry -> entry != null)
                .min(Comparator.comparingLong(entry ->
                        markerDistanceSquared(bounds.min(), new BlockPos(entry.minX, entry.minY, entry.minZ))
                        + markerDistanceSquared(bounds.max(), new BlockPos(entry.maxX, entry.maxY, entry.maxZ))))
                .filter(entry -> markerDistanceSquared(bounds.min(), new BlockPos(entry.minX, entry.minY, entry.minZ))
                        + markerDistanceSquared(bounds.max(), new BlockPos(entry.maxX, entry.maxY, entry.maxZ)) <= 8192L)
                .orElse(null);
    }

    private static void updateRoomBounds(GeneralConfig.DungeonRoomPoolEntry entry, RoomBounds bounds) {
        entry.minX = bounds.min().getX(); entry.minY = bounds.min().getY(); entry.minZ = bounds.min().getZ();
        entry.maxX = bounds.max().getX(); entry.maxY = bounds.max().getY(); entry.maxZ = bounds.max().getZ();
    }

    private static ServerLevel mirrorWorld() {
        return activeServer == null ? null : activeServer.getLevel(MIRROR_MINES);
    }

    public static String reloadCurrentMirrorRoom(ServerPlayer player) {
        if (player == null || !player.serverLevel().dimension().equals(MIRROR_MINES))
            return "ERROR: Debes estar dentro de una sala del Mirror.";
        RoomBounds bounds = findCurrentMarkedRoom(player);
        if (bounds == null) return "ERROR: No encuentro una pareja Mx/Mn válida alrededor de tu posición.";
        GeneralConfig.DungeonRoomPoolEntry entry = getDungeonRoomPool().stream()
                .filter(candidate -> candidate != null && sameBounds(candidate, bounds))
                .findFirst().orElseGet(() -> closestRoomEntry(bounds));
        if (entry == null) return "ERROR: La sala está marcada, pero no coincide con ninguna sala registrada. Usa /dm dungeon mines mirror room <id> reload.";
        updateRoomBounds(entry, bounds);
        ConfigManager.saveGeneral();
        return "OK: Sala " + entry.id + " recargada. Nuevo tamaño: "
                + (bounds.max().getX() - bounds.min().getX() + 1) + "×"
                + (bounds.max().getY() - bounds.min().getY() + 1) + "×"
                + (bounds.max().getZ() - bounds.min().getZ() + 1) + ".";
    }

    public static String reloadMirrorRoom(String requestedId) {
        GeneralConfig.DungeonRoomPoolEntry entry = getDungeonRoomPool().stream()
                .filter(candidate -> candidate != null && candidate.id.equalsIgnoreCase(requestedId))
                .findFirst().orElse(null);
        if (entry == null) return "ERROR: No existe una sala llamada " + requestedId + ".";
        ServerLevel mirror = mirrorWorld();
        if (mirror == null) return "ERROR: No se encontró la dimensión Mirror.";
        RoomBounds bounds = findRoomBoundsNear(mirror, entry);
        if (bounds == null) return "ERROR: No se encontraron marcadores Mx/Mn válidos cerca de " + entry.id + ".";
        updateRoomBounds(entry, bounds);
        ConfigManager.saveGeneral();
        return "OK: Sala " + entry.id + " redimensionada a "
                + (bounds.max().getX() - bounds.min().getX() + 1) + "×"
                + (bounds.max().getY() - bounds.min().getY() + 1) + "×"
                + (bounds.max().getZ() - bounds.min().getZ() + 1) + ".";
    }

    public static String reloadAllMirrorRooms() {
        ServerLevel mirror = mirrorWorld();
        if (mirror == null) return "ERROR: No se encontró la dimensión Mirror.";
        List<GeneralConfig.DungeonRoomPoolEntry> pool = getDungeonRoomPool();
        int updated = 0;
        for (GeneralConfig.DungeonRoomPoolEntry entry : pool) {
            if (entry == null) continue;
            RoomBounds bounds = findRoomBoundsNear(mirror, entry);
            if (bounds == null) continue;
            updateRoomBounds(entry, bounds);
            updated++;
        }
        ConfigManager.saveGeneral();
        return updated > 0 ? "OK: Recargadas " + updated + " de " + pool.size() + " salas."
                : "ERROR: No se encontró ninguna sala con Mx/Mn válidos.";
    }

    private static String findRoomLabel(ServerLevel world, RoomBounds bounds) {
        AABB box = new AABB(bounds.min().getX(), bounds.min().getY() - 2, bounds.min().getZ(),
                bounds.max().getX() + 1, bounds.max().getY() + 5, bounds.max().getZ() + 1);
        for (ArmorStand stand : world.getEntitiesOfClass(ArmorStand.class, box)) {
            if (stand.getCustomName() == null) continue;
            String name = stand.getCustomName().getString();
            return name.replace(" · PLANTILLA EDITABLE", "").trim();
        }
        return null;
    }

    private static String inferRoomCategory(String label) {
        if (label == null) return "custom";
        String lower = label.toLowerCase(Locale.ROOT);
        if (lower.contains("enem") || lower.contains("enemy")) return "enemy";
        if (lower.contains("cruce") || lower.contains("cross")) return "crossroads";
        if (lower.contains("pasillo") || lower.contains("corridor")) return "corridor";
        if (lower.contains("parkour")) return "parkour";
        if (lower.contains("mineral") || lower.contains("ore") || lower.contains("mina")) return "ore";
        return "custom";
    }

    private record RoomBounds(BlockPos min, BlockPos max) {}

    public static void setAdventureMode(MinecraftServer server, boolean enabled) {
        ConfigManager.general().dungeonForceAdventureMode = enabled;
        ConfigManager.saveGeneral();
        ServerLevel dungeon = server.getLevel(DUNGEONS);
        if (dungeon != null) for (ServerPlayer player : dungeon.players()) {
            if (enabled) forceAdventure(player); else restorePlayerMode(player);
        }
    }

    private static void forceAdventure(ServerPlayer player) {
        PREVIOUS_MODES.putIfAbsent(player.getUUID(), player.gameMode.getGameModeForPlayer());
        player.setGameMode(GameType.ADVENTURE);
    }

    private static void restorePlayerMode(ServerPlayer player) {
        GameType previous = PREVIOUS_MODES.remove(player.getUUID());
        if (previous != null) player.setGameMode(previous);
    }

    /**
     * Closes every active expedition, or only expeditions of the requested dungeon type.
     * Players in a closing expedition are returned to its surface entrance before the area is cleared.
     *
     * @return the number of instances closed; -1 when the requested dungeon is unsupported.
     */
    public static int closeDungeons(MinecraftServer server, String dungeonId) {
        if (dungeonId != null && !isSupportedDungeon(dungeonId)) return -1;

        ServerLevel dungeon = server.getLevel(DUNGEONS);
        int closed = 0;
        Iterator<Instance> iterator = INSTANCES.values().iterator();
        while (iterator.hasNext()) {
            Instance instance = iterator.next();
            if (dungeonId != null && !dungeonId.equalsIgnoreCase(instance.dungeonType)) continue;

            if (dungeon != null) {
                AABB area = new AABB(instance.x - 105.0, dungeon.getMinBuildHeight(), instance.z - 132.0,
                        instance.x + 106.0, dungeon.getMaxBuildHeight(), instance.z + 133.0);
                for (ServerPlayer player : new ArrayList<>(dungeon.players())) {
                    if (!area.contains(player.position())) continue;
                    ServerLevel returnWorld = server.getLevel(instance.originDimension);
                    if (returnWorld == null) returnWorld = server.overworld();
                    BlockPos returnPos = instance.customGate
                            ? findCustomGateExit(returnWorld, instance)
                            : instance.origin.offset(1, 0, 3);
                    player.teleportTo(returnWorld, returnPos.getX() + 0.5, returnPos.getY(),
                            returnPos.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot());
                    restorePlayerMode(player);
                }
            }

            removeGate(server, instance);
            if (dungeon != null && instance.started) clearArea(dungeon, instance);
            iterator.remove();
            closed++;
        }

        if (closed > 0) saveInstances(server);
        return closed;
    }

    private static void removeGate(MinecraftServer server, Instance in) {
        ServerLevel origin = server.getLevel(in.originDimension);
        if (origin != null) {
            if (in.customGate) {
                int width = in.gateMaxX - in.gateMinX + 1;
                int height = in.gateMaxY - in.gateMinY + 1;
                int length = in.gateMaxZ - in.gateMinZ + 1;
                for (int x = 0; x < width; x++)
                    for (int y = 0; y < height; y++)
                        for (int z = 0; z < length; z++) {
                            BlockPos pos = in.origin.offset(x, y, z);
                            GATE_LINKS.remove(key(origin, pos));
                            origin.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                        }
            } else {
                for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
                    BlockPos p = in.origin.offset(dx, dy, 0);
                    origin.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    GATE_LINKS.remove(key(origin, p));
                }
                for (int dx = -2; dx <= 3; dx++) {
                    for (int dy = 0; dy <= 4; dy++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            BlockPos p = in.origin.offset(dx, dy, dz);
                            if (isPortalFrameBlock(origin.getBlockState(p)))
                                origin.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
            }
            if (in.labelUuid != null) {
                Entity label = origin.getEntity(in.labelUuid);
                if (label != null) label.discard();
            }
        }
        ServerLevel dungeon = server.getLevel(DUNGEONS);
        if (dungeon != null) {
            if (in.exitGates.isEmpty()) {
                removeExitGate(dungeon, new ExitGate(new BlockPos(in.x - 1, 69, in.z - 20), true));
            } else {
                for (ExitGate gate : in.exitGates) removeExitGate(dungeon, gate);
            }
        }
    }

    private static boolean isPortalFrameBlock(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(MiModMod.DUNGEON_FRAME)
                || state.is(MiModMod.DUNGEON_FRAME_CAP)
                || state.is(MiModMod.DUNGEON_FRAME_GOLD)
                || state.is(MiModMod.DUNGEON_FRAME_ANDESITE)
                || state.is(MiModMod.DUNGEON_FRAME_COPPER);
    }

    private static void placeRoomSpawnProof(ServerLevel world, RoomPlacement room) {
        var light = Blocks.LIGHT.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 15);
        for (int x = 0; x < room.width(); x++)
            for (int z = 0; z < room.length(); z++)
                world.setBlock(room.origin().offset(x, room.height(), z), light, 3);
    }

    /**
     * Finds the highest motion-blocking block in the generated footprint and places a
     * continuous glowstone ceiling one block above it. This includes corridors and empty
     * gaps between the selected room templates.
     */
    private static void placeDungeonRoof(ServerLevel world, int minX, int minZ, int width, int length) {
        int maxX = minX + width - 1;
        int maxZ = minZ + length - 1;
        int roofY = world.getMinBuildHeight();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                int surfaceY = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (surfaceY > world.getMinBuildHeight() + 1) roofY = Math.max(roofY, surfaceY);
            }
        }
        if (roofY <= world.getMinBuildHeight() + 1 || roofY >= world.getMaxBuildHeight()) {
            MiModMod.LOGGER.warn("[mi_mod] skipped Mines roof: no safe ceiling height in {}..{}",
                    world.getMinBuildHeight(), world.getMaxBuildHeight());
            return;
        }

        // If a mostly complete glowstone roof already exists, repair holes at the same Y
        // instead of stacking another roof above it every time a saved dungeon is restored.
        long area = (long) width * length;
        long existingGlowstone = 0L;
        for (int x = minX; x <= maxX; x++)
            for (int z = minZ; z <= maxZ; z++)
                if (world.getBlockState(new BlockPos(x, roofY - 1, z)).is(Blocks.GLOWSTONE))
                    existingGlowstone++;
        if (existingGlowstone * 4L >= area * 3L) roofY--;

        BlockState roof = Blocks.GLOWSTONE.defaultBlockState();
        for (int x = minX; x <= maxX; x++)
            for (int z = minZ; z <= maxZ; z++)
                world.setBlock(new BlockPos(x, roofY, z), roof, 3);
        MiModMod.LOGGER.info("[mi_mod] placed Mines glowstone roof at Y={} across X={}..{}, Z={}..{}",
                roofY, minX, maxX, minZ, maxZ);
    }

    /** Repairs the roof of a dungeon saved by an older mod version. */
    private static void repairExistingDungeonRoof(ServerLevel world, Instance instance) {
        int searchMinX = instance.x - 105;
        int searchMaxX = instance.x + 105;
        int searchMinZ = instance.z - 132;
        int searchMaxZ = instance.z + 132;
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int x = searchMinX; x <= searchMaxX; x++) {
            for (int z = searchMinZ; z <= searchMaxZ; z++) {
                int surfaceY = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (surfaceY <= 60) continue;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
            }
        }
        if (minX != Integer.MAX_VALUE)
            placeDungeonRoof(world, minX, minZ, maxX - minX + 1, maxZ - minZ + 1);
    }

    private static void clearArea(ServerLevel world, Instance in) {
        // The layout reserves this complete footprint, even if a generated dungeon uses less
        // than the maximum room count. Clear leftovers across the full height so item drops
        // that fell below the floor or were thrown onto the roof cannot survive a reset.
        AABB cleanupBounds = new AABB(
                in.x - 105, world.getMinBuildHeight(), in.z - 132,
                in.x + 106, world.getMaxBuildHeight(), in.z + 133);

        // Block replacement alone does not remove dropped items, old mobs, XP or projectiles.
        // Remove every non-player entity in this instance's reserved area before rebuilding it.
        List<Entity> leftoverEntities = world.getEntitiesOfClass(
                Entity.class, cleanupBounds, entity -> !(entity instanceof Player));
        for (Entity entity : leftoverEntities) entity.discard();
        if (!leftoverEntities.isEmpty()) {
            MiModMod.LOGGER.debug("[mi_mod] cleared {} leftover entities from dungeon slot ({}, {})",
                    leftoverEntities.size(), in.x, in.z);
        }

        // Covers the largest supported 4x5 layout (31-block rooms + 22-block corridors).
        for (int x = in.x - 105; x <= in.x + 105; x++)
            for (int z = in.z - 132; z <= in.z + 132; z++)
                for (int y = 60; y <= 90; y++)
                    world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
    }

    private static String key(ServerLevel world, BlockPos pos) { return world.dimension().location() + "|" + pos.asLong(); }

    private static void saveInstances(MinecraftServer server) {
        try {
            if (persistencePath == null) persistencePath = server.getWorldPath(LevelResource.ROOT).resolve("mi_mod/dungeons.json");
            Files.createDirectories(persistencePath.getParent());
            List<SavedInstance> saved = new ArrayList<>();
            for (Instance i : INSTANCES.values()) {
                SavedInstance s = new SavedInstance();
                s.id=i.id.toString(); s.dimension=i.originDimension.location().toString();
                s.owner = i.ownerUuid == null ? "" : i.ownerUuid.toString();
                s.x=i.origin.getX(); s.y=i.origin.getY(); s.z=i.origin.getZ();
                s.slotX=i.x; s.slotZ=i.z; s.name=i.name; s.difficulty=i.difficulty;
                s.label=i.labelUuid == null ? "" : i.labelUuid.toString(); s.started=i.started;
                s.source=i.source.name(); s.dungeonType=i.dungeonType;
                s.customGate = i.customGate;
                s.gateMinX = i.gateMinX; s.gateMinY = i.gateMinY; s.gateMinZ = i.gateMinZ;
                s.gateMaxX = i.gateMaxX; s.gateMaxY = i.gateMaxY; s.gateMaxZ = i.gateMaxZ;
                s.gateTriggerBlock = i.gateTriggerBlock;
                s.emptySinceGameTime=i.emptySinceGameTime;
                s.createdAtGameTime = i.createdAtGameTime;
                s.hasSpawnPoint = true;
                s.spawnX = i.spawnPoint.getX();
                s.spawnY = i.spawnPoint.getY();
                s.spawnZ = i.spawnPoint.getZ();
                s.exits = new ArrayList<>();
                for (ExitGate gate : i.exitGates) {
                    SavedExit exit = new SavedExit();
                    exit.x = gate.base().getX();
                    exit.y = gate.base().getY();
                    exit.z = gate.base().getZ();
                    exit.spansX = gate.spansX();
                    s.exits.add(exit);
                }
                saved.add(s);
            }
            Files.writeString(persistencePath, GSON.toJson(saved));
        } catch (Exception e) { MiModMod.LOGGER.error("[mi_mod] could not save dungeon instances", e); }
    }

    private static void restoreInstances(MinecraftServer server) {
        if (persistencePath == null || !Files.exists(persistencePath)) return;
        try {
            SavedInstance[] saved = GSON.fromJson(Files.readString(persistencePath), SavedInstance[].class);
            if (saved == null) return;
            for (SavedInstance s : saved) {
                ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
                        net.minecraft.resources.ResourceLocation.parse(s.dimension));
                Instance i = new Instance(UUID.fromString(s.id), dimension, new BlockPos(s.x,s.y,s.z),
                        s.slotX,s.slotZ,s.name,s.difficulty);
                if (s.label != null && !s.label.isBlank()) i.labelUuid=UUID.fromString(s.label);
                if (s.owner != null && !s.owner.isBlank()) i.ownerUuid=UUID.fromString(s.owner);
                i.dungeonType = s.dungeonType == null || s.dungeonType.isBlank()
                        ? "mines" : s.dungeonType.toLowerCase(Locale.ROOT);
                try {
                    i.source = s.source == null || s.source.isBlank()
                            ? PortalSource.TIME : PortalSource.valueOf(s.source.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ignored) {
                    i.source = PortalSource.TIME;
                }
                if (s.hasSpawnPoint) i.spawnPoint = new BlockPos(s.spawnX, s.spawnY, s.spawnZ);
                i.emptySinceGameTime=s.emptySinceGameTime;
                i.createdAtGameTime=s.createdAtGameTime;
                i.started=s.started;
                i.customGate=s.customGate;
                i.gateMinX=s.gateMinX; i.gateMinY=s.gateMinY; i.gateMinZ=s.gateMinZ;
                i.gateMaxX=s.gateMaxX; i.gateMaxY=s.gateMaxY; i.gateMaxZ=s.gateMaxZ;
                i.gateTriggerBlock=s.gateTriggerBlock == null ? "" : s.gateTriggerBlock;
                INSTANCES.put(i.id,i);
                ServerLevel origin=server.getLevel(dimension);
                if(origin!=null) {
                    if (i.createdAtGameTime < 0L) i.createdAtGameTime = origin.getGameTime();
                    if (i.customGate) placeGate(origin, i.origin, i);
                    else placeGate(origin,i.origin,i.id);
                }
                if (i.started) {
                    ServerLevel dungeon = server.getLevel(DUNGEONS);
                    if (dungeon != null) {
                        if (s.exits != null && !s.exits.isEmpty()) {
                            for (SavedExit savedExit : s.exits) {
                                ExitGate gate = new ExitGate(
                                        new BlockPos(savedExit.x, savedExit.y, savedExit.z),
                                        savedExit.spansX);
                                i.exitGates.add(gate);
                                placeExitGate(dungeon, i.id, gate);
                            }
                        } else {
                            // Backward compatibility with worlds saved before multiple exits existed.
                            ExitGate legacyExit = new ExitGate(new BlockPos(i.x - 1, 69, i.z - 20), true);
                            i.exitGates.add(legacyExit);
                            placeExitGate(dungeon, i.id, legacyExit);
                        }
                        repairExistingDungeonRoof(dungeon, i);
                    }
                }
                nextSlot=Math.max(nextSlot, s.slotX/112+1);
            }
            saveInstances(server);
        } catch (Exception e) { MiModMod.LOGGER.error("[mi_mod] could not restore dungeon instances", e); }
    }

    private enum PortalSource { TIME, ITEM, ADMIN }

    private static final class SavedInstance {
        String id, dimension, name, difficulty, label, owner, source, dungeonType;
        boolean customGate;
        int gateMinX, gateMinY, gateMinZ, gateMaxX, gateMaxY, gateMaxZ;
        String gateTriggerBlock;
        int x,y,z,slotX,slotZ;
        int spawnX, spawnY, spawnZ;
        boolean hasSpawnPoint;
        boolean started;
        long createdAtGameTime = -1L;
        long emptySinceGameTime = -1L;
        List<SavedExit> exits;
    }
    private static final class SavedExit {
        int x, y, z;
        boolean spansX;
    }
    private record ExitGate(BlockPos base, boolean spansX) {}
    private record RoomEdge(int first, int second, RoomSide firstSide) {
        boolean contains(int index) { return first == index || second == index; }
        int other(int index) { return first == index ? second : first; }
        RoomSide sideFrom(int index) { return first == index ? firstSide : firstSide.opposite(); }
    }
    private enum RoomSide {
        NORTH, EAST, SOUTH, WEST;
        RoomSide opposite() {
            return switch (this) {
                case NORTH -> SOUTH;
                case EAST -> WEST;
                case SOUTH -> NORTH;
                case WEST -> EAST;
            };
        }
    }
    private record ReturnPoint(ResourceKey<Level> dimension, BlockPos pos, float yaw, float pitch) {}
    private static final class Instance {
        final UUID id;
        final ResourceKey<Level> originDimension;
        final BlockPos origin;
        final int x,z;
        final String name,difficulty;
        final List<ExitGate> exitGates = new ArrayList<>();
        BlockPos spawnPoint;
        UUID labelUuid;
        UUID ownerUuid;
        PortalSource source = PortalSource.TIME;
        String dungeonType = "mines";
        boolean started;
        boolean customGate;
        int gateMinX, gateMinY, gateMinZ, gateMaxX, gateMaxY, gateMaxZ;
        String gateTriggerBlock = "";
        long createdAtGameTime = -1L;
        long emptySinceGameTime = -1L;
        Instance(UUID id, ResourceKey<Level> dim, BlockPos origin, int x, int z, String name, String difficulty) {
            this.id=id; this.originDimension=dim; this.origin=origin; this.x=x; this.z=z; this.name=name; this.difficulty=difficulty;
            this.spawnPoint = new BlockPos(x, 69, z);
        }
    }

    public static int activeCount() { return INSTANCES.size(); }

    public static double spawnChance() {
        return spawnChance("mines");
    }

    public static double spawnChance(String dungeonId) {
        String key = dungeonId == null ? "" : dungeonId.toLowerCase(Locale.ROOT);
        return ConfigManager.general().dungeonSpawnChancePercents.getOrDefault(key, 25.0);
    }

    public static boolean setSpawnChance(String dungeonId, double value) {
        if (!isSupportedDungeon(dungeonId) || !Double.isFinite(value) || value < 0.0 || value > 100.0)
            return false;
        ConfigManager.general().dungeonSpawnChancePercents.put(
                dungeonId.toLowerCase(Locale.ROOT), value);
        ConfigManager.saveGeneral();
        return true;
    }

    public static void setSpawnChance(double value) {
        setSpawnChance("mines", value);
    }

    public static int spawnRateMinutes(String dungeonId) {
        String key = dungeonId == null ? "" : dungeonId.toLowerCase(Locale.ROOT);
        return Math.max(1, Math.min(1440,
                ConfigManager.general().dungeonSpawnRatesMinutes.getOrDefault(key, 10)));
    }

    public static boolean setSpawnRateMinutes(String dungeonId, int minutes) {
        if (!isSupportedDungeon(dungeonId) || minutes < 1 || minutes > 1440) return false;
        ConfigManager.general().dungeonSpawnRatesMinutes.put(
                dungeonId.toLowerCase(Locale.ROOT), minutes);
        ConfigManager.saveGeneral();
        return true;
    }

    public static boolean adventureEnabled() { return ConfigManager.general().dungeonForceAdventureMode; }
    public static void setMineDifficulty(double health,double damage,double speed,int mobCount) {
        var g=ConfigManager.general();
        g.dungeonMineHealthMultiplier=health; g.dungeonMineDamageMultiplier=damage;
        g.dungeonMineSpeedMultiplier=speed; g.dungeonMineMobCount=mobCount;
        ConfigManager.saveGeneral();
    }
    public static String mineDifficulty() {
        var g=ConfigManager.general();
        return "Minas · vida x"+g.dungeonMineHealthMultiplier+" · daño x"+g.dungeonMineDamageMultiplier
                +" · velocidad x"+g.dungeonMineSpeedMultiplier+" · grupos x"+g.dungeonMineMobCount;
    }
}
