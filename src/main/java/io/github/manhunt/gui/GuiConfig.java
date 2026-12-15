package io.github.manhunt.gui;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.util.ConfigMerger;
import io.github.manhunt.util.ConfigPruner;
import io.github.manhunt.util.ConfigVersion;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** gui.yml, merged over the bundled defaults on every load. */
public final class GuiConfig {

    private final ManhuntPlugin plugin;
    private final MiniMessage mini = MiniMessage.miniMessage();
    private FileConfiguration config;

    public GuiConfig(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "gui.yml");
        if (!file.exists()) {
            plugin.saveResource("gui.yml", false);
        }
        try {
            if (ConfigPruner.remove(file, List.of(), List.of("titles.debug"),
                    new File(plugin.getDataFolder(), "backups"))) {
                plugin.console().info("gui.yml: removed obsolete debug title (backup written).");
            }
        } catch (Exception ex) {
            plugin.console().warn("Could not prune gui.yml: " + ex.getMessage());
        }
        YamlConfiguration defaults = defaults();
        if (defaults != null) {
            try {
                ConfigMerger.Result result = ConfigMerger.merge(file, YamlConfiguration.loadConfiguration(file),
                        defaults, "config-version", ConfigVersion.GUI,
                        new File(plugin.getDataFolder(), "backups"));
                if (result.changed()) {
                    plugin.console().info("gui.yml: added " + result.addedKeys().size()
                            + " key(s): " + String.join(", ", result.addedKeys()));
                }
                if (!result.skippedKeys().isEmpty()) {
                    plugin.console().warn("gui.yml: could not add " + result.skippedKeys());
                }
            } catch (Exception ex) {
                plugin.console().warn("Could not update gui.yml: " + ex.getMessage());
            }
        }
        config = YamlConfiguration.loadConfiguration(file);
        config.options().copyDefaults(true);
        if (defaults != null) {
            config.setDefaults(defaults);
        }
    }

    private YamlConfiguration defaults() {
        try (InputStream stream = plugin.getResource("gui.yml")) {
            if (stream == null) {
                return null;
            }
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            plugin.console().warn("Could not read bundled gui.yml: " + ex.getMessage());
            return null;
        }
    }

    public Component title(String id) {
        return mini.deserialize(config.getString("titles." + id, id));
    }

    public Material filler() {
        Material material = Material.matchMaterial(config.getString("filler", "BLACK_STAINED_GLASS_PANE"));
        return material == null ? Material.BLACK_STAINED_GLASS_PANE : material;
    }

    public Button fillerButton() {
        return Button.of(filler(), Component.empty(), List.of(), null);
    }

    public Button button(String key, Consumer<GuiClick> action) {
        String materialName = config.getString("buttons." + key + ".material", "STONE");
        Material material = Material.matchMaterial(materialName);
        if (material == null) {
            material = Material.STONE;
        }
        Component name = mini.deserialize(config.getString("buttons." + key + ".name", key));
        return Button.of(material, name, List.of(), action);
    }

    public Sound sound(String key) {
        String raw = config.getString("sounds." + key, "");
        NamespacedKey namespaced = raw.contains(":") ? NamespacedKey.fromString(raw) : NamespacedKey.minecraft(raw);
        if (namespaced == null) {
            return null;
        }
        return Registry.SOUNDS.get(namespaced);
    }
}
