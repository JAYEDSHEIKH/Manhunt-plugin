package io.github.manhunt.core;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.manhunt.ManhuntPlugin;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.Map;
import org.bukkit.entity.Player;

/**
 * Optional module that can extend the hunt without the core depending on it.
 * Implementations are discovered with {@link java.util.ServiceLoader}; the
 * production jar contains none. The test build can register one.
 */
public interface HuntExtension {

    /** Called once during plugin enable. */
    void onEnable(ManhuntPlugin plugin);

    /** Called during plugin disable, after the hunt has been cleaned up. */
    default void onDisable() {
    }

    /** Adds command nodes under /manhunt. */
    default void attachCommands(LiteralArgumentBuilder<CommandSourceStack> root) {
    }

    /** A player's hunt role changed. */
    default void roleChanged(Player player) {
    }

    /** The hunt entered the RUNNING state. */
    default void huntRunning() {
    }

    /** The hunt is ending and its runtime state is about to be cleared. */
    default void huntCleanup() {
    }

    /** Scheduled tasks owned by the extension, for diagnostics. */
    default int activeTaskCount() {
        return 0;
    }

    /** Extra labelled values shown by /manhunt doctor. */
    default Map<String, String> diagnostics() {
        return Map.of();
    }
}
