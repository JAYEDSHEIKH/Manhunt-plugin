package io.github.manhunt.debug;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.gui.Button;
import io.github.manhunt.gui.GuiExtension;
import io.github.manhunt.gui.Menu;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Adds the Debug entry to the admin GUI through the extension hook. */
public final class DebugGuiExtension implements GuiExtension {

    private final ManhuntPlugin plugin;
    private final MiniMessage mm = MiniMessage.miniMessage();

    public DebugGuiExtension(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    private Component text(String key, TagResolver... resolvers) {
        return mm.deserialize(plugin.messages().string(key), resolvers);
    }

    @Override
    public void contribute(Menu main) {
        Player viewer = main.viewer();
        if (viewer == null || !viewer.hasPermission("manhunt.debug")) {
            return;
        }
        main.set(34, Button.of(Material.REDSTONE_TORCH, text("gui.debug.title"),
                List.of(text("gui.debug.enable-lore", Placeholder.unparsed("state",
                        String.valueOf(plugin.config().debugCommandsEnabled())))),
                click -> plugin.menus().open(click.player(), debugMenu())));
    }

    public Menu debugMenu() {
        Menu menu = new Menu(plugin, "debug", 6, "manhunt.debug");
        menu.content(view -> {
            view.set(10, dispatch(Material.CROSSBOW, "gui.debug.scenario-runner", "scenario runner"));
            view.set(11, dispatch(Material.BOW, "gui.debug.scenario-hunter", "scenario hunter"));
            view.set(12, dispatch(Material.NETHER_PORTAL, "gui.debug.scenario-portal", "scenario portal"));
            view.set(13, dispatch(Material.DIAMOND_ORE, "gui.debug.scenario-diamonds", "scenario diamonds"));
            view.set(14, dispatch(Material.FEATHER, "gui.debug.scenario-flight", "scenario flight"));
            view.set(15, dispatch(Material.BARRIER, "gui.debug.scenario-stop", "scenario stop"));
            view.set(20, dispatch(Material.ZOMBIE_HEAD, "gui.debug.spawn-hunter", "dummy spawn hunter 1"));
            view.set(21, dispatch(Material.ZOMBIE_HEAD, "gui.debug.spawn-runner", "dummy spawn runner 1"));
            view.set(22, dispatch(Material.LEVER, "gui.debug.clear-dummies", "dummy clear"));
            view.set(30, dispatch(Material.COMPARATOR, "gui.debug.verify", "verify"));
            view.set(31, dispatch(Material.BOOK, "gui.debug.state", "state"));
            view.set(32, dispatch(Material.LIGHTNING_ROD, "gui.debug.zone-sim", "zone-sim 1000"));
            view.set(33, dispatch(Material.PAPER, "gui.debug.stats", "stats dump"));
            view.set(34, dispatch(Material.GLOWSTONE_DUST, "gui.debug.logs-on", "logs debug on"));
            view.set(35, dispatch(Material.GUNPOWDER, "gui.debug.logs-off", "logs debug off"));
            view.set(40, Button.of(Material.REDSTONE, text("gui.debug.enable",
                    Placeholder.unparsed("state", String.valueOf(plugin.config().debugCommandsEnabled()))),
                    List.of(), click -> {
                        plugin.getConfig().set("debug.commands-enabled",
                                !plugin.config().debugCommandsEnabled());
                        plugin.saveConfigPreservingComments();
                        plugin.menus().open(click.player(), debugMenu());
                    }));
        });
        return menu;
    }

    private Button dispatch(Material material, String labelKey, String command) {
        return Button.of(material, text(labelKey), List.of(), click ->
                click.player().performCommand("manhunt debug " + command));
    }
}
