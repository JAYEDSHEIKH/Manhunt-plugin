package io.github.manhunt.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.inventory.ItemStack;

public record GuiClick(Player player, ClickType clickType, InventoryAction action, int slot, ItemStack item) {

    public boolean shift() {
        return clickType.isShiftClick();
    }

    public boolean right() {
        return clickType.isRightClick();
    }
}
