package io.github.manhunt.util;

import io.github.manhunt.ManhuntPlugin;
import java.io.File;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** Loads and renders every player-facing string from messages.yml. */
public final class Messages {

    private final ManhuntPlugin plugin;
    private final MiniMessage mini = MiniMessage.miniMessage();
    private FileConfiguration config;

    public Messages(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
    }

    public Component raw(String key, TagResolver... resolvers) {
        String value = config == null ? null : config.getString(key);
        if (value == null) {
            value = "<red>Missing message: <white>" + key;
        }
        return mini.deserialize(value, resolvers);
    }

    public Component prefixed(String key, TagResolver... resolvers) {
        String prefix = config == null ? "" : config.getString("prefix", "");
        return mini.deserialize(prefix + config.getString(key, "<red>Missing message: " + key), resolvers);
    }

    public void send(CommandSender sender, String key, TagResolver... resolvers) {
        sender.sendMessage(prefixed(key, resolvers));
    }

    public void sendRaw(CommandSender sender, String key, TagResolver... resolvers) {
        sender.sendMessage(raw(key, resolvers));
    }

    public String prefixString() {
        return config == null ? "" : config.getString("prefix", "");
    }

    public String string(String key) {
        return config == null ? key : config.getString(key, key);
    }

    public boolean getBoolean(String key, boolean fallback) {
        return config != null && config.getBoolean(key, fallback);
    }
}
