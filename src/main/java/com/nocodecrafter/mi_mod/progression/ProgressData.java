package com.nocodecrafter.mi_mod.progression;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-world persistent state: day offset, last level, permadeath lives and HUD preferences. */
public class ProgressData extends SavedData {
    public static final SavedData.Factory<ProgressData> FACTORY =
            new SavedData.Factory<>(ProgressData::new, ProgressData::load, null);

    public long dayOffset = 0;
    public int lastLevel = -1;
    public boolean automaticProgression = true;
    public String progressionClock = "days";
    public int manualLevelIndex = 0;
    public final Map<UUID, Integer> deaths = new HashMap<>();
    public final Map<UUID, Integer> lifeOverrides = new HashMap<>();
    public final Set<UUID> eliminated = new HashSet<>();
    public final Set<UUID> hudHidden = new HashSet<>();

    public static ProgressData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "mi_mod_progress");
    }

    public static ProgressData load(CompoundTag tag, HolderLookup.Provider provider) {
        ProgressData d = new ProgressData();
        d.dayOffset = tag.getLong("dayOffset");
        d.lastLevel = tag.contains("lastLevel") ? tag.getInt("lastLevel") : -1;
        d.automaticProgression = !tag.contains("automaticProgression") || tag.getBoolean("automaticProgression");
        d.progressionClock = tag.contains("progressionClock") ? tag.getString("progressionClock") : "days";
        d.manualLevelIndex = Math.max(0, tag.getInt("manualLevelIndex"));
        CompoundTag deaths = tag.getCompound("deaths");
        for (String key : deaths.getAllKeys()) {
            try {
                d.deaths.put(UUID.fromString(key), deaths.getInt(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
        CompoundTag overrides = tag.getCompound("lifeOverrides");
        for (String key : overrides.getAllKeys()) { try { d.lifeOverrides.put(UUID.fromString(key), overrides.getInt(key)); } catch (IllegalArgumentException ignored) {} }
        readSet(tag.getList("eliminated", Tag.TAG_STRING), d.eliminated);
        readSet(tag.getList("hudHidden", Tag.TAG_STRING), d.hudHidden);
        return d;
    }

    private static void readSet(ListTag list, Set<UUID> out) {
        for (int i = 0; i < list.size(); i++) {
            try {
                out.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private static ListTag writeSet(Set<UUID> set) {
        ListTag list = new ListTag();
        for (UUID id : set) list.add(StringTag.valueOf(id.toString()));
        return list;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putLong("dayOffset", dayOffset);
        tag.putInt("lastLevel", lastLevel);
        tag.putBoolean("automaticProgression", automaticProgression);
        tag.putString("progressionClock", progressionClock);
        tag.putInt("manualLevelIndex", manualLevelIndex);
        CompoundTag deathsTag = new CompoundTag();
        deaths.forEach((id, n) -> deathsTag.putInt(id.toString(), n));
        tag.put("deaths", deathsTag);
        CompoundTag overridesTag = new CompoundTag();
        lifeOverrides.forEach((id, n) -> overridesTag.putInt(id.toString(), n));
        tag.put("lifeOverrides", overridesTag);
        tag.put("eliminated", writeSet(eliminated));
        tag.put("hudHidden", writeSet(hudHidden));
        return tag;
    }
}
