package io.github.manhunt.ability;

import io.github.manhunt.ManhuntPlugin;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Right-click use, death keep and drop protection for ability balls. */
public final class AbilityListener implements Listener {

    private final ManhuntPlugin plugin;

    public AbilityListener(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack item = event.getItem();
        AbilityType type = plugin.abilityItems().abilityOf(item);
        if (type == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        int tier = plugin.abilityItems().tierOf(item);
        boolean used = switch (type) {
            case DANGER_ZONE -> plugin.dangerZones().place(player, tier);
            case FLIGHT -> plugin.flight().use(player);
        };
        if (used && item != null) {
            item.setAmount(item.getAmount() - 1);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        List<ItemStack> saved = new ArrayList<>();
        Iterator<ItemStack> iterator = event.getDrops().iterator();
        while (iterator.hasNext()) {
            ItemStack drop = iterator.next();
            if (plugin.abilityItems().isAbility(drop)) {
                saved.add(drop);
                iterator.remove();
            }
        }
        if (!saved.isEmpty()) {
            plugin.game().session().pendingBallReturns()
                    .computeIfAbsent(player.getUniqueId(), id -> new ArrayList<>())
                    .addAll(saved);
        }
        plugin.flight().cleanup(player);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            List<ItemStack> pending = plugin.game().session().pendingBallReturns()
                    .remove(player.getUniqueId());
            if (pending == null || !player.isOnline()) {
                return;
            }
            for (ItemStack stack : pending) {
                if (player.getInventory().firstEmpty() == -1) {
                    player.getWorld().dropItemNaturally(player.getLocation(), stack);
                    plugin.messages().send(player, "ability.inventory-full");
                } else {
                    player.getInventory().addItem(stack);
                }
            }
        }, 2L);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.abilityItems().isAbility(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.flight().cleanup(event.getPlayer());
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            plugin.flight().handleFallDamage(player, event);
        }
    }
}
