package io.github.manhunt.debug;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.Participant;
import io.github.manhunt.core.Role;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/** Temporary zombie stand-ins for hunters and runners. */
public final class DummyManager implements Listener {

    public record Dummy(UUID id, Role role, String name) {
    }

    private record DummyParticipant(Zombie zombie, Role role) implements Participant {
        @Override
        public UUID uuid() {
            return zombie.getUniqueId();
        }

        @Override
        public String displayName() {
            Component name = zombie.customName();
            return name == null ? "Dummy" : net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                    .plainText().serialize(name);
        }

        @Override
        public Location location() {
            return zombie.getLocation();
        }

        @Override
        public World world() {
            return zombie.getWorld();
        }

        @Override
        public boolean valid() {
            return zombie.isValid();
        }

        @Override
        public boolean alive() {
            return !zombie.isDead() && zombie.getHealth() > 0;
        }

        @Override
        public void damage(double amount) {
            zombie.damage(amount);
        }

        @Override
        public boolean isPlayer() {
            return false;
        }
    }

    private final ManhuntPlugin plugin;
    private final Map<UUID, Dummy> dummies = new LinkedHashMap<>();
    private final Set<UUID> knownDummyIds = new HashSet<>();
    private final org.bukkit.NamespacedKey dummyKey;
    private BukkitTask retargetTask;
    private int counter;

