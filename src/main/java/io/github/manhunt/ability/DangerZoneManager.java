package io.github.manhunt.ability;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.HuntSession;
import io.github.manhunt.core.Role;
import io.github.manhunt.util.PluginConfig;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Places and ticks Danger Zones. */
public final class DangerZoneManager {

    private final ManhuntPlugin plugin;

    public DangerZoneManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean place(Player player, int tier) {
        HuntSession session = plugin.game().session();
        if (plugin.game().state() != GameState.RUNNING) {
            plugin.messages().send(player, "ability.not-running");
            return false;
        }
        if (!session.isHunter(player.getUniqueId()) || !plugin.game().isActiveParticipant(player)) {
            plugin.messages().send(player, "ability.hunters-only");
            return false;
        }

        Block target = player.getTargetBlockExact(50);
        Location center = target != null
                ? target.getLocation().add(0.5, 1.0, 0.5)
                : player.getLocation().clone();
        if (!createZone(center, tier)) {
            plugin.messages().send(player, "ability.danger-zone-max");
            return false;
        }

        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 1.2f);
        plugin.messages().send(player, "ability.danger-zone-placed",
                Placeholder.unparsed("tier", String.valueOf(tier)),
                Placeholder.unparsed("seconds", String.valueOf(plugin.config().zoneTier(tier).durationSeconds())));
        return true;
    }

    // TODO(remove-debug)
    public boolean debugPlace(Location center, int tier) {
        return createZone(center, tier);
    }

    private boolean createZone(Location center, int tier) {
        HuntSession session = plugin.game().session();
        if (session.activeZones().size() >= plugin.config().maxActiveZones()) {
            return false;
        }
        PluginConfig.ZoneTier zoneTier = plugin.config().zoneTier(tier);
        int durationTicks = zoneTier.durationSeconds() * 20;
        DangerZone zone = new DangerZone(center.getWorld(), center, plugin.config().zoneSize(),
                plugin.config().zoneVerticalRange(), tier, durationTicks);
        session.activeZones().add(zone);

        int interval = Math.max(1, zoneTier.strikeIntervalTicks());
        BukkitTask task = plugin.getServer().getScheduler()
                .runTaskTimer(plugin, () -> tick(zone), interval, interval);
        zone.task(task);
        BukkitTask endTask = plugin.getServer().getScheduler()
                .runTaskLater(plugin, () -> end(zone), durationTicks);
        zone.endTask(endTask);
        BukkitTask visualTask = plugin.getServer().getScheduler()
                .runTaskTimer(plugin, () -> {
                    if (plugin.game().session().activeZones().contains(zone)) {
                        drawBorder(zone);
                    }
                }, 0L, 5L);
        zone.visualTask(visualTask);

        plugin.console().event("Danger Zone T" + tier + " placed at "
                + center.getWorld().getName() + " (" + center.getBlockX() + ", "
                + center.getBlockY() + ", " + center.getBlockZ() + ")");
        return true;
    }

    private void tick(DangerZone zone) {
        if (plugin.game().state() != GameState.RUNNING) {
            end(zone);
            return;
        }
        if (!plugin.game().session().activeZones().contains(zone)) {
            zone.cancel();
            return;
        }

        for (io.github.manhunt.core.Participant participant : plugin.participants().inWorld(zone.world())) {
            if (!plugin.participants().isActive(participant.uuid()) || !zone.contains(participant.location())) {
                continue;
            }
            Role role = plugin.game().session().roleOf(participant.uuid());
            if (rollHit(role)) {
                zone.world().strikeLightningEffect(participant.location());
                // Vanilla damage: armor and enchantments reduce this (documented in config/README).
                participant.damage(plugin.config().damageHearts() * 2.0);
                plugin.game().session().stats().zoneHit();
                Player player = plugin.getServer().getPlayer(participant.uuid());
                if (player != null) {
                    plugin.messages().send(player, "ability.danger-zone-hit");
                }
            }
        }
    }

    private boolean rollHit(Role role) {
        int chance = role == Role.RUNNER ? plugin.config().runnerChance() : plugin.config().hunterChance();
        return ThreadLocalRandom.current().nextInt(100) < chance;
    }

    // TODO(remove-debug)
    public int[] simulateHits(int runs) {
        int runner = 0;
        int hunter = 0;
        for (int i = 0; i < runs; i++) {
            if (rollHit(Role.RUNNER)) {
                runner++;
            }
            if (rollHit(Role.HUNTER)) {
                hunter++;
            }
        }
        return new int[]{runner, hunter};
    }

    private void drawBorder(DangerZone zone) {
        Location center = zone.center();
        double half = zone.size() / 2.0;
        double y = center.getY();
        for (double offset = -half; offset <= half; offset += 2.0) {
            spawn(zone, center.getX() + offset, y, center.getZ() - half);
            spawn(zone, center.getX() + offset, y, center.getZ() + half);
            spawn(zone, center.getX() - half, y, center.getZ() + offset);
            spawn(zone, center.getX() + half, y, center.getZ() + offset);
        }
        for (int corner = 0; corner < 4; corner++) {
            double x = center.getX() + (corner < 2 ? -half : half);
            double z = center.getZ() + (corner % 2 == 0 ? -half : half);
            for (double dy = 0; dy <= 4; dy += 2.0) {
                spawn(zone, x, y + dy, z);
            }
        }
    }

    private void spawn(DangerZone zone, double x, double y, double z) {
        zone.world().spawnParticle(Particle.END_ROD, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
    }

    private void end(DangerZone zone) {
        zone.cancel();
        plugin.game().session().activeZones().remove(zone);
        plugin.console().debug("Danger Zone T" + zone.tier() + " ended");
    }

    public void shutdown() {
        for (DangerZone zone : java.util.List.copyOf(plugin.game().session().activeZones())) {
            zone.cancel();
        }
        plugin.game().session().activeZones().clear();
    }

    /** Strike, visual and end tasks for every active zone, for diagnostics. */
    public int activeTaskCount() {
        return plugin.game().session().activeZones().size() * 3;
    }
}
