package io.github.manhunt.perk;

import io.github.manhunt.ManhuntPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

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
        EntityPotionEffectEvent.Action action = event.getAction();
        if (action != EntityPotionEffectEvent.Action.REMOVED
                && action != EntityPotionEffectEvent.Action.CLEARED) {
            return;
        }
        EntityPotionEffectEvent.Cause cause = event.getCause();
        if (cause == EntityPotionEffectEvent.Cause.DEATH) {
            // Respawn reapplies the perks.
            return;
        }
        if (plugin.perks().isCleaning()) {
            // Our own cleanup/clear is removing the effect; do not fight it.
            return;
        }
        PotionEffect old = event.getOldEffect();
        String name;
        if (old == null) {
            if (!plugin.perks().hasAnyPerk(player)) {
                return;
            }
            name = "all";
        } else {
            if (!plugin.perks().hasPerk(player, old.getType())) {
                return;
            }
            name = old.getType().getKey().getKey();
        }
        if (cause == EntityPotionEffectEvent.Cause.MILK
                || cause == EntityPotionEffectEvent.Cause.COMMAND) {
            event.setCancelled(true);
            plugin.console().debug("Blocked removal of perk " + name + " from " + player.getName()
                    + " (" + cause + ")");
            return;
        }
        // Reapply instead of cancelling so a stronger vanilla effect is not made permanent.
        PotionEffectType reapplyType = old == null ? null : old.getType();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || !plugin.game().isHuntActive()) {
                return;
            }
            if (reapplyType == null
                    ? !plugin.perks().hasAnyPerk(player)
                    : !plugin.perks().hasPerk(player, reapplyType)) {
                return;
            }
            plugin.perks().applyPerks(player);
            plugin.console().debug("Reapplied perk " + name + " to " + player.getName()
                    + " after " + cause);
        });
    }
}
