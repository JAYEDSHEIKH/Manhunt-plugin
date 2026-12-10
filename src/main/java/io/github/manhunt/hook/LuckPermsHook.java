package io.github.manhunt.hook;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.Role;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.context.ContextCalculator;
import net.luckperms.api.context.ContextConsumer;
import net.luckperms.api.context.ContextSet;
import net.luckperms.api.context.MutableContextSet;
import org.bukkit.entity.Player;

/**
 * Every LuckPerms-specific line lives here. The class is only instantiated when
 * the LuckPerms plugin is present.
 */
public final class LuckPermsHook implements ContextCalculator<Player> {

    private final ManhuntPlugin plugin;
    private LuckPerms luckPerms;
    private boolean registered;

    public LuckPermsHook(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean register() {
        try {
            luckPerms = LuckPermsProvider.get();
            luckPerms.getContextManager().registerCalculator(this);
            registered = true;
            plugin.console().success("LuckPerms hook enabled (manhunt:state, manhunt:role contexts)");
            return true;
        } catch (Exception ex) {
            plugin.console().warn("LuckPerms hook failed to load: " + ex.getMessage());
            return false;
        }
    }

    public void unregister() {
        if (registered && luckPerms != null) {
            luckPerms.getContextManager().unregisterCalculator(this);
            registered = false;
        }
    }

    public boolean isRegistered() {
        return registered;
    }

    /**
     * Asks LuckPerms to recalculate a player's contexts immediately. Rules using
     * manhunt:role or manhunt:state therefore apply without waiting for a cache
     * expiry. All LuckPerms API calls stay inside this class.
     */
    public void signalContextUpdate(Player player) {
        if (!registered || luckPerms == null || player == null || !player.isOnline()) {
            return;
        }
        try {
            luckPerms.getContextManager().signalContextUpdate(player);
        } catch (RuntimeException ex) {
            plugin.console().debug("LuckPerms context update failed for "
                    + player.getName() + ": " + ex.getMessage());
        }
    }

    @Override
    public void calculate(Player player, ContextConsumer consumer) {
        consumer.accept("manhunt:state", stateId(plugin.game().state()));
        Role role = plugin.game().session().roleOf(player.getUniqueId());
        consumer.accept("manhunt:role", role == null ? "none" : role.name().toLowerCase(java.util.Locale.ROOT));
    }

    @Override
    public ContextSet estimatePotentialContexts() {
        MutableContextSet set = MutableContextSet.create();
        for (String value : java.util.List.of("idle", "countdown", "headstart", "running", "ended")) {
            set.add("manhunt:state", value);
        }
        for (String value : java.util.List.of("hunter", "runner", "none")) {
            set.add("manhunt:role", value);
        }
        return set;
    }

    private static String stateId(io.github.manhunt.core.GameState state) {
        return switch (state) {
            case IDLE -> "idle";
            case COUNTDOWN -> "countdown";
            case HEAD_START -> "headstart";
            case RUNNING -> "running";
            case ENDED -> "ended";
        };
    }
}
