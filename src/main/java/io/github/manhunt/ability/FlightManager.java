package io.github.manhunt.ability;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.scheduler.BukkitTask;

/** Handles temporary flight and its safe landing. */
public final class FlightManager {

    private static final class FlightState {
        boolean previousAllowFlight;
        int remainingSeconds;
        BukkitTask countdown;
        BukkitTask landingWatch;
        BukkitTask timeout;
    }

    private final ManhuntPlugin plugin;
    private final Map<UUID, FlightState> active = new HashMap<>();
    private final Map<UUID, FlightState> landing = new HashMap<>();

    public FlightManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean use(Player player) {
        if (plugin.game().state() != GameState.RUNNING) {
            plugin.messages().send(player, "ability.not-running");
            return false;
        }
        if (active.containsKey(player.getUniqueId()) || landing.containsKey(player.getUniqueId())) {
            plugin.messages().send(player, "ability.already-flying");
            return false;
        }

        FlightState state = new FlightState();
        state.previousAllowFlight = player.getAllowFlight();
        state.remainingSeconds = plugin.config().flightDurationSeconds();
        active.put(player.getUniqueId(), state);

        player.setAllowFlight(true);
        player.setFlying(true);
        player.showTitle(Title.title(
                plugin.messages().raw("ability.flight-title"),
                plugin.messages().raw("ability.flight-subtitle",
                        Placeholder.unparsed("seconds", String.valueOf(state.remainingSeconds))),
                Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(2), Duration.ofMillis(250))));

        state.countdown = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            state.remainingSeconds--;
            if (state.remainingSeconds <= 0) {
                endFlight(player);
                return;
            }
            player.sendActionBar(plugin.messages().raw("ability.flight-active",
                    Placeholder.unparsed("seconds", String.valueOf(state.remainingSeconds))));
        }, 20L, 20L);
        return true;
    }

    private void endFlight(Player player) {
        FlightState state = active.remove(player.getUniqueId());
        if (state == null) {
            return;
        }
        if (state.countdown != null) {
            state.countdown.cancel();
        }
        if (player.isOnline()) {
            player.setFlying(false);
            player.setAllowFlight(state.previousAllowFlight);
            plugin.messages().send(player, "ability.flight-ended");
        }
        beginFallImmunity(player, state);
    }

    @SuppressWarnings("deprecation")
    private void beginFallImmunity(Player player, FlightState state) {
        landing.put(player.getUniqueId(), state);
        plugin.game().session().fallImmune().add(player.getUniqueId());
        state.landingWatch = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || player.isOnGround() || player.isDead()) {
                clearFallImmunity(player);
            }
        }, 2L, 2L);
        state.timeout = plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> clearFallImmunity(player), plugin.config().fallImmunityTimeoutSeconds() * 20L);
    }

    private void clearFallImmunity(Player player) {
        plugin.game().session().fallImmune().remove(player.getUniqueId());
        FlightState state = landing.remove(player.getUniqueId());
        if (state != null) {
            if (state.landingWatch != null) {
                state.landingWatch.cancel();
            }
            if (state.timeout != null) {
                state.timeout.cancel();
            }
        }
    }

    public boolean isFallImmune(Player player) {
        return plugin.game().session().fallImmune().contains(player.getUniqueId());
    }

    /** Cancels fall damage after flight, then drops immunity (one safe hit). */
    public void handleFallDamage(Player player, EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !isFallImmune(player)) {
            return;
        }
        event.setCancelled(true);
        clearFallImmunity(player);
    }

    public void cleanup(Player player) {
        FlightState flying = active.remove(player.getUniqueId());
        if (flying != null) {
            if (flying.countdown != null) {
                flying.countdown.cancel();
            }
            if (player.isOnline()) {
                player.setFlying(false);
                player.setAllowFlight(flying.previousAllowFlight);
            }
        }
        clearFallImmunity(player);
    }

    public void cleanupAll() {
        for (UUID id : List.copyOf(active.keySet())) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) {
                cleanup(player);
            } else {
                active.remove(id);
            }
        }
        for (UUID id : List.copyOf(landing.keySet())) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) {
                clearFallImmunity(player);
            } else {
                landing.remove(id);
            }
        }
        plugin.game().session().fallImmune().clear();
    }
}
