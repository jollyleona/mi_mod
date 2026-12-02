package com.nocodecrafter.mi_mod.dungeon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.config.GeneralConfig;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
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
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static long tickCounter;
    private static int nextSlot;
    private static Path persistencePath;

    private DungeonManager() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(DungeonManager::tick);
        ServerLifecycleEvents.SERVER_STARTED.register(DungeonManager::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(DungeonManager::saveInstances);
        MiModMod.LOGGER.info("[mi_mod] dungeon and mine mirror systems initialized");
    }

    private static void onServerStarted(MinecraftServer server) {
        persistencePath = server.getWorldPath(LevelResource.ROOT).resolve("mi_mod/dungeons.json");
        restoreInstances(server);
        ServerLevel mirror = server.getLevel(MIRROR_MINES);
        if (mirror != null) buildMirrorTemplatesIfMissing(mirror);
        else MiModMod.LOGGER.error("[mi_mod] missing dimension mi_mod:mirror_mines");
    }

    private static void tick(MinecraftServer server) {
        tickCounter++;
        for (UUID id : new ArrayList<>(PREVIOUS_MODES.keySet())) {
            ServerPlayer tracked = server.getPlayerList().getPlayer(id);
            if (tracked == null) PREVIOUS_MODES.remove(id);
            else if (!tracked.serverLevel().dimension().equals(DUNGEONS)) restorePlayerMode(tracked);
        }
        if (tickCounter % 12000L == 0L && ConfigManager.general().dungeonRandomSpawnEnabled
                && RANDOM.nextDouble() * 100.0 < ConfigManager.general().dungeonRandomSpawnChancePercent
                && INSTANCES.size() < Math.max(1, ConfigManager.general().dungeonMaxActive)) {
            BlockPos origin = randomSurfacePosition(server.overworld());
            if (origin != null) createGate(server.overworld(), origin, true);
        }
        Iterator<Instance> iterator = INSTANCES.values().iterator();
        boolean changed = false;
        while (iterator.hasNext()) {
            Instance instance = iterator.next();
            if (!instance.started) continue;
            ServerLevel dungeonWorld = server.getLevel(DUNGEONS);
            if (dungeonWorld == null) continue;
            AABB area = new AABB(instance.x - 42, 0, instance.z - 42, instance.x + 42, 320, instance.z + 42);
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
    }

    private static BlockPos randomSurfacePosition(ServerLevel world) {
        BlockPos spawn = world.getSharedSpawnPos();
        for (int attempt = 0; attempt < 30; attempt++) {
            int x = spawn.getX() + RANDOM.nextInt(2401) - 1200;
            int z = spawn.getZ() + RANDOM.nextInt(2401) - 1200;
            int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y > world.getMinBuildHeight() + 2 && world.getBlockState(new BlockPos(x, y - 1, z)).isSolid())
                return new BlockPos(x, y, z);
        }
        return null;
    }

    public static boolean createSummonedGate(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel world) || !world.dimension().equals(Level.OVERWORLD)) return false;
        if (INSTANCES.size() >= Math.max(1, ConfigManager.general().dungeonMaxActive)) return false;
        return createGate(world, pos, false);
    }

    private static boolean createGate(ServerLevel world, BlockPos base, boolean random) {
        MinecraftServer server = world.getServer();
        if (server.getLevel(DUNGEONS) == null) return false;
        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++)
            if (!world.getBlockState(base.offset(dx, dy, 0)).canBeReplaced()) return false;
        int stage = Math.max(0, ProgressionManager.currentIndex(server));
        String stageName = ConfigManager.levels().get(Math.min(stage, ConfigManager.levels().size() - 1)).name;
        UUID id = UUID.randomUUID();
        Instance instance = new Instance(id, world.dimension(), base.immutable(), nextSlot++ * 112, 0,
                "Mina Abandonada", "Minas");
        INSTANCES.put(id, instance);
        placeGate(world, base, id);
        ArmorStand label = new ArmorStand(EntityType.ARMOR_STAND, world);
        label.setPos(base.getX() + 0.5, base.getY() + 3.15, base.getZ() + 0.5);
        label.setInvisible(true);
        label.setNoGravity(true);
        label.setCustomNameVisible(true);
        label.setCustomName(Component.literal("Mina Abandonada · " + instance.difficulty)
                .withStyle(ChatFormatting.GOLD));
        world.addFreshEntity(label);
        instance.labelUuid = label.getUUID();
        if (random) world.players().forEach(p -> p.displayClientMessage(
                Component.literal("Ha aparecido una entrada a la Mina Abandonada.").withStyle(ChatFormatting.GOLD), true));
        saveInstances(server);
        return true;
    }

    private static void placeGate(ServerLevel world, BlockPos base, UUID id) {
        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
            BlockPos p = base.offset(dx, dy, 0);
            world.setBlock(p, MiModMod.DUNGEON_GATE.defaultBlockState(), 3);
            GATE_LINKS.put(key(world, p), id);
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
            if (originWorld != null) player.teleportTo(originWorld, instance.origin.getX() + 1.5,
                    instance.origin.getY(), instance.origin.getZ() + 1.5, Set.of(), player.getYRot(), player.getXRot());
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
        player.teleportTo(dungeon, instance.x + 0.5, 70.0, instance.z + 0.5,
                Set.of(), player.getYRot(), player.getXRot());
        player.displayClientMessage(Component.literal("Expedición: Mina Abandonada · dificultad propia de Minas")
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static void buildDungeon(MinecraftServer server, ServerLevel target, Instance in) {
        ServerLevel mirror = server.getLevel(MIRROR_MINES);
        if (mirror == null) return;
        clearArea(target, in);
        // Hybrid layout: a hand-built crossroads hub, four copied rooms and procedural connecting tunnels.
        copyRoom(mirror, target, Room.ORE, new BlockPos(in.x - 7, 68, in.z - 29));
        copyRoom(mirror, target, Room.ENEMY, new BlockPos(in.x - 7, 68, in.z + 15));
        copyRoom(mirror, target, Room.PARKOUR, new BlockPos(in.x - 29, 68, in.z - 7));
        copyRoom(mirror, target, Room.CORRIDOR, new BlockPos(in.x + 15, 68, in.z - 7));
        copyRoom(mirror, target, Room.CROSSROADS, new BlockPos(in.x - 7, 68, in.z - 7));
        // Ensure every room can connect to more than one route, even when a template has solid walls.
        openRoomExits(target, in.x - 7, in.z - 29);
        openRoomExits(target, in.x - 7, in.z + 15);
        openRoomExits(target, in.x - 29, in.z - 7);
        openRoomExits(target, in.x + 15, in.z - 7);
        openRoomExits(target, in.x - 7, in.z - 7);
        // Spokes connect each outer room to the central crossroads.
        buildConnector(target, in.x - 3, 68, in.z - 14, true);
        buildConnector(target, in.x - 3, 68, in.z + 7, true);
        buildConnector(target, in.x - 14, 68, in.z - 3, false);
        buildConnector(target, in.x + 7, 68, in.z - 3, false);
        // A perimeter loop links the four outer rooms, creating alternative routes instead of dead ends.
        buildTunnelSegment(target, in.x + 7, in.z - 22, in.x + 22, in.z - 22);
        buildTunnelSegment(target, in.x + 22, in.z - 22, in.x + 22, in.z - 7);
        buildTunnelSegment(target, in.x + 22, in.z + 7, in.x + 22, in.z + 22);
        buildTunnelSegment(target, in.x + 22, in.z + 22, in.x + 7, in.z + 22);
        buildTunnelSegment(target, in.x - 7, in.z + 22, in.x - 22, in.z + 22);
        buildTunnelSegment(target, in.x - 22, in.z + 22, in.x - 22, in.z + 7);
        buildTunnelSegment(target, in.x - 22, in.z - 7, in.x - 22, in.z - 22);
        buildTunnelSegment(target, in.x - 22, in.z - 22, in.x - 7, in.z - 22);
        spawnMineEnemies(target, in);
        BlockPos exit = new BlockPos(in.x - 1, 69, in.z - 20);
        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
            BlockPos p = exit.offset(dx, dy, 0);
            target.setBlock(p, MiModMod.DUNGEON_GATE.defaultBlockState(), 3);
            GATE_LINKS.put(key(target, p), in.id);
        }
    }

    private static void openRoomExits(ServerLevel world, int minX, int minZ) {
        int centerX = minX + 7, centerZ = minZ + 7;
        for (int offset = -3; offset <= 3; offset++) {
            for (int y = 69; y <= 72; y++) {
                world.setBlock(new BlockPos(centerX + offset, y, minZ), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(centerX + offset, y, minZ + 14), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(minX, y, centerZ + offset), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(minX + 14, y, centerZ + offset), Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    private static void buildTunnelSegment(ServerLevel world, int x1, int z1, int x2, int z2) {
        if (x1 != x2 && z1 != z2) return;
        int dx = Integer.compare(x2, x1), dz = Integer.compare(z2, z1);
        int length = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int step = 0; step <= length; step++) {
            int cx = x1 + dx * step, cz = z1 + dz * step;
            for (int width = -3; width <= 3; width++) {
                int px = cx + (dx == 0 ? width : 0);
                int pz = cz + (dz == 0 ? width : 0);
                world.setBlock(new BlockPos(px, 68, pz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                for (int h = 1; h <= 4; h++) {
                    BlockPos space = new BlockPos(px, 68 + h, pz);
                    if (Math.abs(width) == 3) world.setBlock(space, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                    else world.setBlock(space, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private static void buildConnector(ServerLevel world, int x, int y, int z, boolean northSouth) {
        for (int a = 0; a < 7; a++) for (int b = -3; b <= 3; b++) {
            int px = northSouth ? x + b : x + a;
            int pz = northSouth ? z + a : z + b;
            world.setBlock(new BlockPos(px, y, pz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            for (int h = 1; h <= 4; h++) {
                world.setBlock(new BlockPos(px, y + h, pz), Blocks.AIR.defaultBlockState(), 3);
                if (b == -3 || b == 3)
                    world.setBlock(new BlockPos(px, y + h, pz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            }
        }
    }

    private static void copyRoom(ServerLevel mirror, ServerLevel target, Room room, BlockPos destination) {
        BlockPos min = room.min;
        BlockPos max = room.max;
        for (int x = 0; x <= max.getX() - min.getX(); x++)
            for (int y = 0; y <= max.getY() - min.getY(); y++)
                for (int z = 0; z <= max.getZ() - min.getZ(); z++) {
                    BlockPos sourcePos = min.offset(x, y, z);
                    var state = mirror.getBlockState(sourcePos);
                    if (state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.DIAMOND_BLOCK)) {
                        state = Blocks.AIR.defaultBlockState();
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

    private static void spawnMineEnemies(ServerLevel world, Instance in) {
        int count = Math.max(1, ConfigManager.general().dungeonMineMobCount);
        for (int i = 0; i < count * 4; i++) {
            Entity entity = switch (RANDOM.nextInt(4)) {
                case 0 -> EntityType.ZOMBIE.create(world);
                case 1 -> EntityType.SKELETON.create(world);
                case 2 -> EntityType.SPIDER.create(world);
                default -> EntityType.CAVE_SPIDER.create(world);
            };
            if (!(entity instanceof Mob mob)) continue;
            mob.moveTo(in.x + RANDOM.nextInt(9) - 4, 69, in.z + 22 + RANDOM.nextInt(7), RANDOM.nextFloat() * 360, 0);
            scaleMob(mob);
            world.addFreshEntity(mob);
        }
    }

    private static void scaleMob(Mob mob) {
        double health = Math.max(0.1, ConfigManager.general().dungeonMineHealthMultiplier);
        double damage = Math.max(0.1, ConfigManager.general().dungeonMineDamageMultiplier);
        double speed = Math.max(0.1, ConfigManager.general().dungeonMineSpeedMultiplier);
        AttributeInstance maxHealth = mob.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) { maxHealth.setBaseValue(maxHealth.getBaseValue() * health); mob.setHealth((float) maxHealth.getValue()); }
        AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null) attack.setBaseValue(attack.getBaseValue() * damage);
        AttributeInstance movement = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) movement.setBaseValue(movement.getBaseValue() * speed);
    }

    private static void buildMirrorTemplatesIfMissing(ServerLevel world) {
        for (Room room : Room.values()) {
            if (world.getBlockState(room.min).is(Blocks.GOLD_BLOCK)
                    && world.getBlockState(room.max).is(Blocks.DIAMOND_BLOCK)) continue;
            buildRoom(world, room);
        }
    }

    private static void buildRoom(ServerLevel world, Room room) {
        int minX = room.min.getX(), minY = room.min.getY(), minZ = room.min.getZ();
        int maxX = room.max.getX(), maxY = room.max.getY(), maxZ = room.max.getZ();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            for (int y = minY; y <= maxY; y++) world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            world.setBlock(new BlockPos(x, minY, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            if (room != Room.CORRIDOR && (x == minX || x == maxX || z == minZ || z == maxZ))
                for (int y = minY + 1; y < maxY; y++)
                    world.setBlock(new BlockPos(x, y, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
        }
        switch (room) {
            case ORE -> {
                Block[] ores = {Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.GOLD_ORE,
                        Blocks.REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.DIAMOND_ORE};
                for (int i = 0; i < 28; i++) {
                    int x = minX + 1 + RANDOM.nextInt(13), z = minZ + 1 + RANDOM.nextInt(13);
                    Block ore = ores[i % ores.length];
                    world.setBlock(new BlockPos(x, minY + 1, z), ore.defaultBlockState(), 3);
                }
                for (int x = minX + 2; x < maxX; x += 4)
                    world.setBlock(new BlockPos(x, minY + 5, minZ + 2), Blocks.CHAIN.defaultBlockState(), 3);
            }
            case ENEMY -> {
                for (int x = minX + 2; x < maxX; x += 4)
                    for (int z = minZ + 2; z < maxZ; z += 4)
                        world.setBlock(new BlockPos(x, minY + 1, z), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
                world.setBlock(new BlockPos(minX + 7, minY + 1, minZ + 7), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 3);
            }
            case PARKOUR -> {
                for (int i = 0; i < 6; i++) {
                    int x = minX + 2 + i * 2, z = minZ + 3 + (i % 2) * 6;
                    int y = minY + 1 + (i % 3);
                    for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++)
                        world.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
                }
                for (int x = minX + 1; x < maxX; x++) world.setBlock(new BlockPos(x, minY + 1, minZ + 7), Blocks.LAVA.defaultBlockState(), 3);
                world.setBlock(new BlockPos(minX + 1, minY + 1, minZ + 7), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(maxX - 1, minY + 1, minZ + 7), Blocks.AIR.defaultBlockState(), 3);
            }
            case CORRIDOR -> {
                for (int x = minX; x <= maxX; x++) for (int z = minZ + 5; z <= minZ + 9; z++)
                    for (int y = minY + 1; y < maxY; y++)
                        if (x == minX || x == maxX || z == minZ + 5 || z == minZ + 9)
                            world.setBlock(new BlockPos(x, y, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                for (int x = minX + 2; x < maxX; x += 4)
                    world.setBlock(new BlockPos(x, minY + 4, minZ + 5), Blocks.CHAIN.defaultBlockState(), 3);
            }
            case CROSSROADS -> {
                for (int y = minY + 1; y < maxY; y++) {
                    for (int i = 0; i < 4; i++) {
                        int x = minX + 6 + (i == 0 ? -6 : i == 1 ? 6 : 0);
                        int z = minZ + 6 + (i == 2 ? -6 : i == 3 ? 6 : 0);
                        world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                for (int i = 0; i < 4; i++) world.setBlock(new BlockPos(minX + 7, minY + 1, minZ + 7),
                        Blocks.LANTERN.defaultBlockState(), 3);
            }
        }
        world.setBlock(room.min, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        world.setBlock(room.max, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
        ArmorStand label = new ArmorStand(EntityType.ARMOR_STAND, world);
        label.setPos((minX + maxX) / 2.0 + 0.5, maxY + 1.2, (minZ + maxZ) / 2.0 + 0.5);
        label.setInvisible(true);
        label.setNoGravity(true);
        label.setCustomNameVisible(true);
        label.setCustomName(Component.literal(room.display + " · límites: oro → diamante").withStyle(ChatFormatting.YELLOW));
        world.addFreshEntity(label);
    }

    private enum Room {
        ORE("minerales", "Sala de minerales", new BlockPos(0,64,0), new BlockPos(14,70,14)),
        ENEMY("enemigos", "Sala de enemigos", new BlockPos(32,64,0), new BlockPos(46,70,14)),
        PARKOUR("parkour", "Sala de parkour", new BlockPos(64,64,0), new BlockPos(78,70,14)),
        CORRIDOR("pasillo", "Pasillo", new BlockPos(96,64,0), new BlockPos(110,70,14)),
        CROSSROADS("cruce", "Cruce", new BlockPos(128,64,0), new BlockPos(142,70,14));
        final String id, display;
        final BlockPos min, max;
        Room(String id, String display, BlockPos min, BlockPos max) { this.id=id; this.display=display; this.min=min; this.max=max; }
        static Room byId(String id) { for (Room r : values()) if (r.id.equalsIgnoreCase(id)) return r; return null; }
    }

    public static void teleportToMirror(ServerPlayer player) {
        ServerLevel mirror = player.getServer().getLevel(MIRROR_MINES);
        if (mirror == null) { player.displayClientMessage(Component.literal("No se ha encontrado la dimensión espejo de Minas."), false); return; }
        MIRROR_RETURNS.put(player.getUUID(), new ReturnPoint(player.serverLevel().dimension(), player.blockPosition(), player.getYRot(), player.getXRot()));
        player.teleportTo(mirror, 8.5, 72, 8.5, Set.of(), player.getYRot(), player.getXRot());
        player.displayClientMessage(Component.literal("Dimensión espejo: Minas. Oro = inicio de sala; diamante = final de sala.")
                .withStyle(ChatFormatting.GOLD), false);
    }

    public static void leaveMirror(ServerPlayer player) {
        ReturnPoint point = MIRROR_RETURNS.remove(player.getUUID());
        if (point == null) { player.displayClientMessage(Component.literal("No hay una posición de retorno guardada."), false); return; }
        ServerLevel world = player.getServer().getLevel(point.dimension);
        if (world != null) player.teleportTo(world, point.pos.getX() + 0.5, point.pos.getY(), point.pos.getZ() + 0.5,
                Set.of(), point.yaw, point.pitch);
    }

    public static String roomList() {
        StringBuilder out = new StringBuilder("Salas del espejo de Minas:");
        for (Room room : Room.values()) out.append("\n").append(room.id).append(": ")
                .append(room.min.toShortString()).append(" → ").append(room.max.toShortString());
        return out.toString();
    }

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

    private static void removeGate(MinecraftServer server, Instance in) {
        ServerLevel origin = server.getLevel(in.originDimension);
        if (origin != null) {
            for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
                BlockPos p = in.origin.offset(dx, dy, 0);
                origin.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                GATE_LINKS.remove(key(origin, p));
            }
            if (in.labelUuid != null) {
                Entity label = origin.getEntity(in.labelUuid);
                if (label != null) label.discard();
            }
        }
        ServerLevel dungeon = server.getLevel(DUNGEONS);
        if (dungeon != null) {
            BlockPos exit = new BlockPos(in.x - 1, 69, in.z - 20);
            for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
                BlockPos p = exit.offset(dx, dy, 0);
                dungeon.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                GATE_LINKS.remove(key(dungeon, p));
            }
        }
    }

    private static void clearArea(ServerLevel world, Instance in) {
        for (int x = in.x - 42; x <= in.x + 42; x++)
            for (int z = in.z - 42; z <= in.z + 42; z++)
                for (int y = 60; y <= 82; y++)
                    world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
    }

    private static String key(ServerLevel world, BlockPos pos) { return world.dimension().location() + "|" + pos.asLong(); }

    private static void saveInstances(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) restorePlayerMode(player);
        try {
            if (persistencePath == null) persistencePath = server.getWorldPath(LevelResource.ROOT).resolve("mi_mod/dungeons.json");
            Files.createDirectories(persistencePath.getParent());
            List<SavedInstance> saved = new ArrayList<>();
            for (Instance i : INSTANCES.values()) {
                SavedInstance s = new SavedInstance();
                s.id=i.id.toString(); s.dimension=i.originDimension.location().toString();
                s.x=i.origin.getX(); s.y=i.origin.getY(); s.z=i.origin.getZ();
                s.slotX=i.x; s.slotZ=i.z; s.name=i.name; s.difficulty=i.difficulty;
                s.label=i.labelUuid == null ? "" : i.labelUuid.toString(); s.started=i.started;
                s.emptySinceGameTime=i.emptySinceGameTime;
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
                i.emptySinceGameTime=s.emptySinceGameTime;
                i.started=s.started;
                INSTANCES.put(i.id,i);
                ServerLevel origin=server.getLevel(dimension);
                if(origin!=null) placeGate(origin,i.origin,i.id);
                if (i.started) {
                    ServerLevel dungeon=server.getLevel(DUNGEONS);
                    if (dungeon != null) {
                        BlockPos exit = new BlockPos(i.x - 1, 69, i.z - 20);
                        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
                            BlockPos p = exit.offset(dx, dy, 0);
                            dungeon.setBlock(p, MiModMod.DUNGEON_GATE.defaultBlockState(), 3);
                            GATE_LINKS.put(key(dungeon, p), i.id);
                        }
                    }
                }
                nextSlot=Math.max(nextSlot, s.slotX/112+1);
            }
            saveInstances(server);
        } catch (Exception e) { MiModMod.LOGGER.error("[mi_mod] could not restore dungeon instances", e); }
    }

    private static final class SavedInstance {
        String id, dimension, name, difficulty, label;
        int x,y,z,slotX,slotZ;
        boolean started;
        long emptySinceGameTime = -1L;
    }
    private record ReturnPoint(ResourceKey<Level> dimension, BlockPos pos, float yaw, float pitch) {}
    private static final class Instance {
        final UUID id;
        final ResourceKey<Level> originDimension;
        final BlockPos origin;
        final int x,z;
        final String name,difficulty;
        UUID labelUuid;
        boolean started;
        long emptySinceGameTime = -1L;
        Instance(UUID id, ResourceKey<Level> dim, BlockPos origin, int x, int z, String name, String difficulty) {
            this.id=id; this.originDimension=dim; this.origin=origin; this.x=x; this.z=z; this.name=name; this.difficulty=difficulty;
        }
    }

    public static int activeCount() { return INSTANCES.size(); }
    public static double spawnChance() { return ConfigManager.general().dungeonRandomSpawnChancePercent; }
    public static boolean adventureEnabled() { return ConfigManager.general().dungeonForceAdventureMode; }
    public static void setSpawnChance(double value) {
        ConfigManager.general().dungeonRandomSpawnChancePercent=Math.max(0,Math.min(100,value));
        ConfigManager.saveGeneral();
    }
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
