package io.github.manhunt.stats;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.HuntSession;
import io.github.manhunt.core.Participant;
import io.github.manhunt.core.Role;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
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
        recordPlayers(winner, session);
        data.set("last-hunt.duration-millis", durationMillis);
        data.set("last-hunt.winner", winner.name());
        save();
    }

    /** Per-player counters used by PlaceholderAPI (%manhunt_wins%, %manhunt_deaths%). */
    private void recordPlayers(GameManager.Winner winner, HuntSession session) {
        for (java.util.Map.Entry<UUID, Integer> entry : session.stats().deaths().entrySet()) {
            if (isNonPlayer(entry.getKey())) {
                continue;
            }
            String base = "players." + entry.getKey() + ".deaths";
            data.set(base, data.getInt(base, 0) + entry.getValue());
        }
        for (java.util.Map.Entry<UUID, Role> entry : session.roles().entrySet()) {
            if (isNonPlayer(entry.getKey())) {
                continue;
            }
            String base = "players." + entry.getKey();
            data.set(base + ".hunts", data.getInt(base + ".hunts", 0) + 1);
            boolean won = (winner == GameManager.Winner.RUNNERS && entry.getValue() == Role.RUNNER)
                    || (winner == GameManager.Winner.HUNTERS && entry.getValue() == Role.HUNTER);
            if (won) {
                data.set(base + ".wins", data.getInt(base + ".wins", 0) + 1);
            }
        }
    }

    /** True for synthetic participants, never for real players. */
    private boolean isNonPlayer(UUID id) {
        Participant participant = plugin.participants().resolve(id);
        return participant != null && !participant.isPlayer();
    }

    public int wins(UUID playerId) {
        return data == null ? 0 : data.getInt("players." + playerId + ".wins", 0);
    }

    public int deaths(UUID playerId) {
        return data == null ? 0 : data.getInt("players." + playerId + ".deaths", 0);
    }

    public int hunts(UUID playerId) {
        return data == null ? 0 : data.getInt("players." + playerId + ".hunts", 0);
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

    /** Flat copy of every stored scalar, for the stats command and GUI. */
    public Map<String, Object> snapshot() {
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

    /** Clears stats.yml. */
    public void reset() {
        data = new YamlConfiguration();
        save();
    }
}
