package io.github.manhunt.gui;

import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public record Button(ItemStack item, Consumer<GuiClick> action) {

    public static Button of(Material material, Component name, List<Component> lore, Consumer<GuiClick> action) {
        if (material == null || !material.isItem()) {
            throw new IllegalArgumentException("Material " + material + " is not an item and cannot be used as a button");
        }
        ItemStack stack = new ItemStack(material);
        stack.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            if (!lore.isEmpty()) {
                meta.lore(lore.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
            }
        });
        return new Button(stack, action);
    }

    public static Button of(ItemStack item, Consumer<GuiClick> action) {
        return new Button(item, action);
    }

    public static Button display(ItemStack item) {
        return new Button(item, null);
    }
}
