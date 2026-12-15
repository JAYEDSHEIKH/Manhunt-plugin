package io.github.manhunt.util;

import io.github.manhunt.ManhuntPlugin;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Loads and renders every player-facing string from {@code lang/<language>.yml}.
 * Missing keys fall back to {@code lang/en.yml}.
 */
public final class Messages {

    private static final String BUNDLED_EN = "lang/en.yml";

    private final ManhuntPlugin plugin;
    private final MiniMessage mini = MiniMessage.miniMessage();
    private FileConfiguration config;
    private FileConfiguration fallback;

    public Messages(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File dataFolder = plugin.getDataFolder();
        File langDir = new File(dataFolder, "lang");
        File backupDir = new File(dataFolder, "backups");
        if (!langDir.exists() && !langDir.mkdirs()) {
            plugin.console().warn("Could not create " + langDir.getPath());
        }
        File enFile = new File(langDir, "en.yml");
        if (!enFile.exists()) {
            plugin.saveResource(BUNDLED_EN, false);
        }
        pruneLegacy(enFile, backupDir);
        migrateLegacy(enFile, backupDir);
        merge(enFile, backupDir);
        migrateChangedDefaults(enFile, backupDir);

        fallback = YamlConfiguration.loadConfiguration(enFile);
        String language = plugin.config().language();
        File selected = new File(langDir, language + ".yml");
        if (selected.exists() && !selected.equals(enFile)) {
            config = YamlConfiguration.loadConfiguration(selected);
            config.setDefaults(fallback);
        } else {
            if (!language.equals("en") && !selected.exists()) {
                plugin.console().warn("Language '" + language + "' not found - falling back to en.");
            }
            config = fallback;
        }
    }

    private void pruneLegacy(File enFile, File backupDir) {
        try {
            if (ConfigPruner.remove(enFile, List.of("debug", "gui.debug"),
                    List.of("status.debug", "doctor.debug-flag", "doctor.enabled", "doctor.disabled"),
                    backupDir)) {
                plugin.console().info("lang/en.yml: removed obsolete debug messages (backup written).");
            }
        } catch (Exception ex) {
            plugin.console().warn("Could not prune lang/en.yml: " + ex.getMessage());
        }
    }

    /**
     * Updates a shipped message only when the user still has the previous default
     * verbatim, so custom translations are never overwritten.
     */
    private void migrateChangedDefaults(File enFile, File backupDir) {
        Map<String, String[]> changed = Map.of(
                "help.header", new String[]{
                        "<gold><bold>Manhunt Help <dark_gray>| <gray>Page <white><page><gray>/<white><pages>",
                        "<gold><bold>Manhunt Help"},
                "doctor.counts", new String[]{
                        "<gray>Counts: <white><tasks> tasks, <menus> menus, <zones> zones, <dummies> dummies",
                        "<gray>Counts: <white><tasks> tasks, <menus> menus, <zones> zones"},
                "help.entries.help.usage", new String[]{"help [page]", "help"});
        try {
            YamlConfiguration current = YamlConfiguration.loadConfiguration(enFile);
            boolean updated = false;
            for (Map.Entry<String, String[]> entry : changed.entrySet()) {
                if (entry.getValue()[0].equals(current.getString(entry.getKey()))) {
                    current.set(entry.getKey(), entry.getValue()[1]);
                    updated = true;
                }
            }
            if (updated) {
                ConfigMerger.backup(enFile, backupDir);
                current.save(enFile);
                plugin.console().info("lang/en.yml: updated changed default messages.");
            }
        } catch (Exception ex) {
            plugin.console().warn("Could not update changed lang defaults: " + ex.getMessage());
        }
    }

