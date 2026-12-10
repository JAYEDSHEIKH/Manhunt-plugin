package io.github.manhunt.ui;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.HuntSession;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Action bar and boss bar information. */
public final class HudManager {

    private final ManhuntPlugin plugin;
    private final BossBar bossBar = BossBar.bossBar(
            Component.text("Diamonds", NamedTextColor.GOLD), 0f,
            BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    private final java.util.Set<java.util.UUID> bossBarShown = new java.util.HashSet<>();
    private BukkitTask task;

    public HudManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (task != null) {
            task.cancel();
        }
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private void tick() {
        HuntSession session = plugin.game().session();
        if (plugin.game().state() != GameState.RUNNING) {
            return;
        }
        updateDiamondProgress();
        String elapsed = formatDuration(System.currentTimeMillis() - session.startedAtMillis());
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (session.isHunter(player.getUniqueId())) {
                player.showBossBar(bossBar);
                bossBarShown.add(player.getUniqueId());
            } else {
                player.hideBossBar(bossBar);
                bossBarShown.remove(player.getUniqueId());
                if (session.isRunner(player.getUniqueId())) {
                    player.sendActionBar(Component.text(elapsed, NamedTextColor.AQUA));
                }
            }
        }
    }

    public void updateDiamondProgress() {
        HuntSession session = plugin.game().session();
        int perTier = plugin.config().diamondsPerTier();
        int intoTier = perTier - Math.max(0, session.nextDiamondMilestone() - session.diamondsMined());
        intoTier = Math.min(perTier, Math.max(0, intoTier));
        bossBar.name(Component.text("Diamonds " + intoTier + " / " + perTier, NamedTextColor.GOLD));
        bossBar.progress(Math.min(1f, intoTier / (float) perTier));
    }

    public void hideFor(Player player) {
        player.hideBossBar(bossBar);
        bossBarShown.remove(player.getUniqueId());
    }

    // TODO(remove-debug)
    public boolean isBossBarShown(Player player) {
        return bossBarShown.contains(player.getUniqueId());
    }

    public void hideAll() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            hideFor(player);
        }
        bossBarShown.clear();
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        hideAll();
    }

    /** Scheduled tasks owned by this manager, for diagnostics. */
    public int activeTaskCount() {
        return task == null ? 0 : 1;
    }

    public static String formatDuration(long millis) {
        long seconds = Math.max(0, millis / 1000);
        long minutes = TimeUnit.SECONDS.toMinutes(seconds);
        long rest = seconds % 60;
        return String.format("%02d:%02d", minutes, rest);
    }

    public static Duration duration(long millis) {
        return Duration.ofMillis(millis);
    }
}
