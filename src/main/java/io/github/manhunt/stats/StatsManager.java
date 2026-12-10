package io.github.manhunt.stats;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.HuntSession;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** Cumulative stats in plugins/Manhunt/stats.yml. */
public final class StatsManager {

    private final ManhuntPlugin plugin;
    private File file;
    private FileConfiguration data;

    public StatsManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        file = new File(plugin.getDataFolder(), "stats.yml");
        data = YamlConfiguration.loadConfiguration(file);
    }

    public void recordHunt(GameManager.Winner winner, HuntSession session, long durationMillis) {
        if (data == null) {
            return;
        }
        data.set("hunts-played", data.getInt("hunts-played", 0) + 1);
        if (winner == GameManager.Winner.RUNNERS) {
            data.set("wins.runners", data.getInt("wins.runners", 0) + 1);
            data.set("losses.hunters", data.getInt("losses.hunters", 0) + 1);
        } else if (winner == GameManager.Winner.HUNTERS) {
            data.set("wins.hunters", data.getInt("wins.hunters", 0) + 1);
            data.set("losses.runners", data.getInt("losses.runners", 0) + 1);
        }
        int deaths = session.stats().deaths().values().stream().mapToInt(Integer::intValue).sum();
        data.set("deaths", data.getInt("deaths", 0) + deaths);
        data.set("diamonds-mined", data.getInt("diamonds-mined", 0) + session.diamondsMined());
        data.set("zone-hits", data.getInt("zone-hits", 0) + session.stats().zoneHits());
        data.set("last-hunt.duration-millis", durationMillis);
        data.set("last-hunt.winner", winner.name());
        save();
    }

    public void save() {
        if (data == null || file == null) {
            return;
        }
        try {
            data.save(file);
        } catch (IOException ex) {
            plugin.console().error("Could not save stats.yml: " + ex.getMessage());
        }
    }

    // TODO(remove-debug)
    public Map<String, Object> debugSnapshot() {
        Map<String, Object> result = new LinkedHashMap<>();
        if (data == null) {
            return result;
        }
        for (String key : data.getKeys(true)) {
            if (!data.isConfigurationSection(key)) {
                result.put(key, data.get(key));
            }
        }
        return result;
    }

    // TODO(remove-debug)
    public void debugReset() {
        data = new YamlConfiguration();
        save();
    }
}
