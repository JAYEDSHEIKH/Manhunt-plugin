package io.github.manhunt.command;

import java.util.List;
import org.bukkit.command.CommandSender;

/**
 * Single source of truth for the player-facing command list. The help screen
 * reads from here, grouped and filtered by permission.
 */
public final class CommandRegistry {

    /** Help groups, in display order. */
    public static final List<String> GROUPS = List.of("hunt", "players", "items", "effects", "admin");

    public record Entry(String id, String group, String permission) {

        public boolean visibleTo(CommandSender sender) {
            return permission.isEmpty() || sender.hasPermission(permission);
        }
    }

    public static final List<Entry> ENTRIES = List.of(
            new Entry("start", "hunt", "manhunt.admin.hunt"),
            new Entry("start-force", "hunt", "manhunt.admin.hunt"),
            new Entry("stop", "hunt", "manhunt.admin.hunt"),
            new Entry("win", "hunt", "manhunt.admin.hunt"),
            new Entry("reset", "hunt", "manhunt.admin.hunt"),
            new Entry("status", "hunt", "manhunt.status"),
            new Entry("status-full", "hunt", "manhunt.admin.hunt"),
            new Entry("hunter-add", "players", "manhunt.admin.roles"),
            new Entry("hunter-remove", "players", "manhunt.admin.roles"),
            new Entry("runner-add", "players", "manhunt.admin.roles"),
            new Entry("runner-remove", "players", "manhunt.admin.roles"),
            new Entry("list", "players", "manhunt.admin.roles"),
            new Entry("give", "items", "manhunt.admin.items"),
            new Entry("zone", "items", "manhunt.admin.items"),
            new Entry("zone-clear", "items", "manhunt.admin.items"),
            new Entry("compass", "items", ""),
            new Entry("effect-give", "effects", "manhunt.admin.effects"),
            new Entry("effect-clear", "effects", "manhunt.admin.effects"),
            new Entry("effect-list", "effects", "manhunt.admin.effects"),
            new Entry("menu", "admin", "manhunt.admin.gui"),
            new Entry("reload", "admin", "manhunt.admin.settings"),
            new Entry("doctor", "admin", "manhunt.admin.doctor"),
            new Entry("doctor-dump", "admin", "manhunt.admin.doctor"),
            new Entry("doctor-verify", "admin", "manhunt.admin.doctor"),
            new Entry("doctor-compass", "admin", "manhunt.admin.doctor"),
            new Entry("stats", "admin", "manhunt.status"),
            new Entry("stats-reset", "admin", "manhunt.admin.settings"),
            new Entry("spin", "admin", "manhunt.spin"),
            new Entry("help", "admin", ""));

    private CommandRegistry() {
    }
}
