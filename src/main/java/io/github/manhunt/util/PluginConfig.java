package io.github.manhunt.util;

import io.github.manhunt.ManhuntPlugin;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

/** Typed wrapper around config.yml. */
public final class PluginConfig {

    public record ZoneTier(int durationSeconds, int strikeIntervalTicks) {
    }

    private final ManhuntPlugin plugin;

    public PluginConfig(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    public void reload() {
        plugin.reloadConfig();
    }

    // hunt
    public int countdownSeconds() {
        return clamp(cfg().getInt("hunt.countdown-seconds", 5), 0, 3600);
    }

    public int headStartSeconds() {
        return clamp(cfg().getInt("hunt.head-start-seconds", 30), 0, 3600);
    }

    public boolean freezeHuntersDuringHeadStart() {
        return cfg().getBoolean("hunt.freeze-hunters-during-head-start", true);
    }

    public int minHunters() {
        return clamp(cfg().getInt("hunt.min-hunters", 1), 0, 100);
    }

    public int minRunners() {
        return clamp(cfg().getInt("hunt.min-runners", 1), 0, 100);
    }

    // runners
    public int runnerLives() {
        return clamp(cfg().getInt("runners.lives", 1), 1, 100);
    }

    public GameMode eliminatedGamemode() {
        String raw = cfg().getString("runners.eliminated-gamemode", "SPECTATOR");
        try {
            return GameMode.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            warn("Invalid game mode '" + raw + "' for runners.eliminated-gamemode, using SPECTATOR");
            return GameMode.SPECTATOR;
        }
    }

    public int disconnectGraceSeconds() {
        return clamp(cfg().getInt("runners.disconnect-grace-seconds", 60), 0, 3600);
    }

    // compass
    public int compassUpdateTicks() {
        return clamp(cfg().getInt("compass.update-ticks", 20), 1, 1200);
    }

    public boolean compassShowDistance() {
        return cfg().getBoolean("compass.show-distance", true);
    }

    public boolean blockMovingToContainers() {
        return cfg().getBoolean("compass.block-moving-to-containers", true);
    }

    // effects
    public boolean showEffectParticles() {
        return cfg().getBoolean("effects.show-particles", false);
    }

    public boolean showEffectIcon() {
        return cfg().getBoolean("effects.show-icon", true);
    }

    // danger zone
    public Material dangerZoneItem() {
        return material("abilities.danger-zone.item", Material.HEART_OF_THE_SEA);
    }

    public int diamondsPerTier() {
        return clamp(cfg().getInt("abilities.danger-zone.diamonds-per-tier", 35), 1, 100000);
    }

    public int maxTier() {
        return clamp(cfg().getInt("abilities.danger-zone.max-tier", 3), 1, 10);
    }

    public int zoneSize() {
        return clamp(cfg().getInt("abilities.danger-zone.zone-size", 20), 1, 128);
    }

    public int zoneVerticalRange() {
        return clamp(cfg().getInt("abilities.danger-zone.vertical-range", 24), 1, 256);
    }

    public int runnerChance() {
        return clamp(cfg().getInt("abilities.danger-zone.chance-percent.runner", 10), 0, 100);
    }

    public int hunterChance() {
        return clamp(cfg().getInt("abilities.danger-zone.chance-percent.hunter", 20), 0, 100);
    }

    public double damageHearts() {
        double value = cfg().getDouble("abilities.danger-zone.damage-hearts", 1.0);
        if (!Double.isFinite(value)) {
            warn("Invalid damage-hearts (NaN/infinite), using 1.0");
            return 1.0;
        }
        return Math.max(0.0, Math.min(100.0, value));
    }

    public int maxActiveZones() {
        return clamp(cfg().getInt("abilities.danger-zone.max-active-zones", 3), 1, 50);
    }

    public ZoneTier zoneTier(int tier) {
        int clamped = Math.min(Math.max(1, tier), maxTier());
        String base = "abilities.danger-zone.tiers.tier-" + clamped;
        int duration = clamp(cfg().getInt(base + ".duration-seconds", 15 + (clamped - 1) * 5), 1, 3600);
        int interval = clamp(cfg().getInt(base + ".strike-interval-ticks", Math.max(5, 25 - clamped * 5)), 1, 200);
        return new ZoneTier(duration, interval);
    }

    // flight
    public Material flightItem() {
        return material("abilities.flight.item", Material.FEATHER);
    }

    public int flightDurationSeconds() {
        return clamp(cfg().getInt("abilities.flight.duration-seconds", 10), 1, 3600);
    }

    public boolean flightRepeatable() {
        return cfg().getBoolean("abilities.flight.repeatable", false);
    }

    public int fallImmunityTimeoutSeconds() {
        return clamp(cfg().getInt("abilities.flight.fall-immunity-timeout-seconds", 30), 1, 3600);
    }

    // logging / stats
    public boolean debug() {
        return cfg().getBoolean("logging.debug", false);
    }

    public boolean fancyLogging() {
        return cfg().getBoolean("logging.fancy", true);
    }

    public boolean statsEnabled() {
        return cfg().getBoolean("stats.enabled", true);
    }

    // language / integrations / feedback
    public String language() {
        String value = cfg().getString("language", "en");
        return value == null || value.isBlank() ? "en" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public boolean updatesCheck() {
        return cfg().getBoolean("updates.check", false);
    }

    public boolean metricsEnabled() {
        return cfg().getBoolean("metrics.enabled", true);
    }

    public String successSound() {
        return cfg().getString("sounds.success", "minecraft:entity.experience_orb.pickup");
    }

    public String denySound() {
        return cfg().getString("sounds.deny", "minecraft:block.note_block.bass");
    }

    public String docsLink() {
        return cfg().getString("links.docs", "");
    }

    public String supportLink() {
        return cfg().getString("links.support", "");
    }

    // TODO(remove-debug)
    public boolean debugCommandsEnabled() {
        return cfg().getBoolean("debug.commands-enabled", false);
    }

    private Material material(String path, Material fallback) {
        String raw = cfg().getString(path);
        if (raw == null) {
            return fallback;
        }
        Material match = Material.matchMaterial(raw);
        if (match == null) {
            warn("Invalid material '" + raw + "' at " + path + ", using " + fallback);
            return fallback;
        }
        return match;
    }

    private void warn(String message) {
        if (plugin.console() != null) {
            plugin.console().warn(message);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
