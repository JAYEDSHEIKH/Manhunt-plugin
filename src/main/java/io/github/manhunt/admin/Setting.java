package io.github.manhunt.admin;

import java.util.List;
import org.bukkit.configuration.file.FileConfiguration;

public record Setting(String path, String label, Type type, double step,
                      double min, double max, List<String> options,
                      Object defaultValue, boolean nextHunt) {

    public enum Type { NUMBER, BOOLEAN, ENUM }

    public static final List<Setting> ALL = List.of(
            new Setting("hunt.countdown-seconds", "Countdown seconds", Type.NUMBER, 1, 0, 60, List.of(), 5, false),
            new Setting("hunt.head-start-seconds", "Head start seconds", Type.NUMBER, 1, 0, 300, List.of(), 30, false),
            new Setting("hunt.freeze-hunters-during-head-start", "Freeze hunters", Type.BOOLEAN, 1, 0, 1, List.of(), true, false),
            new Setting("hunt.min-hunters", "Min hunters", Type.NUMBER, 1, 0, 20, List.of(), 1, true),
            new Setting("hunt.min-runners", "Min runners", Type.NUMBER, 1, 0, 20, List.of(), 1, true),
            new Setting("runners.lives", "Runner lives", Type.NUMBER, 1, 1, 20, List.of(), 1, true),
            new Setting("runners.eliminated-gamemode", "Eliminated mode", Type.ENUM, 1, 0, 1,
                    List.of("SPECTATOR", "SURVIVAL", "ADVENTURE", "CREATIVE"), "SPECTATOR", false),
            new Setting("runners.disconnect-grace-seconds", "Disconnect grace", Type.NUMBER, 5, 0, 600, List.of(), 60, false),
            new Setting("compass.update-ticks", "Compass update ticks", Type.NUMBER, 1, 1, 200, List.of(), 20, false),
            new Setting("compass.show-distance", "Compass distance", Type.BOOLEAN, 1, 0, 1, List.of(), true, false),
            new Setting("compass.block-moving-to-containers", "Block compass storage", Type.BOOLEAN, 1, 0, 1, List.of(), true, false),
            new Setting("effects.show-particles", "Perk particles", Type.BOOLEAN, 1, 0, 1, List.of(), false, false),
            new Setting("effects.show-icon", "Perk icon", Type.BOOLEAN, 1, 0, 1, List.of(), true, false),
            new Setting("abilities.danger-zone.diamonds-per-tier", "Diamonds per tier", Type.NUMBER, 1, 1, 500, List.of(), 35, true),
            new Setting("abilities.danger-zone.max-tier", "Max zone tier", Type.NUMBER, 1, 1, 10, List.of(), 3, true),
            new Setting("abilities.danger-zone.zone-size", "Zone size", Type.NUMBER, 2, 2, 64, List.of(), 20, true),
            new Setting("abilities.danger-zone.vertical-range", "Zone vertical range", Type.NUMBER, 2, 1, 128, List.of(), 24, true),
            new Setting("abilities.danger-zone.chance-percent.runner", "Zone runner chance", Type.NUMBER, 1, 0, 100, List.of(), 10, true),
            new Setting("abilities.danger-zone.chance-percent.hunter", "Zone hunter chance", Type.NUMBER, 1, 0, 100, List.of(), 20, true),
            new Setting("abilities.danger-zone.damage-hearts", "Zone damage", Type.NUMBER, 0.5, 0, 20, List.of(), 1.0, true),
            new Setting("abilities.danger-zone.max-active-zones", "Max active zones", Type.NUMBER, 1, 1, 20, List.of(), 3, true),
            new Setting("abilities.flight.duration-seconds", "Flight seconds", Type.NUMBER, 1, 1, 120, List.of(), 10, true),
            new Setting("abilities.flight.repeatable", "Flight repeatable", Type.BOOLEAN, 1, 0, 1, List.of(), false, true),
            new Setting("abilities.flight.fall-immunity-timeout-seconds", "Fall immunity", Type.NUMBER, 1, 1, 120, List.of(), 30, false),
            new Setting("logging.debug", "Debug logging", Type.BOOLEAN, 1, 0, 1, List.of(), false, false),
            new Setting("logging.fancy", "Fancy logging", Type.BOOLEAN, 1, 0, 1, List.of(), true, false),
            new Setting("stats.enabled", "Stats enabled", Type.BOOLEAN, 1, 0, 1, List.of(), true, false)
    );

    public Object value(FileConfiguration config) {
        return switch (type) {
            case NUMBER -> path.contains("damage-hearts") ? config.getDouble(path)
                    : (double) config.getInt(path);
            case BOOLEAN -> config.getBoolean(path);
            case ENUM -> config.getString(path, String.valueOf(defaultValue));
        };
    }

    public String displayValue(FileConfiguration config) {
        Object value = value(config);
        if (type == Type.NUMBER) {
            double number = ((Number) value).doubleValue();
            return number == Math.rint(number) ? String.valueOf((int) number) : String.valueOf(number);
        }
        return String.valueOf(value);
    }

    public Object next(FileConfiguration config, boolean right, boolean shift) {
        Object current = value(config);
        return switch (type) {
            case BOOLEAN -> !(Boolean) current;
            case ENUM -> {
                int index = options.indexOf(String.valueOf(current));
                int delta = right ? 1 : -1;
                int next = Math.floorMod(index + delta, options.size());
                yield options.get(next);
            }
            case NUMBER -> {
                double delta = step * (shift ? 10 : 1) * (right ? 1 : -1);
                double next = ((Number) current).doubleValue() + delta;
                next = Math.max(min, Math.min(max, next));
                yield path.contains("damage-hearts") ? next : (int) Math.round(next);
            }
        };
    }
}
