package com.nocodecrafter.mi_mod.dungeon;

import com.nocodecrafter.mi_mod.MiModMod;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Protects Mine dungeon structures while allowing players to mine ores and remove
 * only the blocks they personally placed. Ownership is persisted with the dimension.
 */
public final class DungeonProtectionManager {
    private static final String DATA_ID = "mi_mod_dungeon_player_blocks";
    private static final SavedData.Factory<PlacedBlockData> DATA_FACTORY =
            new SavedData.Factory<>(PlacedBlockData::new, PlacedBlockData::load, DataFixTypes.LEVEL);

    private DungeonProtectionManager() {}

    public static void init() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            // Gate blocks are only removed by /dm dungeon close, never by player mining.
            if (state.is(MiModMod.DUNGEON_GATE)
                    || state.is(MiModMod.DUNGEON_FRAME)
                    || state.is(MiModMod.DUNGEON_FRAME_CAP)
                    || state.is(MiModMod.DUNGEON_FRAME_GOLD)
                    || state.is(MiModMod.DUNGEON_FRAME_ANDESITE)
                    || state.is(MiModMod.DUNGEON_FRAME_COPPER)) return false;
            if (!level.dimension().equals(DungeonManager.DUNGEONS)) return true;
            if (isMineableOre(state)) return true;
            if (!(level instanceof ServerLevel serverLevel)) return false;
            return data(serverLevel).isOwnedBy(pos, player.getUUID());
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel
                    && level.dimension().equals(DungeonManager.DUNGEONS)) {
                data(serverLevel).remove(pos);
            }
        });
    }

    public static void markPlayerPlaced(Level level, BlockPos pos, Player player) {
        if (!(level instanceof ServerLevel serverLevel)
                || !level.dimension().equals(DungeonManager.DUNGEONS)
                || player == null) return;
        data(serverLevel).mark(pos, player.getUUID());
    }

    private static PlacedBlockData data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DATA_FACTORY, DATA_ID);
    }

    private static boolean isMineableOre(BlockState state) {
        return state.is(BlockTags.COAL_ORES)
                || state.is(BlockTags.COPPER_ORES)
                || state.is(BlockTags.IRON_ORES)
                || state.is(BlockTags.LAPIS_ORES)
                || state.is(BlockTags.REDSTONE_ORES)
                || state.is(BlockTags.GOLD_ORES)
                || state.is(BlockTags.EMERALD_ORES)
                || state.is(BlockTags.DIAMOND_ORES)
                || state.is(Blocks.ANCIENT_DEBRIS);
    }

    private static final class PlacedBlockData extends SavedData {
        private final Map<Long, UUID> owners = new HashMap<>();

        private PlacedBlockData() {}

        private static PlacedBlockData load(CompoundTag tag, HolderLookup.Provider registries) {
            PlacedBlockData data = new PlacedBlockData();
            ListTag entries = tag.getList("entries", Tag.TAG_COMPOUND);
            for (int i = 0; i < entries.size(); i++) {
                CompoundTag entry = entries.getCompound(i);
                try {
                    data.owners.put(entry.getLong("pos"), UUID.fromString(entry.getString("owner")));
                } catch (IllegalArgumentException ignored) {
                    // Ignore incomplete or malformed records without preventing the world from loading.
                }
            }
            return data;
        }

        private boolean isOwnedBy(BlockPos pos, UUID player) {
            return player.equals(owners.get(pos.asLong()));
        }

        private void mark(BlockPos pos, UUID player) {
            owners.put(pos.asLong(), player);
            setDirty();
        }

        private void remove(BlockPos pos) {
            if (owners.remove(pos.asLong()) != null) setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ListTag entries = new ListTag();
            for (Map.Entry<Long, UUID> owner : owners.entrySet()) {
                CompoundTag entry = new CompoundTag();
                entry.putLong("pos", owner.getKey());
                entry.putString("owner", owner.getValue().toString());
                entries.add(entry);
            }
            tag.put("entries", entries);
            return tag;
        }
    }
}
