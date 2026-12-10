package io.github.manhunt.api.event;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.ability.AbilityType;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired whenever a player receives an ability ball. */
public final class AbilityAwardEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ManhuntPlugin plugin;
    private final Player player;
    private final AbilityType ability;
    private final int tier;
    private final String source;

    public AbilityAwardEvent(ManhuntPlugin plugin, Player player, AbilityType ability, int tier, String source) {
        super(false);
        this.plugin = plugin;
        this.player = player;
        this.ability = ability;
        this.tier = tier;
        this.source = source;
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

    /** Where the award came from: milestone, flight, admin or debug. */
    public String source() {
        return source;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
