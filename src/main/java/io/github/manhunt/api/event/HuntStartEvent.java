package io.github.manhunt.api.event;

import io.github.manhunt.ManhuntPlugin;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired when a hunt is created and enters its countdown. */
public final class HuntStartEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ManhuntPlugin plugin;

    public HuntStartEvent(ManhuntPlugin plugin) {
        super(false);
        this.plugin = plugin;
    }

    public ManhuntPlugin plugin() {
        return plugin;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
