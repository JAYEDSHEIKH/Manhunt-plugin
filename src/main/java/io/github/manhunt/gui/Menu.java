package io.github.manhunt.gui;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.util.Keys;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Base inventory menu. */
public class Menu {

    protected final ManhuntPlugin plugin;
    private final String id;
    private final int rows;
    private String permission;
    private boolean liveRefresh;
    private Menu parent;
    private final Map<Integer, Button> buttons = new HashMap<>();
    private final Set<Integer> warnedSlots = new HashSet<>();
    private MenuHolder holder;
    private Inventory inventory;
    private Player viewer;
    private Consumer<Menu> content;

    public Menu(ManhuntPlugin plugin, String id, int rows, String permission) {
        this.plugin = plugin;
        this.id = id;
        this.rows = Math.max(1, Math.min(6, rows));
        this.permission = permission;
    }

    public String id() {
        return id;
    }

    public int rows() {
        return rows;
    }

    public String permission() {
        return permission;
    }

    public void permission(String permission) {
        this.permission = permission;
    }

    public boolean liveRefresh() {
        return liveRefresh;
    }

    public void liveRefresh(boolean liveRefresh) {
        this.liveRefresh = liveRefresh;
    }

    public Menu parent() {
        return parent;
    }

    public void parent(Menu parent) {
        this.parent = parent;
    }

    public Inventory inventory() {
        return inventory;
    }

    /**
     * Buttons are added here so they are built during render, after the viewer
     * has been assigned by {@link MenuManager#open}.
     */
    public Menu content(Consumer<Menu> content) {
        this.content = content;
        return this;
    }

    protected void build() {
    }

    public void render() {
        if (holder == null) {
            holder = new MenuHolder(this);
            inventory = Bukkit.createInventory(holder, rows * 9, plugin.guiConfig().title(id));
            holder.inventory(inventory);
        }
        buttons.clear();
        inventory.clear();
        frame();
        if (content != null) {
            content.accept(this);
        }
        build();
        buttons.forEach((slot, button) -> inventory.setItem(slot, tag(button.item())));
    }

    public void refresh() {
        if (inventory == null) {
            return;
        }
        render();
    }

    protected void frame() {
        Button filler = plugin.guiConfig().fillerButton();
        for (int slot = 0; slot < rows * 9; slot++) {
            if (slot < 9 || slot >= (rows - 1) * 9 || slot % 9 == 0 || slot % 9 == 8) {
                set(slot, filler);
            }
        }
        if (parent != null) {
            set((rows - 1) * 9, plugin.guiConfig().button("back",
                    click -> plugin.menus().open(click.player(), parent)));
        }
        set(rows * 9 - 1, plugin.guiConfig().button("close", click -> click.player().closeInventory()));
    }

    public void set(int slot, Button button) {
        int size = rows * 9;
        if (slot < 0 || slot >= size) {
            plugin.console().warn("Menu '" + id + "': slot " + slot + " is outside 0.." + (size - 1)
                    + ", ignoring it");
            return;
        }
        if (button == null) {
            buttons.remove(slot);
            if (inventory != null) {
                inventory.setItem(slot, null);
            }
            return;
        }
        Button previous = buttons.get(slot);
        if (previous != null && previous != button && !isFiller(previous) && warnedSlots.add(slot)) {
            plugin.console().warn("Menu '" + id + "': replacing the button at slot " + slot
                    + " - check the layout");
        }
        buttons.put(slot, button);
        if (inventory != null) {
            inventory.setItem(slot, tag(button.item()));
        }
    }

    private boolean isFiller(Button button) {
        return button.action() == null && button.item().isSimilar(plugin.guiConfig().fillerButton().item());
    }

    public Button get(int slot) {
        return buttons.get(slot);
    }

    public void onClick(GuiClick click) {
        Button button = buttons.get(click.slot());
        if (button != null && button.action() != null) {
            button.action().accept(click);
        }
    }

    private ItemStack tag(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return stack;
        }
        ItemStack copy = stack.clone();
        copy.editMeta(meta -> meta.getPersistentDataContainer()
                .set(Keys.MENU_ITEM, PersistentDataType.BYTE, (byte) 1));
        return copy;
    }

    public Component title() {
        return plugin.guiConfig().title(id);
    }

    public Player viewer() {
        return viewer;
    }

    public void viewer(Player viewer) {
        this.viewer = viewer;
    }
}
