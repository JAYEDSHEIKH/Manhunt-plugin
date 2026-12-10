package io.github.manhunt.metrics;

import io.github.manhunt.BuildInfo;
import io.github.manhunt.ManhuntPlugin;
import org.bstats.bukkit.Metrics;

/** Starts the shaded bStats metrics when an id is configured. */
public final class BStats {

    private static Metrics metrics;

    private BStats() {
    }

    public static void start(ManhuntPlugin plugin) {
        if (!plugin.config().metricsEnabled()) {
            plugin.console().debug("bStats disabled (metrics.enabled=false).");
            return;
        }
        if (BuildInfo.BSTATS_PLUGIN_ID <= 0) {
            plugin.console().debug("bStats skipped: no plugin id configured.");
            return;
        }
        metrics = new Metrics(plugin, BuildInfo.BSTATS_PLUGIN_ID);
    }

    public static void shutdown() {
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
    }
}
