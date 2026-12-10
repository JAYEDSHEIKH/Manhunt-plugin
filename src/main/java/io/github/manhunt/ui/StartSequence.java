package io.github.manhunt.ui;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.HuntSession;
import io.github.manhunt.core.Role;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Countdown, titles, sounds and particles around the start of a hunt. */
public final class StartSequence {

    private final ManhuntPlugin plugin;
    private final Set<BukkitTask> tasks = new HashSet<>();

    public StartSequence(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void startCountdown() {
        int total = plugin.config().countdownSeconds();
        int[] remaining = {total};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (remaining[0] <= 0) {
                holder[0].cancel();
                tasks.remove(holder[0]);
                playBeginEffects();
                plugin.game().beginHeadStart();
                return;
            }
            for (Player player : participants()) {
                player.showTitle(Title.title(
                        plugin.messages().raw("hunt.countdown-title",
                                Placeholder.unparsed("seconds", String.valueOf(remaining[0]))),
                        plugin.messages().raw("hunt.countdown-subtitle"),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(200))));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1f);
            }
            remaining[0]--;
        }, 0L, 20L);
        tasks.add(holder[0]);
    }

    private void playBeginEffects() {
        playBeginEffects(participants());
    }

    // TODO(remove-debug)
    public void debugPlayBeginEffects(Player player) {
        playBeginEffects(java.util.List.of(player));
    }

    private void playBeginEffects(Iterable<Player> players) {
        for (Player player : players) {
            if (!player.isOnline()) {
                continue;
            }
            HuntSession session = plugin.game().session();
            Role role = session.roleOf(player.getUniqueId());
            String subtitle = role == Role.HUNTER ? "hunt.begins-subtitle-hunter" : "hunt.begins-subtitle-runner";
            player.showTitle(Title.title(
                    plugin.messages().raw("hunt.begins-title"),
                    plugin.messages().raw(subtitle),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
            player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 1f);
        }
        int[] ticks = {0};
        BukkitTask particleTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            ticks[0] += 4;
            for (Player player : players) {
                if (!player.isOnline()) {
                    continue;
                }
                Location center = player.getLocation();
                for (int i = 0; i < 8; i++) {
                    double angle = (ticks[0] * 0.15) + (i * Math.PI / 4.0);
                    double x = Math.cos(angle) * 1.6;
                    double z = Math.sin(angle) * 1.6;
                    double y = 0.2 + (ticks[0] % 20) * 0.06;
                    player.getWorld().spawnParticle(Particle.END_ROD,
                            center.getX() + x, center.getY() + y, center.getZ() + z, 1, 0, 0, 0, 0);
                    player.getWorld().spawnParticle(Particle.FLAME,
                            center.getX() + x, center.getY() + y, center.getZ() + z, 1, 0, 0, 0, 0);
                }
            }
        }, 0L, 4L);
        tasks.add(particleTask);
        // Cancel the particle task after ~2 seconds.
        BukkitTask canceller = plugin.getServer().getScheduler().runTaskLater(plugin, particleTask::cancel, 42L);
        tasks.add(canceller);
    }

    public void playEndEffects(GameManager.Winner winner) {
        String key = switch (winner) {
            case RUNNERS -> "hunt.winner-runners";
            case HUNTERS -> "hunt.winner-hunters";
            case NONE -> "hunt.winner-none";
        };
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            player.showTitle(Title.title(plugin.messages().raw(key),
                    net.kyori.adventure.text.Component.empty(),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
            player.playSound(player.getLocation(), winner == GameManager.Winner.NONE
                    ? Sound.BLOCK_NOTE_BLOCK_BELL : Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
    }

    private Iterable<Player> participants() {
        return plugin.game().participants();
    }

    public void shutdown() {
        for (BukkitTask task : tasks) {
            task.cancel();
        }
        tasks.clear();
    }

    /** Scheduled tasks owned by this manager, for diagnostics. */
    public int activeTaskCount() {
        return tasks.size();
    }
}
