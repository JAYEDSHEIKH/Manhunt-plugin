package io.github.manhunt.api.event;

import io.github.manhunt.ManhuntPlugin;
import java.util.UUID;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired when a runner loses their last life. */
public final class RunnerEliminatedEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ManhuntPlugin plugin;
    private final UUID runnerId;
    private final String runnerName;
    private final String reason;

    public RunnerEliminatedEvent(ManhuntPlugin plugin, UUID runnerId, String runnerName, String reason) {
        super(false);
        this.plugin = plugin;
        this.runnerId = runnerId;
        this.runnerName = runnerName;
        this.reason = reason;
    }

    public ManhuntPlugin plugin() {
        return plugin;
    }

    public UUID runnerId() {
        return runnerId;
    }

    public String runnerName() {
        return runnerName;
    }

    public String reason() {
        return reason;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
