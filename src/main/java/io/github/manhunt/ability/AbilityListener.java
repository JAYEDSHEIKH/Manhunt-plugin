package io.github.manhunt.ability;

import io.github.manhunt.ManhuntPlugin;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.bukkit.GameRule;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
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
    @SuppressWarnings("deprecation") // PlayerInteractEvent#isCancelled is the documented cancellation check.
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.isCancelled()) {
            return;
        }
        ItemStack item = event.getItem();
        AbilityType type = plugin.abilityItems().abilityOf(item);
        if (type == null) {
            return;
        }
        if (event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!plugin.game().session().isHunter(player.getUniqueId())) {
            plugin.messages().send(player, "ability.hunters-only");
            return;
        }
        int tier = plugin.abilityItems().tierOf(item);
        io.github.manhunt.api.event.AbilityUseEvent useEvent =
                new io.github.manhunt.api.event.AbilityUseEvent(plugin, player, type, tier);
        plugin.getServer().getPluginManager().callEvent(useEvent);
        if (useEvent.isCancelled()) {
            return;
        }
        boolean used = switch (type) {
            case DANGER_ZONE -> plugin.dangerZones().place(player, tier);
            case FLIGHT -> plugin.flight().use(player);
        };
        if (used && item != null) {
            item.setAmount(item.getAmount() - 1);
        }
    }

    @EventHandler
    @SuppressWarnings({"removal", "deprecation"})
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
        if (Boolean.TRUE.equals(player.getWorld().getGameRuleValue(GameRule.KEEP_INVENTORY))) {
            List<ItemStack> kept = new ArrayList<>();
            var contents = player.getInventory().getContents();
            for (int slot = 0; slot < contents.length; slot++) {
                ItemStack stack = contents[slot];
                if (plugin.abilityItems().isAbility(stack)) {
                    kept.add(stack);
                    player.getInventory().setItem(slot, null);
                }
            }
            if (!kept.isEmpty()) {
                plugin.game().session().pendingBallReturns()
                        .computeIfAbsent(player.getUniqueId(), id -> new ArrayList<>())
                        .addAll(kept);
            }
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
                    Item item = player.getWorld().dropItemNaturally(player.getLocation(), stack);
                    item.setOwner(player.getUniqueId());
                    item.setPickupDelay(0);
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
