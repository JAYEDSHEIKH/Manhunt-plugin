package io.github.manhunt.debug;

import io.github.manhunt.ManhuntPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/** Runs verify automatically 2 ticks after respawn, world change and role change. */
public final class DebugVerifyListener implements Listener {

    private final ManhuntPlugin plugin;
    private final DebugCommands debug;

    public DebugVerifyListener(ManhuntPlugin plugin, DebugCommands debug) {
        this.plugin = plugin;
        this.debug = debug;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        schedule(event.getPlayer());
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        schedule(event.getPlayer());
    }

    public void roleChanged(Player player) {
        schedule(player);
    }

    private void schedule(Player player) {
        debug.scheduleVerify(player);
    }
}
