package io.github.manhunt.ability;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitTask;

/** A live Danger Zone: center, area check, remaining time and its ticking task. */
public final class DangerZone {

    private final World world;
    private final Location center;
    private final int size;
    private final int verticalRange;
    private final int tier;
    private int remainingTicks;
    private BukkitTask task;
    private BukkitTask endTask;
    private BukkitTask visualTask;

    public DangerZone(World world, Location center, int size, int verticalRange, int tier, int durationTicks) {
        this.world = world;
        this.center = center;
        this.size = size;
        this.verticalRange = verticalRange;
        this.tier = tier;
        this.remainingTicks = durationTicks;
    }

    public World world() {
        return world;
    }

    public Location center() {
        return center;
    }

    public int size() {
        return size;
    }

    public int verticalRange() {
        return verticalRange;
    }

    public int tier() {
        return tier;
    }

    public int remainingTicks() {
        return remainingTicks;
    }

    public void consumeTicks(int ticks) {
        remainingTicks -= ticks;
    }

    public boolean contains(Location location) {
        if (location.getWorld() == null || !location.getWorld().equals(world)) {
            return false;
        }
        double dx = Math.abs(location.getX() - center.getX());
        double dz = Math.abs(location.getZ() - center.getZ());
        double dy = Math.abs(location.getY() - center.getY());
        return dx < size / 2.0 && dz < size / 2.0 && dy <= verticalRange;
    }

    public void task(BukkitTask task) {
        this.task = task;
    }

    public void endTask(BukkitTask endTask) {
        this.endTask = endTask;
    }

    public void visualTask(BukkitTask visualTask) {
        this.visualTask = visualTask;
    }

    public void cancel() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (endTask != null) {
            endTask.cancel();
            endTask = null;
        }
        if (visualTask != null) {
            visualTask.cancel();
            visualTask = null;
        }
    }
}
