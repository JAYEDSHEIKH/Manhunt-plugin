package io.github.manhunt.compass;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.HuntSession;
import io.github.manhunt.core.Participant;
import io.github.manhunt.core.Role;
import io.github.manhunt.util.Keys;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** Builds, updates and re-gives the hunter compass. */
public final class CompassManager {

    private final ManhuntPlugin plugin;
    /** runner -> (world id -> last portal-exit location in that world) */
    private final Map<UUID, Map<UUID, Location>> portalLocations = new HashMap<>();
    private final java.util.Set<UUID> awaitingPickup = new java.util.HashSet<>();
    private BukkitTask updateTask;
    private int safetyCounter;

    public CompassManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void startTask() {
        if (updateTask != null) {
            updateTask.cancel();
        }
        int period = plugin.config().compassUpdateTicks();
        updateTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, period, period);
    }

    private void tick() {
        HuntSession session = plugin.game().session();
        GameState state = plugin.game().state();
        if (state == GameState.RUNNING || state == GameState.HEAD_START) {
            for (Player hunter : session.onlineHunters(plugin.getServer())) {
                updateCompass(hunter);
            }
            // Remember where every runner (real or dummy) was last seen, per dimension.
            for (Participant runner : plugin.participants().all()) {
                if (session.isRunner(runner.uuid()) && !session.eliminatedRunners().contains(runner.uuid())) {
                    recordLocation(runner.uuid(), runner.world(), runner.location());
                }
            }
            safetyCounter++;
            if (safetyCounter >= 5) {
                safetyCounter = 0;
                for (Player hunter : session.onlineHunters(plugin.getServer())) {
                    ensureCompass(hunter);
                }
            }
        }
    }

    public ItemStack createCompass() {
        ItemStack stack = new ItemStack(org.bukkit.Material.COMPASS);
        stack.editMeta(meta -> {
            meta.displayName(plugin.messages().raw("compass.name").decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(plugin.messages().raw("compass.lore").decoration(TextDecoration.ITALIC, false)));
            meta.getPersistentDataContainer().set(Keys.TRACKER, PersistentDataType.BYTE, (byte) 1);
        });
        return stack;
    }

    public boolean isTracker(ItemStack stack) {
        if (stack == null || stack.getType() != org.bukkit.Material.COMPASS || !stack.hasItemMeta()) {
            return false;
        }
        var meta = stack.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(Keys.TRACKER, PersistentDataType.BYTE);
    }

    public boolean hasTracker(Player player) {
        for (ItemStack stack : player.getInventory().getContents()) {
            if (isTracker(stack)) {
                return true;
            }
        }
        return false;
    }

    public void giveCompass(Player player) {
        if (hasTracker(player)) {
            awaitingPickup.remove(player.getUniqueId());
            return;
        }
        ItemStack stack = createCompass();
        if (player.getInventory().firstEmpty() == -1) {
            // Drop at most one compass while the player has no room; retry once they do.
            if (awaitingPickup.add(player.getUniqueId())) {
                dropFor(player, stack);
            }
            return;
        }
        awaitingPickup.remove(player.getUniqueId());
        var leftover = player.getInventory().addItem(stack);
        for (ItemStack remaining : leftover.values()) {
            if (awaitingPickup.add(player.getUniqueId())) {
                dropFor(player, remaining);
            }
        }
    }

    /** Keeps exactly one tracker in the inventory, removing duplicates. */
    public void ensureSingleCompass(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        boolean kept = false;
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            if (!isTracker(stack)) {
                continue;
            }
            if (!kept) {
                kept = true;
                if (stack.getAmount() > 1) {
                    stack.setAmount(1);
                    player.getInventory().setItem(i, stack);
                }
                continue;
            }
            player.getInventory().setItem(i, null);
        }
        if (!kept) {
            giveCompass(player);
        }
    }

    private void dropFor(Player player, ItemStack stack) {
        Item item = player.getWorld().dropItemNaturally(player.getLocation(), stack);
        item.setOwner(player.getUniqueId());
        item.setPickupDelay(0);
    }

    public void ensureCompass(Player player) {
        if (player.isOnline() && plugin.game().session().isHunter(player.getUniqueId())) {
            ensureSingleCompass(player);
        }
    }

    private void updateCompass(Player hunter) {
        HuntSession session = plugin.game().session();
        Participant target = resolveTarget(hunter);
        if (target == null) {
            hunter.sendActionBar(plugin.messages().raw("compass.no-target"));
            return;
        }
        World hunterWorld = hunter.getWorld();
        boolean sameWorld = target.world().equals(hunterWorld);
        Location aim;
        if (sameWorld) {
            aim = target.location();
        } else {
            aim = portalLocations.getOrDefault(target.uuid(), Map.of()).get(hunterWorld.getUID());
            if (aim == null) {
                aim = session.runnerLastLocation()
                        .getOrDefault(target.uuid(), Map.of())
                        .get(hunterWorld.getUID());
            }
        }
        if (aim == null) {
            hunter.sendActionBar(plugin.messages().raw("compass.no-signal",
                    Placeholder.unparsed("target", target.displayName())));
            return;
        }

        int slot = findTrackerSlot(hunter);
        if (slot < 0) {
            giveCompass(hunter);
            slot = findTrackerSlot(hunter);
            if (slot < 0) {
                return;
            }
        }
        ItemStack stack = hunter.getInventory().getItem(slot);
        if (stack != null) {
            Location lodestone = aim.clone();
            stack.editMeta(CompassMeta.class, meta -> {
                meta.setLodestone(lodestone);
                meta.setLodestoneTracked(false);
            });
            hunter.getInventory().setItem(slot, stack);
        }

        if (plugin.game().state() == GameState.HEAD_START) {
            return;
        }
        if (plugin.config().compassShowDistance() && sameWorld) {
            int distance = (int) Math.round(Math.sqrt(aim.distanceSquared(hunter.getLocation())));
            hunter.sendActionBar(plugin.messages().raw("compass.tracking",
                    Placeholder.unparsed("target", target.displayName()),
                    Placeholder.unparsed("distance", String.valueOf(distance)),
                    Placeholder.unparsed("world", target.world().getName())));
        } else {
            hunter.sendActionBar(plugin.messages().raw("compass.tracking",
                    Placeholder.unparsed("target", target.displayName()),
                    Placeholder.unparsed("distance", "?"),
                    Placeholder.unparsed("world", "Last known: " + hunterWorld.getName())));
        }
    }

    private int findTrackerSlot(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isTracker(contents[i])) {
                return i;
            }
        }
        return -1;
    }

    public Participant resolveTarget(Player hunter) {
        HuntSession session = plugin.game().session();
        List<Participant> runners = plugin.participants().runners();
        if (runners.isEmpty()) {
            return null;
        }
        UUID targetId = session.hunterTarget().get(hunter.getUniqueId());
        if (targetId != null) {
            for (Participant runner : runners) {
                if (runner.uuid().equals(targetId)) {
                    return runner;
                }
            }
        }
        Participant first = runners.get(0);
        session.hunterTarget().put(hunter.getUniqueId(), first.uuid());
        return first;
    }

    public void cycleTarget(Player hunter) {
        HuntSession session = plugin.game().session();
        List<Participant> runners = new ArrayList<>(plugin.participants().runners());
        if (runners.isEmpty()) {
            plugin.messages().send(hunter, "compass.no-target");
            return;
        }
        UUID current = session.hunterTarget().get(hunter.getUniqueId());
        int index = 0;
        for (int i = 0; i < runners.size(); i++) {
            if (runners.get(i).uuid().equals(current)) {
                index = (i + 1) % runners.size();
                break;
            }
        }
        session.hunterTarget().put(hunter.getUniqueId(), runners.get(index).uuid());
        plugin.console().event("Compass target: " + hunter.getName() + " -> " + runners.get(index).displayName());
        updateCompass(hunter);
    }

    public void recordLocation(UUID runnerId, World world, Location location) {
        if (world == null || location == null) {
            return;
        }
        plugin.game().session().runnerLastLocation()
                .computeIfAbsent(runnerId, id -> new HashMap<>())
                .put(world.getUID(), location.clone());
    }

    /** Records the portal-exit location separately from periodic last-seen locations. */
    public void recordPortalLocation(UUID runnerId, World world, Location location) {
        if (world == null || location == null) {
            return;
        }
        portalLocations.computeIfAbsent(runnerId, id -> new HashMap<>())
                .put(world.getUID(), location.clone());
    }

    /** Rebuilds tracker items so name/lore changes from a config reload apply immediately. */
    public void refreshItems() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            ItemStack[] contents = player.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                if (isTracker(contents[i])) {
                    player.getInventory().setItem(i, createCompass());
                }
            }
        }
    }

    // TODO(remove-debug)
    public Location lastKnownLocation(UUID runnerId, World world) {
        Location portal = portalLocations.getOrDefault(runnerId, java.util.Map.of())
                .get(world.getUID());
        if (portal != null) {
            return portal;
        }
        return plugin.game().session().runnerLastLocation()
                .getOrDefault(runnerId, java.util.Map.of())
                .get(world.getUID());
    }

    // TODO(remove-debug)
    public int trackerCount(Player player) {
        int count = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (isTracker(stack)) {
                count++;
            }
        }
        return count;
    }

    // TODO(remove-debug)
    public int stripTrackers(Player player) {
        int removed = 0;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isTracker(contents[i])) {
                player.getInventory().setItem(i, null);
                removed++;
            }
        }
        return removed;
    }

    public void removeTrackers() {
        awaitingPickup.clear();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            ItemStack[] contents = player.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                if (isTracker(contents[i])) {
                    player.getInventory().setItem(i, null);
                }
            }
        }
        portalLocations.clear();
    }

    public void shutdown() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
    }

    /** Scheduled tasks owned by this manager, for diagnostics. */
    public int activeTaskCount() {
        return updateTask == null ? 0 : 1;
    }
}
