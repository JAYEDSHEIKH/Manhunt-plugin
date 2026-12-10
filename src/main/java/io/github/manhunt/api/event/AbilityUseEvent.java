package io.github.manhunt.api.event;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.ability.AbilityType;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired before an ability ball is used. Cancelling keeps the ball in the inventory. */
public final class AbilityUseEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ManhuntPlugin plugin;
    private final Player player;
    private final AbilityType ability;
    private final int tier;
    private boolean cancelled;

    public AbilityUseEvent(ManhuntPlugin plugin, Player player, AbilityType ability, int tier) {
        super(false);
        this.plugin = plugin;
        this.player = player;
        this.ability = ability;
        this.tier = tier;
    }

    public ManhuntPlugin plugin() {
        return plugin;
    }

    public Player player() {
        return player;
    }

    public AbilityType ability() {
        return ability;
    }

    public int tier() {
        return tier;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
