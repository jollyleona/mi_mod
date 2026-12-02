package com.nocodecrafter.mi_mod.dungeon;

import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.*;

public final class DungeonManager {
    public static final ResourceKey<Level> DUNGEONS = ResourceKey.create(Registries.DIMENSION, MiModMod.id("dungeons"));
    private static final Map<UUID, Instance> INSTANCES = new LinkedHashMap<>();
    private static final Map<String, UUID> GATE_LINKS = new HashMap<>();
    private static final Random RANDOM = new Random();
    private static long tickCounter;
    private static int nextSlot;

    private DungeonManager() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(DungeonManager::tick);
        MiModMod.LOGGER.info("[mi_mod] dungeon gate system initialized");
    }

    private static void tick(MinecraftServer server) {
        tickCounter++;
        if (tickCounter % 12000L == 0L && ConfigManager.general().dungeonRandomSpawnEnabled
                && RANDOM.nextDouble() * 100.0 < ConfigManager.general().dungeonRandomSpawnChancePercent) {
            ServerLevel overworld = server.overworld();
            if (INSTANCES.size() < Math.max(1, ConfigManager.general().dungeonMaxActive)) {
                BlockPos origin = randomSurfacePosition(overworld);
                if (origin != null) createGate(overworld, origin, true);
            }
        }
        Iterator<Instance> iterator = INSTANCES.values().iterator();
        while (iterator.hasNext()) {
            Instance instance = iterator.next();
            if (!instance.started) continue;
            ServerLevel dungeonWorld = server.getLevel(DUNGEONS);
            if (dungeonWorld == null) continue;
            AABB area = new AABB(instance.x - 24, 0, instance.z - 24, instance.x + 24, 320, instance.z + 24);
            boolean occupied = dungeonWorld.players().stream().anyMatch(p -> area.contains(p.position()));
            if (!occupied) {
                removeGate(server, instance);
                clearArea(dungeonWorld, instance);
                iterator.remove();
            }
        }
    }

    private static BlockPos randomSurfacePosition(ServerLevel world) {
        BlockPos spawn = world.getSharedSpawnPos();
        for (int attempt = 0; attempt < 30; attempt++) {
            int x = spawn.getX() + RANDOM.nextInt(2401) - 1200;
            int z = spawn.getZ() + RANDOM.nextInt(2401) - 1200;
            int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y > world.getMinBuildHeight() + 2 && world.getBlockState(new BlockPos(x, y - 1, z)).isSolid()) {
                return new BlockPos(x, y, z);
            }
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
        if (server.getLevel(DUNGEONS) == null) {
            MiModMod.LOGGER.error("[mi_mod] dimension mi_mod:dungeons is missing. Ensure the datapack dimension resources are loaded.");
            return false;
        }
        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
            BlockPos p = base.offset(dx, dy, 0);
            if (!world.getBlockState(p).canBeReplaced()) return false;
        }
        int stage = Math.max(0, ProgressionManager.currentIndex(server));
        String stageName = ConfigManager.levels().get(Math.min(stage, ConfigManager.levels().size() - 1)).name;
        String dungeonName = random ? randomDungeonName() : randomDungeonName();
        UUID id = UUID.randomUUID();
        Instance instance = new Instance(id, world.dimension(), base.immutable(), nextSlot++ * 128, 0,
                dungeonName, stageName);
        INSTANCES.put(id, instance);
        placeGate(world, base, id);
        ArmorStand label = new ArmorStand(EntityType.ARMOR_STAND, world);
        label.setPos(base.getX() + 0.5, base.getY() + 3.15, base.getZ() + 0.5);
        label.setInvisible(true);
        label.setNoGravity(true);
        label.setCustomNameVisible(true);
        label.setCustomName(Component.literal(dungeonName + "  ·  " + stageName).withStyle(ChatFormatting.AQUA));
        world.addFreshEntity(label);
        instance.labelUuid = label.getUUID();
        if (random) world.players().forEach(p -> p.displayClientMessage(
                Component.literal("Ha aparecido una entrada a " + dungeonName + " (" + stageName + ").")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true));
        return true;
    }

    private static String randomDungeonName() {
        return List.of("Cripta Olvidada", "Santuario Hundido", "Catacumbas Antiguas",
                "Fortaleza Abandonada", "Galería de las Sombras").get(RANDOM.nextInt(5));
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
            ServerLevel overworld = server.getLevel(instance.originDimension);
            if (overworld != null) player.teleportTo(overworld, instance.origin.getX() + 1.5,
                    instance.origin.getY(), instance.origin.getZ() + 1.5, Set.of(), player.getYRot(), player.getXRot());
            return;
        }
        ServerLevel dungeon = server.getLevel(DUNGEONS);
        if (dungeon == null) return;
        if (!instance.started) {
            instance.started = true;
            buildDungeon(dungeon, instance);
        }
        player.teleportTo(dungeon, instance.x + 0.5, 72.0, instance.z + 0.5,
                Set.of(), player.getYRot(), player.getXRot());
        player.displayClientMessage(Component.literal("Expedición: " + instance.name + " · " + instance.difficulty)
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static void buildDungeon(ServerLevel world, Instance in) {
        int x0 = in.x - 20, z0 = in.z - 20, floor = 68;
        for (int x = x0; x <= in.x + 20; x++) for (int z = z0; z <= in.z + 20; z++) {
            world.setBlock(new BlockPos(x, floor, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            if (Math.abs(x - x0) <= 1 || Math.abs(x - (in.x + 20)) <= 1
                    || Math.abs(z - z0) <= 1 || Math.abs(z - (in.z + 20)) <= 1) {
                for (int y = floor + 1; y <= floor + 5; y++)
                    world.setBlock(new BlockPos(x, y, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            }
        }
        // Hybrid-style starter layout: central chamber, four side chambers and connecting corridors.
        for (int room = 0; room < 5; room++) {
            int cx = in.x + (room == 1 ? -11 : room == 2 ? 11 : 0);
            int cz = in.z + (room == 3 ? -11 : room == 4 ? 11 : 0);
            int radius = room == 0 ? 7 : 5;
            for (int x = cx - radius; x <= cx + radius; x++) for (int z = cz - radius; z <= cz + radius; z++) {
                world.setBlock(new BlockPos(x, floor + 1, z), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(x, floor + 2, z), Blocks.AIR.defaultBlockState(), 3);
            }
            for (int y = floor + 1; y <= floor + 4; y++) {
                for (int x = cx - radius; x <= cx + radius; x++) {
                    world.setBlock(new BlockPos(x, y, cz - radius), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                    world.setBlock(new BlockPos(x, y, cz + radius), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                }
                for (int z = cz - radius; z <= cz + radius; z++) {
                    world.setBlock(new BlockPos(cx - radius, y, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                    world.setBlock(new BlockPos(cx + radius, y, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                }
            }
        }
        // Open doorways from the central chamber into each side chamber.
        for (int offset = -1; offset <= 1; offset++) {
            for (int y = floor + 1; y <= floor + 3; y++) {
                world.setBlock(new BlockPos(in.x - 7, y, in.z + offset), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(in.x - 6, y, in.z + offset), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(in.x + 6, y, in.z + offset), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(in.x + 7, y, in.z + offset), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(in.x + offset, y, in.z - 7), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(in.x + offset, y, in.z - 6), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(in.x + offset, y, in.z + 6), Blocks.AIR.defaultBlockState(), 3);
                world.setBlock(new BlockPos(in.x + offset, y, in.z + 7), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        // Populate side chambers with hostile mobs when the instance is first generated.
        for (int room = 1; room <= 4; room++) {
            int cx = in.x + (room == 1 ? -11 : room == 2 ? 11 : 0);
            int cz = in.z + (room == 3 ? -11 : room == 4 ? 11 : 0);
            for (int n = 0; n < 3; n++) {
                BlockPos spawn = new BlockPos(cx + RANDOM.nextInt(7) - 3, floor + 1,
                        cz + RANDOM.nextInt(7) - 3);
                spawnDungeonMob(world, spawn);
            }
        }
        // Return gate is a frameless 2x3 field at the entrance.
        BlockPos exit = new BlockPos(in.x - 1, floor + 1, in.z - 17);
        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
            BlockPos p = exit.offset(dx, dy, 0);
            world.setBlock(p, MiModMod.DUNGEON_GATE.defaultBlockState(), 3);
            GATE_LINKS.put(key(world, p), in.id);
        }
    }

    private static void spawnDungeonMob(ServerLevel world, BlockPos pos) {
        Entity mob = switch (RANDOM.nextInt(3)) {
            case 0 -> EntityType.ZOMBIE.create(world);
            case 1 -> EntityType.SKELETON.create(world);
            default -> EntityType.SPIDER.create(world);
        };
        if (mob != null) {
            mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, RANDOM.nextFloat() * 360.0F, 0.0F);
            world.addFreshEntity(mob);
        }
    }

    private static void removeGate(MinecraftServer server, Instance in) {
        ServerLevel overworld = server.getLevel(in.originDimension);
        if (overworld != null) {
            for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
                BlockPos p = in.origin.offset(dx, dy, 0);
                overworld.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                GATE_LINKS.remove(key(overworld, p));
            }
            if (in.labelUuid != null) {
                Entity label = overworld.getEntity(in.labelUuid);
                if (label != null) label.discard();
            }
        }
        ServerLevel dungeon = server.getLevel(DUNGEONS);
        if (dungeon != null) {
            BlockPos exit = new BlockPos(in.x - 1, 69, in.z - 17);
            for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 3; dy++) {
                BlockPos p = exit.offset(dx, dy, 0);
                GATE_LINKS.remove(key(dungeon, p));
            }
        }
    }

    private static void clearArea(ServerLevel world, Instance in) {
        for (int x = in.x - 24; x <= in.x + 24; x++)
            for (int z = in.z - 24; z <= in.z + 24; z++)
                for (int y = 60; y <= 80; y++)
                    world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
    }

    private static String key(ServerLevel world, BlockPos pos) {
        return world.dimension().location() + "|" + pos.asLong();
    }

    private static final class Instance {
        final UUID id;
        final ResourceKey<Level> originDimension;
        final BlockPos origin;
        final int x, z;
        final String name, difficulty;
        UUID labelUuid;
        boolean started;
        Instance(UUID id, ResourceKey<Level> originDimension, BlockPos origin, int x, int z,
                 String name, String difficulty) {
            this.id=id; this.originDimension=originDimension; this.origin=origin;
            this.x=x; this.z=z; this.name=name; this.difficulty=difficulty;
        }
    }

    public static int activeCount() { return INSTANCES.size(); }
    public static double spawnChance() { return ConfigManager.general().dungeonRandomSpawnChancePercent; }
    public static void setSpawnChance(double value) {
        ConfigManager.general().dungeonRandomSpawnChancePercent = Math.max(0, Math.min(100, value));
        ConfigManager.saveGeneral();
    }
}