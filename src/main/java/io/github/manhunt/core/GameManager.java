package io.github.manhunt.core;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.ui.HudManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/** State machine and lifecycle for a hunt. */
public final class GameManager implements Listener {

    public enum Winner {
        RUNNERS,
        HUNTERS,
        NONE
    }

    private final ManhuntPlugin plugin;
    private final HuntSession session = new HuntSession();
    private final Set<BukkitTask> tasks = new HashSet<>();
    private final Map<UUID, GameMode> savedGameModes = new HashMap<>();
    private final Map<UUID, BukkitTask> graceTasks = new HashMap<>();
    private final Map<UUID, PotionEffect> savedBlindness = new HashMap<>();
    private final Set<UUID> blindedByPlugin = new HashSet<>();
    private GameState state = GameState.IDLE;
    private BukkitTask headStartTask;

    public GameManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public HuntSession session() {
        return session;
    }

    public GameState state() {
        return state;
    }

    public boolean isHuntActive() {
        return state == GameState.COUNTDOWN || state == GameState.HEAD_START || state == GameState.RUNNING;
    }

    public void setState(GameState next) {
        GameState previous = state;
        state = next;
        plugin.console().info("State: " + previous + " -> " + next
                + " (" + countRole(Role.HUNTER) + " hunters, " + countRole(Role.RUNNER) + " runners)");
        plugin.refreshLuckPermsContexts();
    }

    // ------------------------------------------------------------------ roles

    public void addToRole(List<Player> players, Role role, CommandSender sender) {
        for (Player player : players) {
            Role previous = session.roleOf(player.getUniqueId());
            if (previous == role) {
                plugin.messages().send(sender, "roles.added",
                        Placeholder.unparsed("player", player.getName()),
                        Placeholder.unparsed("role", role.name()));
                continue;
            }
            if (previous != null) {
                plugin.messages().send(sender, "roles.removed",
                        Placeholder.unparsed("player", player.getName()),
                        Placeholder.unparsed("role", previous.name()));
                if (previous == Role.HUNTER) {
                    session.hunterTarget().remove(player.getUniqueId());
                    removeTracker(player);
                } else {
                    session.runnerLives().remove(player.getUniqueId());
                    session.eliminatedRunners().remove(player.getUniqueId());
                }
            }
            session.roles().put(player.getUniqueId(), role);
            if (state != GameState.IDLE) {
                savedGameModes.putIfAbsent(player.getUniqueId(), player.getGameMode());
                plugin.console().warn("Role changed during an active hunt: " + player.getName() + " -> " + role);
                plugin.perks().applyPerks(player);
                if (role == Role.HUNTER) {
                    session.eliminatedRunners().remove(player.getUniqueId());
                    restoreSavedGameMode(player);
                    plugin.compass().ensureCompass(player);
                    plugin.hud().hideFor(player);
                } else {
                    session.runnerLives().putIfAbsent(player.getUniqueId(), plugin.config().runnerLives());
                    removeTracker(player);
                    plugin.hud().hideFor(player);
                    plugin.flight().cleanup(player);
                }
            }
            plugin.messages().send(sender, "roles.added",
                    Placeholder.unparsed("player", player.getName()),
                    Placeholder.unparsed("role", role.name()));
            plugin.console().info("Role set: " + player.getName() + " -> " + role);
            plugin.refreshLuckPermsContext(player);
            notifyRoleChanged(player);
        }
    }

