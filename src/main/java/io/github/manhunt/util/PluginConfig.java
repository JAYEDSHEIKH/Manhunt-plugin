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
        return cfg().getInt("hunt.countdown-seconds", 5);
    }

    public int headStartSeconds() {
        return cfg().getInt("hunt.head-start-seconds", 30);
    }

    public boolean freezeHuntersDuringHeadStart() {
        return cfg().getBoolean("hunt.freeze-hunters-during-head-start", true);
    }

    public int minHunters() {
        return cfg().getInt("hunt.min-hunters", 1);
    }

    public int minRunners() {
        return cfg().getInt("hunt.min-runners", 1);
    }

    // runners
    public int runnerLives() {
        return Math.max(1, cfg().getInt("runners.lives", 1));
    }

    public GameMode eliminatedGamemode() {
        String raw = cfg().getString("runners.eliminated-gamemode", "SPECTATOR");
        try {
            return GameMode.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return GameMode.SPECTATOR;
        }
    }

    public int disconnectGraceSeconds() {
        return cfg().getInt("runners.disconnect-grace-seconds", 60);
    }

    // compass
    public int compassUpdateTicks() {
        return Math.max(1, cfg().getInt("compass.update-ticks", 20));
    }

    public String compassItemName() {
        return cfg().getString("compass.item-name", "<gold><bold>Runner Tracker");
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
        return Math.max(1, cfg().getInt("abilities.danger-zone.diamonds-per-tier", 35));
    }

    public int maxTier() {
        return Math.max(1, cfg().getInt("abilities.danger-zone.max-tier", 3));
    }

    public int zoneSize() {
        return Math.max(1, cfg().getInt("abilities.danger-zone.zone-size", 20));
    }

    public int zoneVerticalRange() {
        return Math.max(1, cfg().getInt("abilities.danger-zone.vertical-range", 24));
    }

    public int runnerChance() {
        return cfg().getInt("abilities.danger-zone.chance-percent.runner", 10);
    }

    public int hunterChance() {
        return cfg().getInt("abilities.danger-zone.chance-percent.hunter", 20);
    }

    public double damageHearts() {
        return cfg().getDouble("abilities.danger-zone.damage-hearts", 1.0);
    }

    public int maxActiveZones() {
        return Math.max(1, cfg().getInt("abilities.danger-zone.max-active-zones", 3));
    }

    public ZoneTier zoneTier(int tier) {
        int clamped = Math.min(Math.max(1, tier), maxTier());
        String base = "abilities.danger-zone.tiers.tier-" + clamped;
        int duration = cfg().getInt(base + ".duration-seconds", 15 + (clamped - 1) * 5);
        int interval = cfg().getInt(base + ".strike-interval-ticks", Math.max(5, 25 - clamped * 5));
        return new ZoneTier(duration, interval);
    }

    // flight
    public Material flightItem() {
        return material("abilities.flight.item", Material.FEATHER);
    }

    public int flightDurationSeconds() {
        return cfg().getInt("abilities.flight.duration-seconds", 10);
    }

    public boolean flightRepeatable() {
        return cfg().getBoolean("abilities.flight.repeatable", false);
    }

    public int fallImmunityTimeoutSeconds() {
        return cfg().getInt("abilities.flight.fall-immunity-timeout-seconds", 30);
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

    private Material material(String path, Material fallback) {
        String raw = cfg().getString(path);
        if (raw == null) {
            return fallback;
        }
        Material match = Material.matchMaterial(raw);
        return match == null ? fallback : match;
    }
}
