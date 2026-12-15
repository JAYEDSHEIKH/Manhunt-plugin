package io.github.manhunt.debug;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.HuntExtension;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.Map;
import org.bukkit.entity.Player;

/**
 * Development-only extension: wires the debug command tree, dummy participants,
 * the debug GUI and automatic verification into the production plugin without
 * the production code depending on any of it.
 */
public final class DebugExtension implements HuntExtension {

    private ManhuntPlugin plugin;
    private DummyManager dummies;
    private DebugCommands commands;
    private DebugVerifyListener verify;
    private DebugGuiExtension gui;

    @Override
    public void onEnable(ManhuntPlugin plugin) {
        this.plugin = plugin;
        DebugMessages messages = new DebugMessages(plugin);
        dummies = new DummyManager(plugin);
        gui = new DebugGuiExtension(plugin, messages);
        commands = new DebugCommands(plugin, dummies, gui, messages);
        verify = new DebugVerifyListener(plugin, commands);

        plugin.participants().addFallbackResolver(dummies::resolveParticipant);
        plugin.getServer().getPluginManager().registerEvents(dummies, plugin);
        plugin.getServer().getPluginManager().registerEvents(verify, plugin);
        plugin.menus().addExtension(gui);
    }

    @Override
    public void onDisable() {
        if (commands != null) {
            commands.shutdown();
        }
        if (dummies != null) {
            dummies.shutdown();
        }
    }

    @Override
    public void attachCommands(LiteralArgumentBuilder<CommandSourceStack> root) {
        commands.attach(root);
    }

    @Override
    public void roleChanged(Player player) {
        verify.roleChanged(player);
    }

    @Override
    public void huntRunning() {
        dummies.releaseHunters();
    }

    @Override
    public void huntCleanup() {
        commands.restoreScenarioOverrides();
        dummies.clear();
    }

    @Override
    public int activeTaskCount() {
        int tasks = 0;
        if (dummies != null) {
            tasks += dummies.activeTaskCount();
        }
        if (commands != null) {
            tasks += commands.activeTaskCount();
        }
        return tasks;
    }

    @Override
    public Map<String, String> diagnostics() {
        return dummies == null ? Map.of()
                : Map.of("Dummies", String.valueOf(dummies.dummies().size()));
    }
}
