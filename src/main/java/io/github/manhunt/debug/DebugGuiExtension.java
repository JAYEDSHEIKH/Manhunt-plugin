package io.github.manhunt.debug;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.gui.Button;
import io.github.manhunt.gui.GuiExtension;
import io.github.manhunt.gui.Menu;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Adds the Debug entry to the admin GUI through the extension hook. */
public final class DebugGuiExtension implements GuiExtension {

    private final ManhuntPlugin plugin;
    private final MiniMessage mm = MiniMessage.miniMessage();

    public DebugGuiExtension(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    private Component text(String key, net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... resolvers) {
        return mm.deserialize(plugin.messages().string(key), resolvers);
    }

    @Override
    public void contribute(Menu main) {
        Player viewer = main.viewer();
        if (!plugin.config().debugCommandsEnabled() || viewer == null
                || !viewer.hasPermission("manhunt.debug")) {
            return;
        }
        main.set(34, Button.of(Material.REDSTONE_TORCH, text("gui.debug.title"), List.of(text("gui.debug.enable-lore",
                net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed("state", "true"))),
                click -> plugin.menus().open(click.player(), debugMenu())));
    }

    private Menu debugMenu() {
        Menu menu = new Menu(plugin, "debug", 6, "manhunt.debug");
        menu.set(10, dispatch(Material.CROSSBOW, "gui.debug.scenario-runner", "scenario runner"));
        menu.set(11, dispatch(Material.BOW, "gui.debug.scenario-hunter", "scenario hunter"));
        menu.set(12, dispatch(Material.NETHER_PORTAL, "gui.debug.scenario-portal", "scenario portal"));
        menu.set(13, dispatch(Material.DIAMOND_ORE, "gui.debug.scenario-diamonds", "scenario diamonds"));
        menu.set(14, dispatch(Material.FEATHER, "gui.debug.scenario-flight", "scenario flight"));
        menu.set(15, dispatch(Material.BARRIER, "gui.debug.scenario-stop", "scenario stop"));
        menu.set(20, dispatch(Material.ZOMBIE_HEAD, "gui.debug.spawn-hunter", "dummy spawn hunter 1"));
        menu.set(21, dispatch(Material.ZOMBIE_HEAD, "gui.debug.spawn-runner", "dummy spawn runner 1"));
        menu.set(22, dispatch(Material.LEVER, "gui.debug.clear-dummies", "dummy clear"));
        menu.set(30, dispatch(Material.COMPARATOR, "gui.debug.verify", "verify"));
        menu.set(31, dispatch(Material.BOOK, "gui.debug.state", "state"));
        menu.set(32, dispatch(Material.LIGHTNING_ROD, "gui.debug.zone-sim", "zone-sim 1000"));
        menu.set(33, dispatch(Material.PAPER, "gui.debug.stats", "stats dump"));
        menu.set(34, dispatch(Material.GLOWSTONE_DUST, "gui.debug.logs-on", "logs debug on"));
        menu.set(35, dispatch(Material.GUNPOWDER, "gui.debug.logs-off", "logs debug off"));
        menu.set(40, Button.of(Material.REDSTONE, text("gui.debug.enable", 
                net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed("state",
                        String.valueOf(plugin.config().debugCommandsEnabled()))), List.of(),
                click -> {
                    plugin.getConfig().set("debug.commands-enabled", !plugin.config().debugCommandsEnabled());
                    plugin.menus().open(click.player(), debugMenu());
                }));
        return menu;
    }

    private Button dispatch(Material material, String labelKey, String command) {
        return Button.of(material, text(labelKey), List.of(), click ->
                click.player().performCommand("manhunt debug " + command));
    }
}
