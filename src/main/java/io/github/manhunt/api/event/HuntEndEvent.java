package io.github.manhunt.api.event;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.HuntSession;
import io.github.manhunt.core.Role;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired when a hunt ends, before cleanup, with the winner, duration and a
 * read-only snapshot of the hunt counters. Listeners cannot mutate the live
 * session.
 */
public final class HuntEndEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ManhuntPlugin plugin;
    private final GameManager.Winner winner;
    private final long durationMillis;
    private final int diamondsMined;
    private final int zoneHits;
    private final int deaths;
    private final int hunters;
    private final int runners;
    private final Map<UUID, Role> roles;

    public HuntEndEvent(ManhuntPlugin plugin, GameManager.Winner winner,
                        long durationMillis, HuntSession session) {
        super(false);
        this.plugin = plugin;
        this.winner = winner;
        this.durationMillis = durationMillis;
        this.diamondsMined = session.diamondsMined();
        this.zoneHits = session.stats().zoneHits();
        this.deaths = session.stats().deaths().values().stream().mapToInt(Integer::intValue).sum();
        this.roles = Collections.unmodifiableMap(new LinkedHashMap<>(session.roles()));
        int hunterCount = 0;
        int runnerCount = 0;
        for (Role role : roles.values()) {
            if (role == Role.HUNTER) {
                hunterCount++;
            } else if (role == Role.RUNNER) {
                runnerCount++;
            }
        }
        this.hunters = hunterCount;
        this.runners = runnerCount;
    }

    public ManhuntPlugin plugin() {
        return plugin;
    }

    public GameManager.Winner winner() {
        return winner;
    }

    public long durationMillis() {
        return durationMillis;
    }

    public int diamondsMined() {
        return diamondsMined;
    }

    public int zoneHits() {
        return zoneHits;
    }

    public int deaths() {
        return deaths;
    }

    public int hunters() {
        return hunters;
    }

    public int runners() {
        return runners;
    }

    /** Immutable copy of the roles at hunt end. */
    public Map<UUID, Role> roles() {
        return roles;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
