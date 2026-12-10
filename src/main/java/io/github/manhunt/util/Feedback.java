package io.github.manhunt.util;

import io.github.manhunt.ManhuntPlugin;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Plays the configurable success/deny feedback sounds for command results. */
public final class Feedback {

    private final ManhuntPlugin plugin;

    public Feedback(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void success(CommandSender sender) {
        play(sender, plugin.config().successSound());
    }

    public void deny(CommandSender sender) {
        play(sender, plugin.config().denySound());
    }

    private void play(CommandSender sender, String raw) {
        if (!(sender instanceof Player player) || raw == null || raw.isBlank()) {
            return;
        }
        NamespacedKey key;
        try {
            key = raw.contains(":") ? NamespacedKey.fromString(raw) : NamespacedKey.minecraft(raw);
        } catch (IllegalArgumentException ex) {
            return;
        }
        if (key == null) {
            return;
        }
        Sound sound = Registry.SOUNDS.get(key);
        if (sound != null) {
            player.playSound(player.getLocation(), sound, 1f, 1f);
        }
    }
}
