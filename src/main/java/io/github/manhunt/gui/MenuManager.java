package io.github.manhunt.gui;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.util.Keys;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** Owns open menus, click protection, cooldowns and live refresh. */
public final class MenuManager {

    private static final long CLICK_COOLDOWN_MS = 150L;

    private final ManhuntPlugin plugin;
    private final Map<UUID, Menu> open = new HashMap<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private final List<GuiExtension> extensions = new ArrayList<>();
    private BukkitTask refreshTask;

    public MenuManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (refreshTask != null) {
            refreshTask.cancel();
        }
        refreshTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::refresh, 20L, 20L);
    }

    public void addExtension(GuiExtension extension) {
        extensions.add(extension);
    }

    public List<GuiExtension> extensions() {
        return extensions;
    }

    public void open(Player player, Menu menu) {
        if (menu.permission() != null && !player.hasPermission(menu.permission())) {
            plugin.messages().send(player, "gui.no-permission");
            return;
        }
        menu.viewer(player);
        menu.render();
        player.openInventory(menu.inventory());
        open.put(player.getUniqueId(), menu);
    }

    public void handleClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof MenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Menu menu = holder.menu();
        if (menu.permission() != null && !player.hasPermission(menu.permission())) {
            player.closeInventory();
            plugin.messages().send(player, "gui.no-permission");
            open.remove(player.getUniqueId(), menu);
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastClick.get(player.getUniqueId());
        if (last != null && now - last < CLICK_COOLDOWN_MS) {
            return;
        }
        lastClick.put(player.getUniqueId(), now);

        Sound sound = plugin.guiConfig().sound("click");
        if (sound != null) {
            player.playSound(player.getLocation(), sound, 1f, 1f);
        }
        if (event.getClickedInventory() != null && event.getClickedInventory().equals(top)) {
            menu.onClick(new GuiClick(player, event.getClick(), event.getAction(),
                    event.getSlot(), event.getCurrentItem()));
        }
        stripMenuItems(player);
    }

    public void handleDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    public void handleClose(InventoryCloseEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof MenuHolder holder) {
            // A newer menu may already be stored for this player; only remove our own entry.
            open.remove(event.getPlayer().getUniqueId(), holder.menu());
        }
    }

    public void handleQuit(PlayerQuitEvent event) {
        open.remove(event.getPlayer().getUniqueId());
        lastClick.remove(event.getPlayer().getUniqueId());
    }

    private void refresh() {
        for (Map.Entry<UUID, Menu> entry : List.copyOf(open.entrySet())) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) {
                open.remove(entry.getKey());
                continue;
            }
            Menu menu = entry.getValue();
            if (menu.permission() != null && !player.hasPermission(menu.permission())) {
                player.closeInventory();
                plugin.messages().send(player, "gui.no-permission");
                open.remove(entry.getKey(), menu);
                continue;
            }
            if (menu.liveRefresh()) {
                menu.render();
            }
        }
    }

    /** Menu items must never survive in a player inventory. */
    public void stripMenuItems(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            if (stack == null || !stack.hasItemMeta()) {
                continue;
            }
            if (stack.getItemMeta().getPersistentDataContainer()
                    .has(Keys.MENU_ITEM, PersistentDataType.BYTE)) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    public void closeAll() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuHolder) {
                player.closeInventory();
            }
        }
        open.clear();
    }

    public void shutdown() {
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
        closeAll();
    }

    /** Menus currently open, for diagnostics. */
    public int openCount() {
        return open.size();
    }

    /** Scheduled tasks owned by this manager, for diagnostics. */
    public int activeTaskCount() {
        return refreshTask == null ? 0 : 1;
    }
}
