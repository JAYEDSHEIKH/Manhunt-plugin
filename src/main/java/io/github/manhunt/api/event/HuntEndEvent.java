package io.github.manhunt.api.event;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.HuntSession;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired when a hunt ends, before cleanup, with the winner and duration. */
public final class HuntEndEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ManhuntPlugin plugin;
    private final GameManager.Winner winner;
    private final long durationMillis;
    private final HuntSession session;

    public HuntEndEvent(ManhuntPlugin plugin, GameManager.Winner winner,
                        long durationMillis, HuntSession session) {
        super(false);
        this.plugin = plugin;
        this.winner = winner;
        this.durationMillis = durationMillis;
        this.session = session;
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

    public HuntSession session() {
        return session;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
