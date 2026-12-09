package io.github.manhunt.perk;

import io.github.manhunt.ManhuntPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/** Reapplies and protects perks across death, respawn, join and milk. */
public final class PerkListener implements Listener {

    private final ManhuntPlugin plugin;

    public PerkListener(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> plugin.perks().applyPerks(player), 2L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> plugin.perks().applyPerks(player), 5L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (event.getCause() != EntityPotionEffectEvent.Cause.MILK
                && event.getCause() != EntityPotionEffectEvent.Cause.COMMAND) {
            return;
        }
        if (event.getAction() != EntityPotionEffectEvent.Action.REMOVED
                && event.getAction() != EntityPotionEffectEvent.Action.CLEARED) {
            return;
        }
        if (event.getOldEffect() == null) {
            return;
        }
        if (plugin.perks().hasPerk(player, event.getOldEffect().getType())) {
            event.setCancelled(true);
            plugin.console().debug("Blocked removal of perk "
                    + event.getOldEffect().getType().getKey().getKey() + " from " + player.getName()
                    + " (" + event.getCause() + ")");
        }
    }
}