    public DummyManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
        this.dummyKey = new org.bukkit.NamespacedKey(plugin, "dummy");
        cleanupOrphans();
        retargetTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::retarget, 40L, 40L);
    }

    public Participant resolveParticipant(UUID id) {
        Dummy dummy = dummies.get(id);
        if (dummy == null) {
            return null;
        }
        Entity entity = plugin.getServer().getEntity(id);
        if (!(entity instanceof Zombie zombie) || !zombie.isValid()) {
            return null;
        }
        return new DummyParticipant(zombie, dummy.role());
    }

    public Collection<Dummy> dummies() {
        return List.copyOf(dummies.values());
    }

    public boolean isEmpty() {
        return dummies.isEmpty();
    }

    /** True for spawned dummies and for dummies already removed during this server run. */
    public boolean isDummy(UUID id) {
        return knownDummyIds.contains(id);
    }

    public List<Zombie> spawn(Role role, int count, Location base) {
        List<Zombie> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Location location = findSafeGround(base);
            Zombie zombie = location.getWorld().spawn(location, Zombie.class);
            String name = (role == Role.HUNTER ? "Hunter-Bot-" : "Runner-Bot-") + (++counter);
            zombie.customName(Component.text(name,
                    role == Role.HUNTER ? NamedTextColor.RED : NamedTextColor.GREEN));
            zombie.setCustomNameVisible(true);
            zombie.setPersistent(true);
            zombie.setShouldBurnInDay(false);
            zombie.setAI(false);
            zombie.setAware(false);
            zombie.setGlowing(true);
            zombie.setCanPickupItems(false);
            zombie.getPersistentDataContainer().set(dummyKey, PersistentDataType.STRING, role.name());
            team(role).addEntity(zombie);

            UUID id = zombie.getUniqueId();
            knownDummyIds.add(id);
            dummies.put(id, new Dummy(id, role, name));
            plugin.game().session().roles().put(id, role);
            if (role == Role.RUNNER) {
                plugin.game().session().runnerLives().put(id, 1);
            }
            result.add(zombie);
        }
        return result;
    }

    private Team team(Role role) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        String name = role == Role.HUNTER ? "mh_hunter_bots" : "mh_runner_bots";
        Team team = scoreboard.getTeam(name);
        if (team == null) {
            team = scoreboard.registerNewTeam(name);
        }
        team.color(role == Role.HUNTER ? NamedTextColor.RED : NamedTextColor.GREEN);
        return team;
    }

    private Location findSafeGround(Location base) {
        World world = base.getWorld();
        for (int attempt = 0; attempt < 40; attempt++) {
            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            double distance = 12 + ThreadLocalRandom.current().nextDouble(9);
            int x = base.getBlockX() + (int) Math.round(Math.cos(angle) * distance);
            int z = base.getBlockZ() + (int) Math.round(Math.sin(angle) * distance);
            int y = world.getHighestBlockYAt(x, z) + 1;
            Block ground = world.getBlockAt(x, y - 1, z);
            if (!ground.getType().isSolid()) {
                continue;
            }
            if (world.getBlockAt(x, y, z).isPassable() && world.getBlockAt(x, y + 1, z).isPassable()) {
                return new Location(world, x + 0.5, y, z + 0.5);
            }
        }
        return base.clone();
    }

    /** Called when HEAD_START ends: dummy hunters wake up and chase real runners. */
    public void releaseHunters() {
        for (Dummy dummy : dummies.values()) {
            if (dummy.role() != Role.HUNTER) {
                continue;
            }
            Entity entity = plugin.getServer().getEntity(dummy.id());
            if (entity instanceof Zombie zombie && zombie.isValid()) {
                zombie.setAI(true);
                zombie.setAware(true);
            }
        }
    }

    private void retarget() {
        if (plugin.game().state() != io.github.manhunt.core.GameState.RUNNING) {
            return;
        }
        for (Dummy dummy : List.copyOf(dummies.values())) {
            if (dummy.role() != Role.HUNTER) {
                continue;
            }
            Entity entity = plugin.getServer().getEntity(dummy.id());
            if (!(entity instanceof Zombie zombie) || !zombie.isValid() || !zombie.hasAI()) {
                continue;
            }
            zombie.setTarget(nearestRealRunner(zombie.getLocation()));
        }
    }

    private Player nearestRealRunner(Location from) {
        Player best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (plugin.game().session().roleOf(player.getUniqueId()) != Role.RUNNER
                    || plugin.game().session().eliminatedRunners().contains(player.getUniqueId())
                    || player.isDead()) {
                continue;
            }
            if (player.getWorld() != from.getWorld()) {
                continue;
            }
            double distance = player.getLocation().distanceSquared(from);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = player;
            }
        }
        return best;
    }

    public void teleport(Dummy dummy, Location target) {
        Entity entity = plugin.getServer().getEntity(dummy.id());
        if (!(entity instanceof Zombie zombie) || !zombie.isValid()) {
            return;
        }
        Location from = zombie.getLocation();
        plugin.compass().recordLocation(dummy.id(), from.getWorld(), from);
        plugin.compass().recordPortalLocation(dummy.id(), from.getWorld(), from);
        zombie.teleport(target);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Zombie zombie)) {
            return;
        }
        String tag = zombie.getPersistentDataContainer().get(dummyKey, PersistentDataType.STRING);
        if (tag == null) {
            return;
        }
        UUID id = zombie.getUniqueId();
        Dummy dummy = dummies.remove(id);
        if (dummy == null) {
            return;
        }
        if (dummy.role() == Role.RUNNER) {
            plugin.game().session().stats().death(id);
            plugin.game().eliminateRunner(id, dummy.name(), "dummy died");
        } else {
            plugin.game().session().roles().remove(id);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        for (Entity entity : event.getChunk().getEntities()) {
            if (entity instanceof Zombie zombie
                    && zombie.getPersistentDataContainer().has(dummyKey, PersistentDataType.STRING)
                    && !dummies.containsKey(zombie.getUniqueId())) {
                zombie.remove();
            }
        }
    }

    public void cleanupOrphans() {
        for (World world : plugin.getServer().getWorlds()) {
            for (Zombie zombie : world.getEntitiesByClass(Zombie.class)) {
                if (zombie.getPersistentDataContainer().has(dummyKey, PersistentDataType.STRING)
                        && !dummies.containsKey(zombie.getUniqueId())) {
                    zombie.remove();
                }
            }
        }
    }

    public void clear() {
        for (Dummy dummy : List.copyOf(dummies.values())) {
            Entity entity = plugin.getServer().getEntity(dummy.id());
            if (entity != null) {
                entity.remove();
            }
            plugin.game().session().roles().remove(dummy.id());
            plugin.game().session().runnerLives().remove(dummy.id());
            plugin.game().session().eliminatedRunners().remove(dummy.id());
            plugin.game().session().hunterTarget().remove(dummy.id());
        }
        dummies.clear();
    }

    public void shutdown() {
        clear();
        if (retargetTask != null) {
            retargetTask.cancel();
            retargetTask = null;
        }
    }

    /** Scheduled tasks owned by this manager, for diagnostics. */
    public int activeTaskCount() {
        return retargetTask == null ? 0 : 1;
    }
}
