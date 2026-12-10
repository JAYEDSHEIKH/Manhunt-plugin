package io.github.manhunt.gui;

import io.github.manhunt.ManhuntPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Forwards inventory events to MenuManager; no menu logic here. */
public final class MenuListener implements Listener {

    private final ManhuntPlugin plugin;

    public MenuListener(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onClick(InventoryClickEvent event) {
        plugin.menus().handleClick(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onDrag(InventoryDragEvent event) {
        plugin.menus().handleDrag(event);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        plugin.menus().handleClose(event);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.menus().handleQuit(event);
    }
}
