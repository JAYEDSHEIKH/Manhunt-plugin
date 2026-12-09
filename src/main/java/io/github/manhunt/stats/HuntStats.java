package io.github.manhunt.stats;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Counters for a single hunt. */
public final class HuntStats {

    private final Map<UUID, Integer> deaths = new HashMap<>();
    private int zoneHits;

    public void death(UUID player) {
        deaths.merge(player, 1, Integer::sum);
    }

    public void zoneHit() {
        zoneHits++;
    }

    public int zoneHits() {
        return zoneHits;
    }

    public Map<UUID, Integer> deaths() {
        return deaths;
    }

    public void reset() {
        deaths.clear();
        zoneHits = 0;
    }
}
