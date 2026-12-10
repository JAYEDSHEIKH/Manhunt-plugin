package io.github.manhunt.gui;

import io.github.manhunt.ManhuntPlugin;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;

/** Yes/no confirmation menu. */
public class ConfirmMenu extends Menu {

    private final Component prompt;
    private final Runnable confirm;

    public ConfirmMenu(ManhuntPlugin plugin, Component prompt, Menu parent, Runnable confirm) {
        super(plugin, "confirm", 3, parent == null ? null : parent.permission());
        this.prompt = prompt;
        this.confirm = confirm;
        parent(parent);
    }

    @Override
    protected void build() {
        set(13, Button.of(Material.PAPER, prompt, List.of(), null));
        set(11, plugin.guiConfig().button("confirm", click -> {
            click.player().closeInventory();
            confirm.run();
        }));
        set(15, plugin.guiConfig().button("cancel", click -> {
            if (parent() != null) {
                plugin.menus().open(click.player(), parent());
            } else {
                click.player().closeInventory();
            }
        }));
    }
}
