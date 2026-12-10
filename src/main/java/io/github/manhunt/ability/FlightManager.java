package io.github.manhunt.ability;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.scheduler.BukkitTask;

/** Handles temporary flight and its safe landing. */
public final class FlightManager {

    private static final class FlightState {
        boolean previousAllowFlight;
        int remainingSeconds;
        BukkitTask countdown;
        BukkitTask trail;
        BukkitTask landingWatch;
        BukkitTask timeout;
    }

    private final ManhuntPlugin plugin;
    private final Map<UUID, FlightState> active = new HashMap<>();
    private final Map<UUID, FlightState> landing = new HashMap<>();
    private final Set<UUID> used = new HashSet<>();

    public FlightManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean use(Player player) {
        if (plugin.game().state() != GameState.RUNNING) {
            plugin.messages().send(player, "ability.not-running");
            return false;
        }
        if (!plugin.game().session().isHunter(player.getUniqueId()) || !plugin.game().isActiveParticipant(player)) {
            plugin.messages().send(player, "ability.hunters-only");
            return false;
        }
        if (active.containsKey(player.getUniqueId()) || landing.containsKey(player.getUniqueId())) {
            plugin.messages().send(player, "ability.already-flying");
            return false;
        }
        if (!plugin.config().flightRepeatable() && used.contains(player.getUniqueId())) {
            plugin.messages().send(player, "ability.flight-used");
            return false;
        }
        used.add(player.getUniqueId());
        return beginFlight(player, plugin.config().flightDurationSeconds());
    }

    // TODO(remove-debug)
    public boolean debugUse(Player player, int seconds) {
        if (plugin.game().state() != GameState.RUNNING) {
            plugin.messages().send(player, "ability.not-running");
            return false;
        }
        if (!plugin.game().session().isHunter(player.getUniqueId()) || !plugin.game().isActiveParticipant(player)) {
            plugin.messages().send(player, "ability.hunters-only");
            return false;
        }
        if (active.containsKey(player.getUniqueId()) || landing.containsKey(player.getUniqueId())) {
            plugin.messages().send(player, "ability.already-flying");
            return false;
        }
        return beginFlight(player, Math.max(1, Math.min(3600, seconds)));
    }

    // TODO(remove-debug)
    public boolean hasFlightState(UUID id) {
        return active.containsKey(id) || landing.containsKey(id);
    }

    private boolean beginFlight(Player player, int seconds) {
        if (!player.isOnline()) {
            return false;
        }
        FlightState state = new FlightState();
        state.previousAllowFlight = player.getAllowFlight();
        state.remainingSeconds = seconds;
        active.put(player.getUniqueId(), state);

        player.setAllowFlight(true);
        player.setFlying(true);
        player.showTitle(Title.title(
                plugin.messages().raw("ability.flight-title"),
                plugin.messages().raw("ability.flight-subtitle",
                        Placeholder.unparsed("seconds", String.valueOf(state.remainingSeconds))),
                Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(2), Duration.ofMillis(250))));
        player.sendActionBar(plugin.messages().raw("ability.flight-active",
                Placeholder.unparsed("seconds", String.valueOf(state.remainingSeconds))));

        state.countdown = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            state.remainingSeconds--;
            if (state.remainingSeconds <= 0) {
                endFlight(player);
                return;
            }
            player.sendActionBar(plugin.messages().raw("ability.flight-active",
                    Placeholder.unparsed("seconds", String.valueOf(state.remainingSeconds))));
        }, 20L, 20L);
        state.trail = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (player.isOnline()) {
                player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation(),
                        2, 0.08, 0.08, 0.08, 0.0);
            }
        }, 0L, 5L);
        plugin.console().event("Flight started for " + player.getName() + " (" + state.remainingSeconds + "s)");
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
        if (state.trail != null) {
            state.trail.cancel();
        }
        if (player.isOnline()) {
            restoreFlight(player, state);
            plugin.messages().send(player, "ability.flight-ended");
        }
        beginFallImmunity(player, state);
    }

    /**
     * Leaves Creative/Spectator flight state untouched; only restores the previous state for
     * modes where the plugin actually changed it.
     */
    private void restoreFlight(Player player, FlightState state) {
        GameMode mode = player.getGameMode();
        if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
            return;
        }
        player.setFlying(false);
        player.setAllowFlight(state.previousAllowFlight);
    }

    @SuppressWarnings("deprecation")
    private void beginFallImmunity(Player player, FlightState state) {
        if (!player.isOnline() || player.isDead() || player.isOnGround()) {
            clearFallImmunity(player);
            return;
        }
        landing.put(player.getUniqueId(), state);
        plugin.game().session().fallImmune().add(player.getUniqueId());
        int[] graceTicks = {10};
        state.landingWatch = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || player.isDead()) {
                clearFallImmunity(player);
                return;
            }
            if (graceTicks[0] > 0) {
                graceTicks[0] -= 2;
                return;
            }
            if (player.isOnGround()) {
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
            if (flying.trail != null) {
                flying.trail.cancel();
            }
            if (player.isOnline()) {
                restoreFlight(player, flying);
            }
        }
        clearFallImmunity(player);
    }

    /** Clears the per-hunt flight usage so a new hunt can award flight again. */
    public void resetForHunt() {
        used.clear();
    }

    public void cleanupAll() {
        for (UUID id : List.copyOf(active.keySet())) {
            FlightState state = active.remove(id);
            if (state == null) {
                continue;
            }
            if (state.countdown != null) {
                state.countdown.cancel();
            }
            if (state.trail != null) {
                state.trail.cancel();
            }
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) {
                restoreFlight(player, state);
            }
        }
        for (UUID id : List.copyOf(landing.keySet())) {
            FlightState state = landing.remove(id);
            if (state == null) {
                continue;
            }
            if (state.landingWatch != null) {
                state.landingWatch.cancel();
            }
            if (state.timeout != null) {
                state.timeout.cancel();
            }
        }
        plugin.game().session().fallImmune().clear();
    }

    /** Scheduled tasks owned by this manager, for diagnostics. */
    public int activeTaskCount() {
        int count = 0;
        for (FlightState state : active.values()) {
            count += tasksOf(state);
        }
        for (FlightState state : landing.values()) {
            count += tasksOf(state);
        }
        return count;
    }

    private static int tasksOf(FlightState state) {
        int count = 0;
        if (state.countdown != null) {
            count++;
        }
        if (state.trail != null) {
            count++;
        }
        if (state.landingWatch != null) {
            count++;
        }
        if (state.timeout != null) {
            count++;
        }
        return count;
    }
}
