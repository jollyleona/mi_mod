package com.nocodecrafter.mi_mod.mechanics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nocodecrafter.mi_mod.MiModMod;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Server-authoritative mob loot editor and persistent replacement drops. */
public final class MobLootManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("mi_mod").resolve("mob_loot.json");
    private static final Map<String, List<Entry>> CUSTOM = new LinkedHashMap<>();

    private MobLootManager() {}

    public static void init() {
        load();
        LootTableEvents.REPLACE.register((key, original, source, registries) -> {
            String mobId = findMobForLootTable(key);
            if (mobId == null) return null;
            List<Entry> entries = CUSTOM.get(mobId);
            if (entries == null) return null;
            LootTable.Builder replacement = LootTable.lootTable();
            for (Entry entry : entries) {
                ResourceLocation itemId = ResourceLocation.tryParse(entry.item);
                if (itemId == null || entry.count <= 0) continue;
                var item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(null);
                if (item == null) continue;
                var lootItem = LootItem.lootTableItem(item);
                if (entry.count != 1) {
                    lootItem.apply(SetItemCountFunction.setCount(ConstantValue.exactly(entry.count)));
                }
                replacement.withPool(LootPool.lootPool().add(lootItem));
            }
            return replacement.build();
        });
    }

    private static String findMobForLootTable(ResourceKey<LootTable> key) {
        for (ResourceLocation entityId : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(entityId);
            if (type != null && key.equals(type.getDefaultLootTable())) return entityId.toString();
        }
        return null;
    }

    public static void openEditor(ServerPlayer admin, String mobId, EntityType<?> type) {
        List<Entry> existing = CUSTOM.get(mobId);
        List<ItemStack> initial = existing == null ? generateOriginalSample(admin, type) : decode(existing);
        LootChest chest = new LootChest(mobId, initial);
        admin.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inventory, player) -> ChestMenu.sixRows(syncId, inventory, chest),
                net.minecraft.network.chat.Component.literal("Botín: " + mobId)));
    }

    private static List<ItemStack> generateOriginalSample(ServerPlayer admin, EntityType<?> type) {
        try {
            Entity entity = type.create(admin.serverLevel());
            if (!(entity instanceof LivingEntity living)) return List.of();
            ResourceKey<LootTable> key = type.getDefaultLootTable();
            LootTable table = admin.serverLevel().getServer().reloadableRegistries().getLootTable(key);
            LootParams params = new LootParams.Builder(admin.serverLevel())
                    .withParameter(LootContextParams.THIS_ENTITY, living)
                    .withParameter(LootContextParams.ORIGIN, living.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, admin.serverLevel().damageSources().generic())
                    .create(LootContextParamSets.ENTITY);
            return table.getRandomItems(params);
        } catch (Exception exception) {
            MiModMod.LOGGER.warn("[mi_mod] Could not generate sample loot for {}: {}", mobId(type), exception.toString());
            return List.of();
        }
    }

    private static String mobId(EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }

    private static List<ItemStack> decode(List<Entry> entries) {
        List<ItemStack> result = new ArrayList<>();
        for (Entry entry : entries) {
            ResourceLocation id = ResourceLocation.tryParse(entry.item);
            if (id == null) continue;
            var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item != null && entry.count > 0) result.add(new ItemStack(item, Math.min(100, entry.count)));
        }
        return result;
    }

    private static void save(String mobId, SimpleContainer container, Player player) {
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) continue;
            entries.add(new Entry(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), Math.min(100, stack.getCount())));
        }
        CUSTOM.put(mobId, entries);
        persist();
        if (player instanceof ServerPlayer serverPlayer) {
            var server = serverPlayer.serverLevel().getServer();
            server.reloadResources(server.getPackRepository().getSelectedIds())
                    .whenComplete((unused, error) -> {
                        if (error != null) MiModMod.LOGGER.error("[mi_mod] Could not reload loot tables after editing {}: {}", mobId, error.toString());
                    });
        }
    }

    /** Removes the custom replacement so Minecraft uses the mob's untouched vanilla loot table. */
    public static void reset(String mobId) {
        if (CUSTOM.remove(mobId) == null) return;
        persist();
        // LootTableEvents.REPLACE reads CUSTOM dynamically; a resource reload is unnecessary.
    }

    private static void load() {
        try {
            if (!Files.exists(FILE)) return;
            LootFile file = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), LootFile.class);
            if (file != null && file.mobs != null) {
                CUSTOM.clear();
                file.mobs.forEach((id, entries) -> {
                    if (id != null && entries != null) CUSTOM.put(id, entries.stream()
                            .filter(e -> e != null && e.item != null && e.count > 0)
                            .map(e -> new Entry(e.item, Math.min(100, e.count))).toList());
                });
            }
        } catch (Exception e) {
            MiModMod.LOGGER.warn("[mi_mod] Could not load mob_loot.json: {}", e.toString());
        }
    }

    private static void persist() {
        try {
            Files.createDirectories(FILE.getParent());
            LootFile file = new LootFile();
            file.mobs = new LinkedHashMap<>(CUSTOM);
            Files.writeString(FILE, GSON.toJson(file), StandardCharsets.UTF_8);
        } catch (Exception e) {
            MiModMod.LOGGER.error("[mi_mod] Could not save mob_loot.json: {}", e.toString());
        }
    }

    private static final class LootChest extends SimpleContainer {
        private final String mobId;

        private LootChest(String mobId, List<ItemStack> initial) {
            super(54);
            this.mobId = mobId;
            for (int i = 0; i < Math.min(54, initial.size()); i++) setItem(i, initial.get(i).copy());
        }

        @Override
        public int getMaxStackSize() {
            return 100;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return 100;
        }

        @Override
        public void stopOpen(Player player) {
            super.stopOpen(player);
            save(mobId, this, player);
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "Botín de " + mobId + " guardado (" + countItems() + " casillas ocupadas)."), true);
        }

        private int countItems() {
            int count = 0;
            for (int i = 0; i < getContainerSize(); i++) if (!getItem(i).isEmpty()) count++;
            return count;
        }
    }

    private static final class LootFile {
        Map<String, List<Entry>> mobs = new LinkedHashMap<>();
    }

    private static final class Entry {
        String item;
        int count;
        Entry(String item, int count) { this.item = item; this.count = count; }
    }
}