    private void merge(File enFile, File backupDir) {
        YamlConfiguration current = YamlConfiguration.loadConfiguration(enFile);
        YamlConfiguration defaults = bundled();
        if (defaults == null) {
            return;
        }
        try {
            ConfigMerger.Result result = ConfigMerger.merge(enFile, current, defaults,
                    "config-version", ConfigVersion.LANGUAGE, backupDir);
            if (result.changed()) {
                plugin.console().info("lang/en.yml: added " + result.addedKeys().size()
                        + " key(s): " + String.join(", ", result.addedKeys()));
            }
            if (!result.skippedKeys().isEmpty()) {
                plugin.console().warn("lang/en.yml: could not add " + result.skippedKeys());
            }
        } catch (Exception ex) {
            plugin.console().warn("Could not update lang/en.yml: " + ex.getMessage());
        }
    }

    private void migrateLegacy(File enFile, File backupDir) {
        File legacy = new File(plugin.getDataFolder(), "messages.yml");
        if (!legacy.exists()) {
            return;
        }
        try {
            File backup = ConfigMerger.backup(legacy, backupDir);
            YamlConfiguration old = YamlConfiguration.loadConfiguration(legacy);
            YamlConfiguration current = YamlConfiguration.loadConfiguration(enFile);
            YamlConfiguration defaults = bundled();
            int changed = 0;
            for (String key : old.getKeys(true)) {
                if (old.isConfigurationSection(key)) {
                    continue;
                }
                Object oldValue = old.get(key);
                Object currentValue = current.get(key);
                Object defaultValue = defaults == null ? null : defaults.get(key);
                boolean customized = currentValue == null
                        || (defaultValue != null && defaultValue.equals(currentValue)
                        && !java.util.Objects.equals(oldValue, currentValue));
                if (customized) {
                    current.set(key, oldValue);
                    changed++;
                }
            }
            current.save(enFile);
            if (legacy.delete()) {
                plugin.console().info("Migrated messages.yml -> lang/en.yml (" + changed
                        + " key(s) merged, backup: " + backup.getName() + ")");
            } else {
                plugin.console().warn("Migrated messages.yml but could not delete the old file (backup: "
                        + backup.getName() + ")");
            }
        } catch (Exception ex) {
            plugin.console().warn("Could not migrate messages.yml: " + ex.getMessage());
        }
    }

    private YamlConfiguration bundled() {
        try (InputStream stream = plugin.getResource(BUNDLED_EN)) {
            if (stream == null) {
                return null;
            }
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            plugin.console().warn("Could not read bundled " + BUNDLED_EN + ": " + ex.getMessage());
            return null;
        }
    }

    public Component raw(String key, TagResolver... resolvers) {
        String value = config == null ? null : config.getString(key);
        if (value == null) {
            value = "<red>Missing message: <white>" + key;
        }
        return mini.deserialize(value, resolvers);
    }

    public Component prefixed(String key, TagResolver... resolvers) {
        String prefix = config == null ? "" : config.getString("prefix");
        if (prefix == null) {
            prefix = "";
        }
        String body = config == null ? null : config.getString(key);
        if (body == null) {
            body = "<red>Missing message: " + key;
        }
        return mini.deserialize(prefix + body, resolvers);
    }

    public void send(CommandSender sender, String key, TagResolver... resolvers) {
        sender.sendMessage(prefixed(key, resolvers));
    }

    public void sendRaw(CommandSender sender, String key, TagResolver... resolvers) {
        sender.sendMessage(raw(key, resolvers));
    }

    public String prefixString() {
        return config == null || config.getString("prefix") == null ? "" : config.getString("prefix");
    }

    public String string(String key) {
        String value = config == null ? null : config.getString(key);
        return value == null ? key : value;
    }

    public String string(String key, String fallbackValue) {
        String value = config == null ? null : config.getString(key);
        return value == null ? fallbackValue : value;
    }

    public boolean has(String key) {
        return config != null && config.get(key) != null;
    }

    public boolean getBoolean(String key, boolean fallbackValue) {
        Object value = config == null ? null : config.get(key);
        return value instanceof Boolean bool ? bool : fallbackValue;
    }
}
