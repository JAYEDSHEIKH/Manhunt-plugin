package io.github.manhunt.gui;

import io.github.manhunt.ManhuntPlugin;
import java.io.File;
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

/** gui.yml, merged over code defaults on every load. */
public final class GuiConfig {

    private final ManhuntPlugin plugin;
    private final MiniMessage mini = MiniMessage.miniMessage();
    private FileConfiguration config;

    public GuiConfig(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "gui.yml");
        config = YamlConfiguration.loadConfiguration(file);
        config.options().copyDefaults(true);
        config.setDefaults(defaults());
        try {
            config.save(file);
        } catch (Exception ex) {
            plugin.console().warn("Could not save gui.yml: " + ex.getMessage());
        }
    }

    private static YamlConfiguration defaults() {
        YamlConfiguration d = new YamlConfiguration();
        d.set("titles.main", "<gold><bold>Manhunt Admin");
        d.set("titles.hunt", "<red><bold>Hunt Control");
        d.set("titles.players", "<yellow><bold>Players & Roles");
        d.set("titles.items", "<aqua><bold>Items & Abilities");
        d.set("titles.effects", "<light_purple><bold>Effects");
        d.set("titles.settings", "<gray><bold>Settings");
        d.set("titles.stats", "<green><bold>Stats");
        d.set("titles.debug", "<dark_red><bold>Debug");
        d.set("titles.help", "<blue><bold>Help / Info");
        d.set("titles.confirm", "<red><bold>Confirm");
        d.set("titles.paged", "<gold><bold>Select");
        d.set("filler", "BLACK_STAINED_GLASS_PANE");
        button(d, "back", "ARROW", "<gray>Back");
        button(d, "close", "BARRIER", "<red>Close");
        button(d, "prev", "PAPER", "<gray>Previous page");
        button(d, "next", "PAPER", "<gray>Next page");
        button(d, "confirm", "LIME_CONCRETE", "<green>Confirm");
        button(d, "cancel", "RED_CONCRETE", "<red>Cancel");
        d.set("sounds.click", "minecraft:ui.button.click");
        d.set("sounds.success", "minecraft:entity.experience_orb.pickup");
        d.set("sounds.error", "minecraft:block.note_block.bass");
        return d;
    }

    private static void button(YamlConfiguration d, String key, String material, String name) {
        d.set("buttons." + key + ".material", material);
        d.set("buttons." + key + ".name", name);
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
