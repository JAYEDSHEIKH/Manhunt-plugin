package io.github.manhunt.debug;

import io.github.manhunt.ManhuntPlugin;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** Messages for the development test suite, loaded from the dev-only resource file. */
public final class DebugMessages {

    private final ManhuntPlugin plugin;
    private final MiniMessage mini = MiniMessage.miniMessage();
    private final FileConfiguration config;

    public DebugMessages(ManhuntPlugin plugin) {
        this.plugin = plugin;
        this.config = load();
    }

    private FileConfiguration load() {
        try (InputStream stream = plugin.getResource("debug-lang.yml")) {
            if (stream == null) {
                return new YamlConfiguration();
            }
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            plugin.console().warn("Could not read dev debug-lang.yml: " + ex.getMessage());
            return new YamlConfiguration();
        }
    }

    public Component raw(String key, TagResolver... resolvers) {
        String value = config.getString(key);
        if (value == null) {
            value = "<red>Missing dev message: <white>" + key;
        }
        return mini.deserialize(value, resolvers);
    }

    public void send(CommandSender sender, String key, TagResolver... resolvers) {
        sender.sendMessage(mini.deserialize(plugin.messages().prefixString() + template(key), resolvers));
    }

    private String template(String key) {
        String value = config.getString(key);
        return value == null ? "<red>Missing dev message: <white>" + key : value;
    }

    public String string(String key) {
        return config.getString(key, key);
    }

    public String string(String key, String fallback) {
        return config.getString(key, fallback);
    }

    public boolean getBoolean(String key, boolean fallback) {
        Object value = config.get(key);
        return value instanceof Boolean bool ? bool : fallback;
    }
}
