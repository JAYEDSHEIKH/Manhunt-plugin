package io.github.manhunt.hook;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.Participant;
import io.github.manhunt.core.Role;
import io.github.manhunt.ui.HudManager;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/**
 * Every PlaceholderAPI-specific line lives here. Only instantiated when
 * PlaceholderAPI is installed. Non-player participants are never exposed.
 */
public final class PlaceholderApiHook extends PlaceholderExpansion {

    private final ManhuntPlugin plugin;
    private boolean registered;

    public PlaceholderApiHook(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean register() {
        try {
            registered = super.register();
            if (registered) {
                plugin.console().success("PlaceholderAPI hook enabled (%manhunt_...%)");
            } else {
                plugin.console().warn("PlaceholderAPI hook could not register.");
            }
            return registered;
        } catch (Throwable ex) {
            plugin.console().warn("PlaceholderAPI hook failed to load: " + ex.getMessage());
            return false;
        }
    }

    public void unregisterExpansion() {
        if (registered) {
            super.unregister();
            registered = false;
        }
    }

    public boolean isHooked() {
        return registered;
    }

    @Override
    public String getIdentifier() {
        return "manhunt";
    }

    @Override
    public String getAuthor() {
        return "Manhunt";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        String key = params.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "state" -> stateId(plugin.game().state());
            case "role" -> role(player);
            case "target" -> target(player);
            case "distance" -> distance(player);
            case "timer" -> timer();
            case "diamonds" -> String.valueOf(plugin.game().session().diamondsMined());
            case "diamonds_next" -> String.valueOf(plugin.game().session().nextDiamondMilestone());
            case "hunters" -> String.valueOf(realRoleCount(Role.HUNTER));
            case "runners_alive" -> String.valueOf(realRunnersAlive());
            case "wins" -> player == null ? "0" : String.valueOf(plugin.stats().wins(player.getUniqueId()));
            case "deaths" -> player == null ? "0" : String.valueOf(plugin.stats().deaths(player.getUniqueId()));
            default -> null;
        };
    }

    private String role(OfflinePlayer player) {
        if (player == null) {
            return "none";
        }
        Role role = plugin.game().session().roleOf(player.getUniqueId());
        return role == null ? "none" : role.name().toLowerCase(Locale.ROOT);
    }

    private String target(OfflinePlayer player) {
        Player hunter = online(player);
        if (hunter == null || plugin.game().session().roleOf(hunter.getUniqueId()) != Role.HUNTER) {
            return "none";
        }
        Participant target = plugin.compass().resolveTarget(hunter);
        return target == null || !target.isPlayer() ? "none" : target.displayName();
    }

    private String distance(OfflinePlayer player) {
        Player hunter = online(player);
        if (hunter == null || plugin.game().session().roleOf(hunter.getUniqueId()) != Role.HUNTER) {
            return "?";
        }
        Participant target = plugin.compass().resolveTarget(hunter);
        if (target == null || !target.isPlayer() || !target.world().equals(hunter.getWorld())) {
            return "?";
        }
        return String.valueOf(Math.round(Math.sqrt(target.location().distanceSquared(hunter.getLocation()))));
    }

    private String timer() {
        long started = plugin.game().session().startedAtMillis();
        return HudManager.formatDuration(started == 0 ? 0 : System.currentTimeMillis() - started);
    }

    private int realRoleCount(Role role) {
        int count = 0;
        for (Map.Entry<UUID, Role> entry : plugin.game().session().roles().entrySet()) {
            if (entry.getValue() == role && plugin.getServer().getPlayer(entry.getKey()) != null) {
                count++;
            }
        }
        return count;
    }

    private int realRunnersAlive() {
        int count = 0;
        for (Map.Entry<UUID, Role> entry : plugin.game().session().roles().entrySet()) {
            if (entry.getValue() == Role.RUNNER
                    && !plugin.game().session().eliminatedRunners().contains(entry.getKey())
                    && plugin.getServer().getPlayer(entry.getKey()) != null) {
                count++;
            }
        }
        return count;
    }

    private Player online(OfflinePlayer player) {
        return player == null ? null : plugin.getServer().getPlayer(player.getUniqueId());
    }

    private static String stateId(GameState state) {
        return switch (state) {
            case IDLE -> "idle";
            case COUNTDOWN -> "countdown";
            case HEAD_START -> "headstart";
            case RUNNING -> "running";
            case ENDED -> "ended";
        };
    }
}
