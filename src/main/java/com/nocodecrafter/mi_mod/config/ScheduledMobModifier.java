package com.nocodecrafter.mi_mod.config;

import java.util.ArrayList;
import java.util.List;

/** Administrator-authored mob changes active during a world-day interval. */
public class ScheduledMobModifier {
    public String id = "event";
    /** Entity IDs, or the special value "all". */
    public List<String> mobs = new ArrayList<>();
    public long startDay = 0;
    /** -1 means the change has no end day. */
    public long endDay = -1;
    public double healthMultiplier = 1.0;
    public double damageMultiplier = 1.0;
    public double speedMultiplier = 1.0;
    /** Registry ID, or "none". */
    public String effect = "none";
    public int amplifier = 0;

    public boolean isActive(long day) {
        return day >= startDay && (endDay < 0 || day <= endDay);
    }

    public boolean affects(String entityId) {
        return mobs != null && (mobs.contains("all") || mobs.contains(entityId));
    }
}
