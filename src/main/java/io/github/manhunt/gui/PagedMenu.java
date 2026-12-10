package io.github.manhunt.gui;

import io.github.manhunt.ManhuntPlugin;
import java.util.ArrayList;
import java.util.List;

/** Menu with a fixed set of button slots and previous/next page controls. */
public class PagedMenu extends Menu {

    private final List<Button> entries = new ArrayList<>();
    private final int[] slots;
    private int page;
    private java.util.function.Consumer<PagedMenu> extra;

    public PagedMenu(ManhuntPlugin plugin, String id, int rows, String permission, int[] slots) {
        super(plugin, id, rows, permission);
        this.slots = slots;
    }

    public PagedMenu entries(List<Button> entries) {
        this.entries.clear();
        this.entries.addAll(entries);
        return this;
    }

    public int page() {
        return page;
    }

    public PagedMenu extra(java.util.function.Consumer<PagedMenu> extra) {
        this.extra = extra;
        return this;
    }

    public int pages() {
        return Math.max(1, (entries.size() + slots.length - 1) / slots.length);
    }

    @Override
    protected void build() {
        int start = page * slots.length;
        for (int i = 0; i < slots.length; i++) {
            int index = start + i;
            if (index >= entries.size()) {
                break;
            }
            set(slots[i], entries.get(index));
        }
        int lastRow = (rows() - 1) * 9;
        if (page > 0) {
            set(lastRow + 3, plugin.guiConfig().button("prev", click -> {
                page--;
                plugin.menus().open(click.player(), this);
            }));
        }
        if (page < pages() - 1) {
            set(lastRow + 5, plugin.guiConfig().button("next", click -> {
                page++;
                plugin.menus().open(click.player(), this);
            }));
        }
        if (extra != null) {
            extra.accept(this);
        }
    }
}
