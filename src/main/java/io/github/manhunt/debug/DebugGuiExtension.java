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
        boolean enabled = plugin.config().debugCommandsEnabled();
        List<Component> lore = enabled
                ? List.of(text("gui.debug.enable-lore", Placeholder.unparsed("state", "true")))
                : List.of(text("gui.debug.enable-lore", Placeholder.unparsed("state", "false")),
                        text("gui.debug.open-disabled-lore"));
        main.set(34, Button.of(Material.REDSTONE_TORCH, text("gui.debug.title"), lore,
                click -> plugin.menus().open(click.player(), debugMenu())));
    }

    public Menu debugMenu() {
        Menu menu = new Menu(plugin, "debug", 6, "manhunt.debug");
        menu.content(view -> {
            boolean enabled = plugin.config().debugCommandsEnabled();
            view.set(4, Button.of(enabled ? Material.LIME_DYE : Material.RED_DYE,
                    text(enabled ? "gui.debug.status-enabled" : "gui.debug.status-disabled"),
                    enabled
                            ? List.of(text("gui.debug.status-lore-enabled"))
                            : List.of(text("gui.debug.status-lore-disabled"),
                                    text("gui.debug.status-lore-hint")),
                    null));
            view.set(10, dispatch(Material.CROSSBOW, "gui.debug.scenario-runner", "scenario runner"));
            view.set(11, dispatch(Material.BOW, "gui.debug.scenario-hunter", "scenario hunter"));
            view.set(12, dispatch(Material.ENDER_EYE, "gui.debug.scenario-portal", "scenario portal"));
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
                    Placeholder.unparsed("state", String.valueOf(enabled))),
                    List.of(text("gui.debug.enable-lore", Placeholder.unparsed("state",
                                    String.valueOf(enabled))),
                            text(enabled ? "gui.debug.toggle-off-lore" : "gui.debug.toggle-on-lore")),
                    click -> {
                        plugin.getConfig().set("debug.commands-enabled",
                                !plugin.config().debugCommandsEnabled());
                        plugin.saveConfigPreservingComments();
                        plugin.menus().open(click.player(), debugMenu());
                    }));
        });
        return menu;
    }

    private Button dispatch(Material material, String labelKey, String command) {
        boolean enabled = plugin.config().debugCommandsEnabled();
        List<Component> lore = enabled ? List.of() : List.of(text("gui.debug.action-disabled-lore"));
        return Button.of(material, text(labelKey), lore, click -> {
            if (!plugin.config().debugCommandsEnabled()) {
                plugin.messages().send(click.player(), "debug.disabled");
                return;
            }
            click.player().performCommand("manhunt debug " + command);
        });
    }
}
