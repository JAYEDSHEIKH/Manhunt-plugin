package io.github.manhunt.compass;

import io.github.manhunt.ManhuntPlugin;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Keeps the compass present and out of containers. */
public final class CompassListener implements Listener {

    private final ManhuntPlugin plugin;

    public CompassListener(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!plugin.compass().isTracker(event.getItem())) {
            return;
        }
        event.setCancelled(true);
        plugin.compass().cycleTarget(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(plugin.compass()::isTracker);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> plugin.compass().ensureCompass(player), 1L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (plugin.game().state() != io.github.manhunt.core.GameState.IDLE
                && plugin.game().session().isHunter(player.getUniqueId())) {
            plugin.getServer().getScheduler().runTaskLater(plugin,
                    () -> plugin.compass().ensureCompass(player), 2L);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.compass().isTracker(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPortal(PlayerPortalEvent event) {
        if (!plugin.game().session().isRunner(event.getPlayer().getUniqueId())) {
            return;
        }
        Location from = event.getFrom();
        plugin.compass().recordLocation(event.getPlayer(), from.getWorld(), from);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!plugin.config().blockMovingToContainers() || !(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) {
            return;
        }
        ItemStack moving = event.getCursor();
        if (!plugin.compass().isTracker(moving)) {
            moving = event.getCurrentItem();
        }
        if (!plugin.compass().isTracker(moving)) {
            return;
        }
        if (!(clicked.getHolder() instanceof Player)) {
            event.setCancelled(true);
            return;
        }
        boolean containerOnTop = !(event.getView().getTopInventory().getHolder() instanceof Player);
        if (containerOnTop && event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!plugin.config().blockMovingToContainers()) {
            return;
        }
        if (event.getView().getTopInventory().getHolder() instanceof Player) {
            return;
        }
        if (plugin.compass().isTracker(event.getOldCursor())) {
            event.setCancelled(true);
            return;
        }
        for (ItemStack stack : event.getNewItems().values()) {
            if (plugin.compass().isTracker(stack)) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