    public void removeFromRole(List<Player> players, Role role, CommandSender sender) {
        for (Player player : players) {
            if (session.roleOf(player.getUniqueId()) != role) {
                continue;
            }
            session.roles().remove(player.getUniqueId());
            session.hunterTarget().remove(player.getUniqueId());
            session.eliminatedRunners().remove(player.getUniqueId());
            session.runnerLives().remove(player.getUniqueId());
            if (role == Role.HUNTER) {
                removeTracker(player);
                plugin.hud().hideFor(player);
                plugin.flight().cleanup(player);
            }
            restoreSavedGameMode(player);
            plugin.messages().send(sender, "roles.removed",
                    Placeholder.unparsed("player", player.getName()),
                    Placeholder.unparsed("role", role.name()));
            plugin.console().info("Role removed: " + player.getName() + " <- " + role);
            plugin.refreshLuckPermsContext(player);
            notifyRoleChanged(player);
            if (state == GameState.RUNNING) {
                checkRunnerWinCondition();
            }
            plugin.milestones().checkFlight();
        }
    }

    private void removeTracker(Player player) {
        var contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (plugin.compass().isTracker(contents[i])) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    public int countRole(Role role) {
        int count = 0;
        for (Role value : session.roles().values()) {
            if (value == role) {
                count++;
            }
        }
        return count;
    }

    /** Runners that are still in the hunt (not eliminated). */
    public int countRunnersAlive() {
        int count = 0;
        for (var entry : session.roles().entrySet()) {
            if (entry.getValue() == Role.RUNNER && !session.eliminatedRunners().contains(entry.getKey())) {
                count++;
            }
        }
        return count;
    }

    public List<Player> participants() {
        List<Player> result = new ArrayList<>();
        for (UUID id : session.roles().keySet()) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null && player.isOnline()) {
                result.add(player);
            }
        }
        return result;
    }

    public boolean isParticipant(Player player) {
        return session.roleOf(player.getUniqueId()) != null;
    }

    public boolean isActiveParticipant(Player player) {
        if (!isParticipant(player) || session.eliminatedRunners().contains(player.getUniqueId())) {
            return false;
        }
        GameMode mode = player.getGameMode();
        return mode != GameMode.SPECTATOR && mode != GameMode.CREATIVE;
    }

    /** Ability use is allowed in Creative (for testing) but not Spectator. */
    public boolean canUseAbilities(Player player) {
        return isParticipant(player)
                && !session.eliminatedRunners().contains(player.getUniqueId())
                && player.getGameMode() != GameMode.SPECTATOR;
    }

    // ------------------------------------------------------------------ start

    public boolean start(CommandSender sender) {
        if (state != GameState.IDLE) {
            plugin.messages().send(sender, "hunt.already-running");
            return false;
        }
        int hunters = countRole(Role.HUNTER);
        int runners = countRole(Role.RUNNER);
        if (hunters < plugin.config().minHunters() || runners < plugin.config().minRunners()) {
            plugin.messages().send(sender, "hunt.need-players",
                    Placeholder.unparsed("hunters", String.valueOf(plugin.config().minHunters())),
                    Placeholder.unparsed("runners", String.valueOf(plugin.config().minRunners())));
            return false;
        }
        for (UUID id : session.roles().keySet()) {
            Participant participant = plugin.participants().resolve(id);
            if (participant == null || !participant.valid()) {
                plugin.messages().send(sender, "hunt.need-players",
                        Placeholder.unparsed("hunters", String.valueOf(plugin.config().minHunters())),
                        Placeholder.unparsed("runners", String.valueOf(plugin.config().minRunners())),
                        Placeholder.unparsed("hunters_now", String.valueOf(hunters)),
                        Placeholder.unparsed("runners_now", String.valueOf(runners)));
                return false;
            }
        }

        beginHunt(sender);
        return true;
    }

    private void beginHunt(CommandSender sender) {
        Map<UUID, Role> roles = new HashMap<>(session.roles());
        session.resetHunt();
        session.roles().putAll(roles);
        session.setStartedAtMillis(System.currentTimeMillis());
        session.setNextDiamondMilestone(plugin.config().diamondsPerTier());
        plugin.flight().resetForHunt();
        for (UUID id : roles.keySet()) {
            Player player = plugin.getServer().getPlayer(id);
            if (player == null) {
                continue;
            }
            savedGameModes.put(id, player.getGameMode());
            if (roles.get(id) == Role.RUNNER) {
                session.runnerLives().put(id, plugin.config().runnerLives());
            }
        }

        setState(GameState.COUNTDOWN);
        plugin.messages().send(sender, "hunt.started");
        plugin.startSequence().startCountdown();
        plugin.getServer().getPluginManager().callEvent(new io.github.manhunt.api.event.HuntStartEvent(plugin));
    }

    /** Starts a hunt without countdown, head start or minimum-player validation. */
    public boolean forceStart(CommandSender sender) {
        if (state != GameState.IDLE) {
            plugin.messages().send(sender, "hunt.already-running");
            return false;
        }
        beginHunt(sender);
        plugin.startSequence().shutdown();
        beginHeadStart();
        beginRunning();
        return true;
    }

    public void beginHeadStart() {
        if (state != GameState.COUNTDOWN) {
            return;
        }
        setState(GameState.HEAD_START);
        for (Player player : participants()) {
            plugin.perks().applyPerks(player);
            if (session.isHunter(player.getUniqueId())) {
                plugin.compass().giveCompass(player);
                if (plugin.config().freezeHuntersDuringHeadStart()) {
                    PotionEffect existing = player.getPotionEffect(PotionEffectType.BLINDNESS);
                    if (existing != null) {
                        savedBlindness.put(player.getUniqueId(), existing);
                    }
                    blindedByPlugin.add(player.getUniqueId());
                    player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS,
                            (plugin.config().headStartSeconds() + 3) * 20, 1, true, false, false));
                }
            }
        }
        plugin.console().info("Hunt started. Head start: " + plugin.config().headStartSeconds() + "s");

        int seconds = plugin.config().headStartSeconds();
        int[] remaining = {seconds};
        headStartTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (remaining[0] <= 0) {
                beginRunning();
                return;
            }
            for (Player hunter : session.onlineHunters(plugin.getServer())) {
                hunter.sendActionBar(plugin.messages().raw("hunt.head-start",
                        Placeholder.unparsed("seconds", String.valueOf(remaining[0]))));
                hunter.playSound(hunter.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 1.4f);
            }
            remaining[0]--;
        }, 0L, 20L);
        tasks.add(headStartTask);
    }

    public void beginRunning() {
        if (state != GameState.HEAD_START) {
            return;
        }
        if (headStartTask != null) {
            headStartTask.cancel();
            headStartTask = null;
        }
        setState(GameState.RUNNING);
        if (plugin.huntExtension() != null) {
            plugin.huntExtension().huntRunning();
        }
        restoreBlindness();
        for (Player player : participants()) {
            if (session.isHunter(player.getUniqueId())) {
                player.showTitle(Title.title(
                        plugin.messages().raw("hunt.released-title"),
                        plugin.messages().raw("hunt.released-subtitle"),
                        Title.Times.times(java.time.Duration.ofMillis(200),
                                java.time.Duration.ofSeconds(2),
                                java.time.Duration.ofMillis(400))));
                player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.2f);
            }
        }
        plugin.hud().updateDiamondProgress();
    }

    // ------------------------------------------------------------------ end

    public boolean stop(CommandSender sender) {
        if (state == GameState.IDLE) {
            plugin.messages().send(sender, "hunt.not-running");
            return false;
        }
        return endHunt(Winner.NONE);
    }

    public boolean endHunt(Winner winner) {
        if (state == GameState.IDLE || state == GameState.ENDED) {
            return false;
        }
        long duration = System.currentTimeMillis() - session.startedAtMillis();
        setState(GameState.ENDED);

        plugin.startSequence().playEndEffects(winner);
        String winnerName = switch (winner) {
            case RUNNERS -> "RUNNERS";
            case HUNTERS -> "HUNTERS";
            case NONE -> "NONE";
        };
        String durationText = HudManager.formatDuration(duration);
        for (Player player : participants()) {
            plugin.messages().send(player, "hunt.summary",
                    Placeholder.unparsed("duration", durationText),
                    Placeholder.unparsed("winner", winnerName),
                    Placeholder.unparsed("diamonds", String.valueOf(session.diamondsMined())),
                    Placeholder.unparsed("zonehits", String.valueOf(session.stats().zoneHits())));
        }
        plugin.console().success("Hunt ended. Winner: " + winnerName + " · " + durationText
                + " · Diamonds: " + session.diamondsMined()
                + " · Zone hits: " + session.stats().zoneHits()
                + " · Deaths: " + session.stats().deaths().values().stream().mapToInt(Integer::intValue).sum());
        if (plugin.config().statsEnabled()) {
            plugin.stats().recordHunt(winner, session, duration);
        }
        plugin.getServer().getPluginManager().callEvent(
                new io.github.manhunt.api.event.HuntEndEvent(plugin, winner, duration, session));

        cleanup();
        setState(GameState.IDLE);
        return true;
    }

    private void cleanup() {
        if (plugin.huntExtension() != null) {
            plugin.huntExtension().huntCleanup();
        }
        if (headStartTask != null) {
            headStartTask.cancel();
            headStartTask = null;
        }
        for (BukkitTask task : tasks) {
            task.cancel();
        }
        tasks.clear();
        for (BukkitTask task : graceTasks.values()) {
            task.cancel();
        }
        graceTasks.clear();
        plugin.startSequence().shutdown();
        plugin.dangerZones().shutdown();
        plugin.flight().cleanupAll();
        plugin.perks().cleanupApplied();
        plugin.compass().removeTrackers();
        plugin.hud().hideAll();

        for (Player player : plugin.getServer().getOnlinePlayers()) {
            GameMode mode = savedGameModes.get(player.getUniqueId());
            if (mode != null) {
                player.setGameMode(mode);
            }
        }
        savedGameModes.clear();
        restoreBlindness();

        // Clear ability balls from inventories.
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            var contents = player.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                if (plugin.abilityItems().isAbility(contents[i])) {
                    player.getInventory().setItem(i, null);
                }
            }
        }
        session.resetHunt();
    }

    private void restoreBlindness() {
        for (UUID id : blindedByPlugin) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) {
                player.removePotionEffect(PotionEffectType.BLINDNESS);
            }
        }
        for (Map.Entry<UUID, PotionEffect> entry : savedBlindness.entrySet()) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player != null) {
                player.addPotionEffect(entry.getValue());
            }
        }
        blindedByPlugin.clear();
        savedBlindness.clear();
    }

    private void restoreSavedGameMode(Player player) {
        GameMode mode = savedGameModes.remove(player.getUniqueId());
        if (mode != null && player.getGameMode() != mode) {
            player.setGameMode(mode);
        }
    }

    private void notifyRoleChanged(Player player) {
        if (plugin.huntExtension() != null) {
            plugin.huntExtension().roleChanged(player);
        }
    }

    public void eliminateRunner(UUID id, String name, String reason) {
        if (session.eliminatedRunners().contains(id)) {
            return;
        }
        int lives = session.runnerLives().merge(id, -1, Integer::sum);
        if (lives > 0) {
            plugin.console().info("Runner " + reason + ": " + name + " (" + lives + " lives left)");
            return;
        }
        session.eliminatedRunners().add(id);
        plugin.console().info("Runner eliminated (" + reason + "): " + name);
        Player online = plugin.getServer().getPlayer(id);
        if (online != null && !online.isDead()) {
            online.setGameMode(plugin.config().eliminatedGamemode());
        }
        plugin.getServer().getPluginManager().callEvent(
                new io.github.manhunt.api.event.RunnerEliminatedEvent(plugin, id, name, reason));
        checkRunnerWinCondition();
    }

    private void checkRunnerWinCondition() {
        if (state == GameState.IDLE || state == GameState.ENDED) {
            return;
        }
        for (Map.Entry<UUID, Role> entry : session.roles().entrySet()) {
            if (entry.getValue() == Role.RUNNER
                    && !session.eliminatedRunners().contains(entry.getKey())) {
                return;
            }
        }
        endHunt(Winner.HUNTERS);
    }

    // ------------------------------------------------------------------ events

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (state != GameState.HEAD_START || !plugin.config().freezeHuntersDuringHeadStart()) {
            return;
        }
        Player player = event.getPlayer();
        if (!session.isHunter(player.getUniqueId())) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getBlockX() != to.getBlockX()
                || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ()) {
            Location locked = from.clone();
            locked.setYaw(to.getYaw());
            locked.setPitch(to.getPitch());
            event.setTo(locked);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!isParticipant(player) || state == GameState.IDLE || state == GameState.ENDED) {
            return;
        }
        session.stats().death(player.getUniqueId());
        if (session.isRunner(player.getUniqueId())) {
            eliminateRunner(player.getUniqueId(), player.getName(), "died");
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        BukkitTask grace = graceTasks.remove(player.getUniqueId());
        if (grace != null) {
            grace.cancel();
            plugin.console().info("Runner reconnected: " + player.getName());
        }
        if (state == GameState.IDLE || !isParticipant(player)) {
            return;
        }
        if (session.eliminatedRunners().contains(player.getUniqueId())) {
            player.setGameMode(plugin.config().eliminatedGamemode());
        }
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            plugin.perks().applyPerks(player);
            if (session.isHunter(player.getUniqueId())) {
                plugin.compass().ensureCompass(player);
            }
        }, 5L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (state != GameState.IDLE && session.isRunner(player.getUniqueId())
                && session.eliminatedRunners().contains(player.getUniqueId())) {
            plugin.getServer().getScheduler().runTask(plugin,
                    () -> player.setGameMode(plugin.config().eliminatedGamemode()));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!isParticipant(player)) {
            return;
        }
        if (isHuntActive() && session.isRunner(player.getUniqueId())
                && !session.eliminatedRunners().contains(player.getUniqueId())) {
            int grace = plugin.config().disconnectGraceSeconds();
            plugin.console().info("Runner disconnected: " + player.getName() + " (grace " + grace + "s)");
            BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                graceTasks.remove(player.getUniqueId());
                if (plugin.getServer().getPlayer(player.getUniqueId()) == null
                        && !session.eliminatedRunners().contains(player.getUniqueId())) {
                    eliminateRunner(player.getUniqueId(), player.getName(), "disconnect timeout");
                }
            }, grace * 20L);
            graceTasks.put(player.getUniqueId(), task);
        }
        plugin.milestones().checkFlight();
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntityType() == org.bukkit.entity.EntityType.ENDER_DRAGON
                && state == GameState.RUNNING
                && event.getEntity().getWorld().getEnvironment() == org.bukkit.World.Environment.THE_END) {
            endHunt(Winner.RUNNERS);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
        if (state != GameState.HEAD_START || !plugin.config().freezeHuntersDuringHeadStart()) {
            return;
        }
        Player player = event.getPlayer();
        if (!session.isHunter(player.getUniqueId())) {
            return;
        }
        var cause = event.getCause();
        if (cause != org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN
                && cause != org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.COMMAND) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onServerLoad(org.bukkit.event.server.ServerLoadEvent event) {
        if (event.getType() == org.bukkit.event.server.ServerLoadEvent.LoadType.RELOAD) {
            plugin.console().error("Server /reload detected - Manhunt does not support it. Restart the server instead.");
        }
    }

    public void shutdown() {
        if (state != GameState.IDLE) {
            plugin.console().info("Cleaning up active hunt");
        }
        if (state != GameState.IDLE) {
            cleanup();
            setState(GameState.IDLE);
        } else {
            cleanup();
        }
    }

    /** Scheduled tasks owned by this manager, for diagnostics. */
    public int activeTaskCount() {
        return tasks.size() + graceTasks.size() + (headStartTask == null ? 0 : 1);
    }
}
