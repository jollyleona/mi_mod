package com.nocodecrafter.mi_mod.mechanics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Server-authoritative mob loot editor.
 * The editor lists possible drops, not a random sample of one loot roll.
 * Custom entries retain an independent drop chance.
 */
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
                if (itemId == null || entry.count <= 0 || entry.chance <= 0.0) continue;
                var item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(null);
                if (item == null) continue;
                var lootItem = LootItem.lootTableItem(item);
                if (entry.count != 1) {
                    lootItem.apply(SetItemCountFunction.setCount(ConstantValue.exactly(entry.count)));
                }
                LootPool.Builder pool = LootPool.lootPool().add(lootItem);
                if (entry.chance < 100.0) {
                    pool.when(LootItemRandomChanceCondition.randomChance((float) (entry.chance / 100.0)));
                }
                replacement.withPool(pool);
            }
            return replacement.build();
        });
    }

    /**
     * Applies the same editor-defined loot directly to dungeon deaths.
     * Loot-table replacement is also registered globally, but dungeon deaths are
     * intercepted before their vanilla loot table is evaluated so the mine-specific
     * dungeon handler cannot leave the original drop behind.
     *
     * @return true when this mob has an explicit custom table (an empty table also counts).
     */
    public static boolean replaceCustomDungeonLoot(Mob mob) {
        return replaceCustomMobLoot(mob, BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
    }

    /** Variation loot is independent from the base mob's table. */
    public static boolean replaceCustomVariationLoot(Mob mob) {
        if (!MobMechanics.isVariation(mob)) return false;
        return replaceCustomMobLoot(mob, MobMechanics.configurationId(mob));
    }

    private static boolean replaceCustomMobLoot(Mob mob, String mobId) {
        if (!(mob.level() instanceof ServerLevel level)) return false;
        List<Entry> entries = CUSTOM.get(mobId);
        if (entries == null) return false;
        for (Entry entry : entries) {
            if (entry == null || entry.item == null || entry.count <= 0
                    || !Double.isFinite(entry.chance) || entry.chance <= 0.0) continue;
            if (mob.getRandom().nextDouble() * 100.0 >= Math.min(100.0, entry.chance)) continue;
            ResourceLocation itemId = ResourceLocation.tryParse(entry.item);
            if (itemId == null) continue;
            var item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(null);
            if (item == null) continue;
            int remaining = Math.min(100, entry.count);
            while (remaining > 0) {
                int count = Math.min(remaining, Math.max(1, item.getDefaultMaxStackSize()));
                ItemEntity drop = new ItemEntity(level, mob.getX(), mob.getY(), mob.getZ(),
                        new ItemStack(item, count));
                drop.setDefaultPickUpDelay();
                level.addFreshEntity(drop);
                remaining -= count;
            }
        }
        return true;
    }

    private static String findMobForLootTable(ResourceKey<LootTable> key) {
        for (ResourceLocation entityId : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(entityId);
            if (type != null && key.equals(type.getDefaultLootTable())) return entityId.toString();
        }
        return null;
    }

    public static void openEditor(ServerPlayer admin, String mobId, EntityType<?> type) {
        List<Entry> entries = CUSTOM.get(mobId);
        if (entries == null) entries = readOriginalEntries(admin, type);
        List<ItemStack> initial = displayStacks(entries);
        LootChest chest = new LootChest(mobId, initial, entries);
        admin.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inventory, player) -> ChestMenu.sixRows(syncId, inventory, chest),
                Component.literal("Botín: " + type.getDescription().getString())));
    }

    /** Reads all direct item entries from the actual loot-table JSON instead of rolling one random sample. */
    private static List<Entry> readOriginalEntries(ServerPlayer admin, EntityType<?> type) {
        try {
            ResourceKey<LootTable> key = type.getDefaultLootTable();
            ResourceLocation tableId = key.location();
            ResourceLocation jsonId = ResourceLocation.fromNamespaceAndPath(
                    tableId.getNamespace(), "loot_tables/" + tableId.getPath() + ".json");
            var resource = admin.serverLevel().getServer().getResourceManager().getResource(jsonId);
            if (resource.isEmpty()) return List.of();
            try (var reader = resource.get().openAsReader()) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                Map<String, Entry> collected = new LinkedHashMap<>();
                JsonArray pools = root.getAsJsonArray("pools");
                if (pools != null) for (JsonElement poolElement : pools) {
                    if (!poolElement.isJsonObject()) continue;
                    JsonObject pool = poolElement.getAsJsonObject();
                    double poolChance = readChance(pool.getAsJsonArray("conditions"), 100.0);
                    JsonArray entries = pool.getAsJsonArray("entries");
                    if (entries != null && !entries.isEmpty()) {
                        double totalWeight = 0.0;
                        for (JsonElement entry : entries) {
                            if (!entry.isJsonObject()) continue;
                            JsonObject entryObject = entry.getAsJsonObject();
                            totalWeight += entryObject.has("weight")
                                    ? Math.max(1.0, entryObject.get("weight").getAsDouble()) : 1.0;
                        }
                        double rolls = readRolls(pool.get("rolls"));
                        for (JsonElement entry : entries) {
                            if (!entry.isJsonObject()) continue;
                            JsonObject entryObject = entry.getAsJsonObject();
                            double weight = entryObject.has("weight")
                                    ? Math.max(1.0, entryObject.get("weight").getAsDouble()) : 1.0;
                            double oneRollChance = totalWeight <= 0.0 ? 1.0 : weight / totalWeight;
                            double selectionChance = 100.0 * (1.0 - Math.pow(1.0 - oneRollChance, rolls));
                            collectEntry(entry, poolChance * selectionChance, collected);
                        }
                    }
                }
                return new ArrayList<>(collected.values());
            }
        } catch (Exception e) {
            MiModMod.LOGGER.warn("[mi_mod] Could not inspect original loot table for {}: {}", mobId(type), e.toString());
            return List.of();
        }
    }

    private static void collectEntry(JsonElement element, double inheritedChance, Map<String, Entry> output) {
        if (!element.isJsonObject()) return;
        JsonObject object = element.getAsJsonObject();
        double chance = readChance(object.getAsJsonArray("conditions"), inheritedChance);
        String type = string(object, "type", "");
        if (type.endsWith(":item") || type.equals("item")) {
            String id = string(object, "name", "");
            if (id.isBlank()) return;
            int count = 1;
            JsonArray functions = object.getAsJsonArray("functions");
            if (functions != null) for (JsonElement functionElement : functions) {
                if (!functionElement.isJsonObject()) continue;
                JsonObject function = functionElement.getAsJsonObject();
                if (string(function, "function", "").endsWith(":set_count")) {
                    JsonElement value = function.get("count");
                    if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                        count = Math.max(1, Math.min(100, value.getAsInt()));
                    } else if (value != null && value.isJsonObject()) {
                        JsonObject range = value.getAsJsonObject();
                        if (range.has("min") && range.has("max")) {
                            count = Math.max(1, Math.min(100,
                                    Math.round((range.get("min").getAsInt() + range.get("max").getAsInt()) / 2.0f)));
                        }
                    }
                }
            }
            Entry old = output.get(id);
            if (old == null) output.put(id, new Entry(id, count, chance));
            else {
                old.count = Math.min(100, old.count + count);
                old.chance = Math.min(100.0, old.chance + chance * (1.0 - old.chance / 100.0));
            }
            return;
        }
        JsonArray children = object.getAsJsonArray("children");
        if (children != null) {
            int totalWeight = 0;
            for (JsonElement child : children) if (child.isJsonObject()) {
                totalWeight += Math.max(1, child.getAsJsonObject().has("weight")
                        ? child.getAsJsonObject().get("weight").getAsInt() : 1);
            }
            for (JsonElement child : children) {
                int weight = child.isJsonObject() && child.getAsJsonObject().has("weight")
                        ? Math.max(1, child.getAsJsonObject().get("weight").getAsInt()) : 1;
                collectEntry(child, chance * (totalWeight == 0 ? 1.0 : (double) weight / totalWeight), output);
            }
        }
    }

    private static double readRolls(JsonElement rolls) {
        if (rolls == null || rolls.isJsonNull()) return 1.0;
        if (rolls.isJsonPrimitive() && rolls.getAsJsonPrimitive().isNumber()) {
            return Math.max(1.0, Math.min(100.0, rolls.getAsDouble()));
        }
        if (rolls.isJsonObject()) {
            JsonObject range = rolls.getAsJsonObject();
            if (range.has("min") && range.has("max")) {
                return Math.max(1.0, Math.min(100.0,
                        (range.get("min").getAsDouble() + range.get("max").getAsDouble()) / 2.0));
            }
        }
        return 1.0;
    }

    private static double readChance(JsonArray conditions, double inherited) {
        if (conditions == null) return inherited;
        double result = inherited;
        for (JsonElement element : conditions) {
            if (!element.isJsonObject()) continue;
            JsonObject condition = element.getAsJsonObject();
            String name = string(condition, "condition", "");
            if (name.endsWith(":random_chance") && condition.has("chance")) {
                result *= Math.max(0.0, Math.min(1.0, condition.get("chance").getAsDouble()));
            }
        }
        return result;
    }

    private static String string(JsonObject object, String key, String fallback) {
        return object.has(key) && object.get(key).isJsonPrimitive()
                ? object.get(key).getAsString() : fallback;
    }

    private static List<ItemStack> displayStacks(List<Entry> entries) {
        List<ItemStack> result = new ArrayList<>();
        for (Entry entry : entries) {
            ResourceLocation id = ResourceLocation.tryParse(entry.item);
            if (id == null) continue;
            var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item == null || entry.count <= 0) continue;
            ItemStack stack = new ItemStack(item, Math.min(100, entry.count));
            stack.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Probabilidad: " + Math.round(entry.chance) + "%"),
                    Component.literal("Cantidad configurada: " + entry.count))));
            result.add(stack);
        }
        return result;
    }

    private static String mobId(EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }

    private static void save(String mobId, SimpleContainer container, Player player, List<Entry> previous) {
        Map<String, Double> oldChances = new LinkedHashMap<>();
        for (Entry entry : previous) oldChances.put(entry.item, entry.chance);
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) continue;
            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            // Existing entries keep their original probability; newly inserted items start at 100%.
            entries.add(new Entry(itemId, Math.min(100, stack.getCount()), oldChances.getOrDefault(itemId, 100.0)));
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

    public static boolean setChance(ServerPlayer admin, String mobId, EntityType<?> type,
                                     String itemId, double chance) {
        ResourceLocation itemKey = ResourceLocation.tryParse(itemId);
        if (itemKey == null || BuiltInRegistries.ITEM.getOptional(itemKey).isEmpty()) return false;
        List<Entry> entries = CUSTOM.containsKey(mobId)
                ? new ArrayList<>(CUSTOM.get(mobId))
                : new ArrayList<>(readOriginalEntries(admin, type));
        Entry target = entries.stream().filter(entry -> entry.item.equals(itemKey.toString())).findFirst().orElse(null);
        if (target == null) {
            target = new Entry(itemKey.toString(), 1, chance);
            entries.add(target);
        } else {
            target.chance = chance;
        }
        CUSTOM.put(mobId, List.copyOf(entries));
        persist();
        var server = admin.serverLevel().getServer();
        server.reloadResources(server.getPackRepository().getSelectedIds());
        return true;
    }

    /** Removes the custom replacement so Minecraft uses the mob's untouched vanilla loot table. */
    public static void reset(String mobId) {
        if (CUSTOM.remove(mobId) != null) persist();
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
                            .map(e -> new Entry(e.item, Math.min(100, e.count), Math.max(0.0, Math.min(100.0, e.chance))))
                            .toList());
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
        private final List<Entry> previous;

        private LootChest(String mobId, List<ItemStack> initial, List<Entry> previous) {
            super(54);
            this.mobId = mobId;
            this.previous = previous.stream().map(e -> new Entry(e.item, e.count, e.chance)).toList();
            for (int i = 0; i < Math.min(54, initial.size()); i++) setItem(i, initial.get(i).copy());
        }

        @Override public int getMaxStackSize() { return 100; }
        @Override public int getMaxStackSize(ItemStack stack) { return 100; }

        @Override
        public void stopOpen(Player player) {
            super.stopOpen(player);
            save(mobId, this, player, previous);
            player.displayClientMessage(Component.literal(
                    "Botín de " + mobId + " guardado (" + countItems() + " tipos de objeto)."), true);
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
        double chance;
        Entry(String item, int count, double chance) {
            this.item = item; this.count = count; this.chance = chance;
        }
    }
}
