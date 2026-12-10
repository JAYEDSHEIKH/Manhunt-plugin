package io.github.manhunt.util;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.admin.Setting;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.file.FileConfiguration;

/** Validates user configuration values without changing them. */
public final class ConfigValidator {

    public record Issue(String path, String message) {
    }

    private ConfigValidator() {
    }

    public static List<Issue> validate(ManhuntPlugin plugin, FileConfiguration config) {
        List<Issue> issues = new ArrayList<>();
        for (Setting setting : Setting.ALL) {
            if (!config.contains(setting.path())) {
                continue;
            }
            Object raw = config.get(setting.path());
            switch (setting.type()) {
                case NUMBER -> {
                    if (!(raw instanceof Number number)) {
                        issues.add(new Issue(setting.path(), "expected a number, got " + describe(raw)));
                        break;
                    }
                    double value = number.doubleValue();
                    if (value < setting.min() || value > setting.max()) {
                        issues.add(new Issue(setting.path(), "out of range " + trim(setting.min())
                                + ".." + trim(setting.max()) + " (got " + trim(value) + ")"));
                    }
                }
                case BOOLEAN -> {
                    if (!(raw instanceof Boolean)) {
                        issues.add(new Issue(setting.path(), "expected true/false, got " + describe(raw)));
                    }
                }
                case ENUM -> {
                    String value = String.valueOf(raw);
                    if (!setting.options().contains(value)) {
                        issues.add(new Issue(setting.path(), "unknown value '" + value
                                + "' (allowed: " + String.join(", ", setting.options()) + ")"));
                    }
                }
            }
        }

        String language = config.getString("language", "en");
        if (language != null && !new File(plugin.getDataFolder(), "lang/" + language + ".yml").exists()) {
            issues.add(new Issue("language", "no lang/" + language + ".yml - falling back to en"));
        }

        String countMode = config.getString("abilities.danger-zone.count-mode", "TEAM_TOTAL");
        if (countMode != null && !List.of("TEAM_TOTAL", "PER_HUNTER").contains(
                countMode.toUpperCase(Locale.ROOT))) {
            issues.add(new Issue("abilities.danger-zone.count-mode",
                    "unknown value '" + countMode + "' (allowed: TEAM_TOTAL, PER_HUNTER)"));
        }

        material(issues, config, "abilities.danger-zone.item");
        material(issues, config, "abilities.flight.item");
        sound(issues, config, "sounds.success");
        sound(issues, config, "sounds.deny");

        for (String key : List.of("links.docs", "links.support")) {
            String value = config.getString(key, "");
            if (value != null && !value.isBlank() && !value.startsWith("http://") && !value.startsWith("https://")) {
                issues.add(new Issue(key, "must be an http(s) URL or empty"));
            }
        }

        int maxTier = config.getInt("abilities.danger-zone.max-tier", 3);
        for (int tier = 1; tier <= maxTier; tier++) {
            String base = "abilities.danger-zone.tiers.tier-" + tier;
            if (!config.contains(base + ".duration-seconds")) {
                issues.add(new Issue(base, "missing tier definition (max-tier is " + maxTier + ")"));
                continue;
            }
            int duration = config.getInt(base + ".duration-seconds");
            int interval = config.getInt(base + ".strike-interval-ticks");
            if (duration < 1 || duration > 3600) {
                issues.add(new Issue(base + ".duration-seconds", "out of range 1..3600 (got " + duration + ")"));
            }
            if (interval < 1 || interval > 200) {
                issues.add(new Issue(base + ".strike-interval-ticks", "out of range 1..200 (got " + interval + ")"));
            }
        }
        return issues;
    }

    private static void material(List<Issue> issues, FileConfiguration config, String path) {
        String raw = config.getString(path);
        if (raw != null && Material.matchMaterial(raw) == null) {
            issues.add(new Issue(path, "unknown material '" + raw + "'"));
        }
    }

    private static void sound(List<Issue> issues, FileConfiguration config, String path) {
        String raw = config.getString(path, "");
        if (raw == null || raw.isBlank()) {
            return;
        }
        try {
            NamespacedKey key = raw.contains(":") ? NamespacedKey.fromString(raw) : NamespacedKey.minecraft(raw);
            if (key == null || Registry.SOUNDS.get(key) == null) {
                issues.add(new Issue(path, "unknown sound '" + raw + "'"));
            }
        } catch (IllegalArgumentException ex) {
            issues.add(new Issue(path, "invalid sound '" + raw + "'"));
        }
    }

    private static String describe(Object raw) {
        return raw == null ? "nothing" : raw.getClass().getSimpleName().toLowerCase(Locale.ROOT);
    }

    private static String trim(double value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }
}
