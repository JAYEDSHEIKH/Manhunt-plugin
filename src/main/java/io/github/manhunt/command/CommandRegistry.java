package io.github.manhunt.command;

import java.util.List;
import org.bukkit.command.CommandSender;

/**
 * Single source of truth for the player-facing command list. The help screen
 * and the admin GUI read from here; debug commands are intentionally absent.
 */
public final class CommandRegistry {

    public record Entry(String id, String permission) {

        public boolean visibleTo(CommandSender sender) {
            return permission.isEmpty() || sender.hasPermission(permission);
        }
    }

    public static final List<Entry> ENTRIES = List.of(
            new Entry("menu", "manhunt.admin.gui"),
            new Entry("hunter-add", "manhunt.admin.roles"),
            new Entry("hunter-remove", "manhunt.admin.roles"),
            new Entry("runner-add", "manhunt.admin.roles"),
            new Entry("runner-remove", "manhunt.admin.roles"),
            new Entry("list", "manhunt.admin.roles"),
            new Entry("start", "manhunt.admin.hunt"),
            new Entry("stop", "manhunt.admin.hunt"),
            new Entry("effect-give", "manhunt.admin.effects"),
            new Entry("effect-clear", "manhunt.admin.effects"),
            new Entry("effect-list", "manhunt.admin.effects"),
            new Entry("compass", ""),
            new Entry("status", "manhunt.status"),
            new Entry("reload", "manhunt.admin.settings"),
            new Entry("doctor", "manhunt.admin.doctor"),
            new Entry("doctor-dump", "manhunt.admin.doctor"),
            new Entry("spin", "manhunt.spin"),
            new Entry("help", ""));

    private CommandRegistry() {
    }
}
