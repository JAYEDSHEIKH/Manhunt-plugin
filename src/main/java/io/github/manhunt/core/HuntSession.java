package io.github.manhunt.core;

import io.github.manhunt.ability.DangerZone;
import io.github.manhunt.stats.HuntStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** All per-hunt data. Reset between hunts. */
public final class HuntSession {

    private final Map<UUID, Role> roles = new HashMap<>();
    private final Map<UUID, UUID> hunterTarget = new HashMap<>();
    /** runner -> (world id -> last known location in that world) */
    private final Map<UUID, Map<UUID, Location>> runnerLastLocation = new HashMap<>();
    private final Map<UUID, Integer> runnerLives = new HashMap<>();
    private final Set<UUID> eliminatedRunners = new HashSet<>();
    private final Set<UUID> huntersVisitedNether = new HashSet<>();
    private final Set<UUID> huntersReturnedFromNether = new HashSet<>();
    private final Map<UUID, List<ItemStack>> pendingBallReturns = new HashMap<>();
    private final Set<UUID> fallImmune = new HashSet<>();
    private final List<DangerZone> activeZones = new ArrayList<>();
    private final HuntStats stats = new HuntStats();

    private int diamondsMined;
    private int nextDiamondMilestone = 35;
    private boolean flightAwarded;
    private long startedAtMillis;

    public Map<UUID, Role> roles() {
        return roles;
    }

    public Role roleOf(UUID id) {
        return roles.get(id);
    }

    public boolean isHunter(UUID id) {
        return roles.get(id) == Role.HUNTER;
    }

    public boolean isRunner(UUID id) {
        return roles.get(id) == Role.RUNNER;
    }

    public Map<UUID, UUID> hunterTarget() {
        return hunterTarget;
    }

    public Map<UUID, Map<UUID, Location>> runnerLastLocation() {
        return runnerLastLocation;
    }

    public Map<UUID, Integer> runnerLives() {
        return runnerLives;
    }

    public Set<UUID> eliminatedRunners() {
        return eliminatedRunners;
    }

    public Set<UUID> huntersVisitedNether() {
        return huntersVisitedNether;
    }

    public Set<UUID> huntersReturnedFromNether() {
        return huntersReturnedFromNether;
    }

    public Map<UUID, List<ItemStack>> pendingBallReturns() {
        return pendingBallReturns;
    }

    public Set<UUID> fallImmune() {
        return fallImmune;
    }

    public List<DangerZone> activeZones() {
        return activeZones;
    }

    public HuntStats stats() {
        return stats;
    }

    public int diamondsMined() {
        return diamondsMined;
    }

    public void addDiamonds(int amount) {
        diamondsMined += amount;
    }

    // TODO(remove-debug)
    public void setDiamonds(int value) {
        diamondsMined = Math.max(0, value);
    }

    public int nextDiamondMilestone() {
        return nextDiamondMilestone;
    }

    public void setNextDiamondMilestone(int value) {
        nextDiamondMilestone = value;
    }

    public boolean flightAwarded() {
        return flightAwarded;
    }

    public void setFlightAwarded(boolean value) {
        flightAwarded = value;
    }

    public long startedAtMillis() {
        return startedAtMillis;
    }

    public void setStartedAtMillis(long value) {
        startedAtMillis = value;
    }

    /** Active (online, not eliminated) runners. */
    public List<Player> aliveRunners(org.bukkit.Server server) {
        List<Player> result = new ArrayList<>();
        for (Map.Entry<UUID, Role> entry : roles.entrySet()) {
            if (entry.getValue() != Role.RUNNER || eliminatedRunners.contains(entry.getKey())) {
                continue;
            }
            Player player = server.getPlayer(entry.getKey());
            if (player != null && player.isOnline()) {
                result.add(player);
            }
        }
        return result;
    }

    /** Hunters that are online. */
    public List<Player> onlineHunters(org.bukkit.Server server) {
        List<Player> result = new ArrayList<>();
        for (Map.Entry<UUID, Role> entry : roles.entrySet()) {
            if (entry.getValue() != Role.HUNTER) {
                continue;
            }
            Player player = server.getPlayer(entry.getKey());
            if (player != null && player.isOnline()) {
                result.add(player);
            }
        }
        return result;
    }

    public void reset() {
        roles.clear();
        resetHunt();
    }

    /** Clears hunt-specific data but keeps assigned roles. */
    public void resetHunt() {
        hunterTarget.clear();
        runnerLastLocation.clear();
        runnerLives.clear();
        eliminatedRunners.clear();
        huntersVisitedNether.clear();
        huntersReturnedFromNether.clear();
        pendingBallReturns.clear();
        fallImmune.clear();
        activeZones.clear();
        diamondsMined = 0;
        nextDiamondMilestone = 35;
        flightAwarded = false;
        startedAtMillis = 0L;
        stats.reset();
    }
}
