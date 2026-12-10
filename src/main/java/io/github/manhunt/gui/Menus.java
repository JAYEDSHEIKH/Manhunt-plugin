package io.github.manhunt.gui;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.admin.Setting;
import io.github.manhunt.ability.AbilityType;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.Role;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffectType;

/** Builds every admin menu. */
public final class Menus {

    private final ManhuntPlugin plugin;
    private final MiniMessage mm = MiniMessage.miniMessage();

    public Menus(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    private Component text(String key) {
        return mm.deserialize(plugin.messages().string(key));
    }

    private Button button(Material material, String labelKey, String loreKey, Consumer<GuiClick> action) {
        return Button.of(material, text(labelKey), List.of(text(loreKey)), action);
    }

    private int[] slots(int rows) {
        List<Integer> list = new ArrayList<>();
        for (int row = 1; row < rows - 1; row++) {
            for (int col = 1; col < 8; col++) {
                list.add(row * 9 + col);
            }
        }
        return list.stream().mapToInt(Integer::intValue).toArray();
    }

    // ------------------------------------------------------------------ main

    public Menu main(Player player) {
        Menu menu = new Menu(plugin, "main", 6, "manhunt.admin.gui");
        menu.content(view -> {
            view.set(10, button(Material.DIAMOND_SWORD, "gui.main.hunt", "gui.main.hunt-lore",
                    click -> plugin.menus().open(click.player(), hunt())));
            view.set(12, button(Material.PLAYER_HEAD, "gui.main.players", "gui.main.players-lore",
                    click -> plugin.menus().open(click.player(), players())));
            view.set(14, button(Material.CHEST, "gui.main.items", "gui.main.items-lore",
                    click -> plugin.menus().open(click.player(), itemTargets())));
            view.set(16, button(Material.BREWING_STAND, "gui.main.effects", "gui.main.effects-lore",
                    click -> plugin.menus().open(click.player(), effectTargets())));
            view.set(28, button(Material.COMPARATOR, "gui.main.settings", "gui.main.settings-lore",
                    click -> plugin.menus().open(click.player(), settings())));
            view.set(30, button(Material.BOOK, "gui.main.stats", "gui.main.stats-lore",
                    click -> plugin.menus().open(click.player(), stats())));
            view.set(32, button(Material.KNOWLEDGE_BOOK, "gui.main.help", "gui.main.help-lore",
                    click -> plugin.menus().open(click.player(), help())));
            for (GuiExtension extension : plugin.menus().extensions()) {
                extension.contribute(view);
            }
        });
        return menu;
    }

    /** Players without manhunt.admin.gui see status/help instead of the admin menu. */
    public Menu statusView() {
        Menu menu = new Menu(plugin, "help", 6, "manhunt.status");
        menu.content(view -> {
            view.set(13, button(Material.COMPASS, "gui.status.title", "gui.status.lore", null));
            view.set(22, button(Material.BOOK, "gui.help.title", "gui.help.lore", null));
        });
        return menu;
    }

    // ------------------------------------------------------------------ hunt

    public Menu hunt() {
        Menu menu = new Menu(plugin, "hunt", 6, "manhunt.admin.hunt");
        menu.liveRefresh(true);
        menu.content(view -> {
            view.set(10, button(Material.LIME_CONCRETE, "gui.hunt.start", "gui.hunt.start-lore",
                    click -> plugin.adminActions().start(click.player())));
            view.set(12, button(Material.RED_CONCRETE, "gui.hunt.stop", "gui.hunt.stop-lore",
                    click -> plugin.menus().open(click.player(), new ConfirmMenu(plugin,
                            text("gui.confirm.stop"), view,
                            () -> plugin.adminActions().stop(click.player())))));
            view.set(14, button(Material.GOLDEN_SWORD, "gui.hunt.win-runners", "gui.hunt.win-lore",
                    click -> plugin.menus().open(click.player(), new ConfirmMenu(plugin,
                            text("gui.confirm.win"), view,
                            () -> plugin.adminActions().win(click.player(), GameManager.Winner.RUNNERS)))));
            view.set(16, button(Material.IRON_SWORD, "gui.hunt.win-hunters", "gui.hunt.win-lore",
                    click -> plugin.menus().open(click.player(), new ConfirmMenu(plugin,
                            text("gui.confirm.win"), view,
                            () -> plugin.adminActions().win(click.player(), GameManager.Winner.HUNTERS)))));
            view.set(28, button(Material.BARRIER, "gui.hunt.reset", "gui.hunt.reset-lore",
                    click -> plugin.menus().open(click.player(), new ConfirmMenu(plugin,
                            text("gui.confirm.reset"), view,
                            () -> plugin.adminActions().reset(click.player())))));
            view.set(31, Button.display(info(Material.CLOCK, "gui.hunt.state", plugin.game().state().name())));
            view.set(33, Button.display(info(Material.PLAYER_HEAD, "gui.hunt.counts",
                    plugin.game().countRole(Role.HUNTER) + " hunters / "
                            + plugin.game().countRole(Role.RUNNER) + " runners")));
        });
        return menu;
    }

    private ItemStack info(Material material, String labelKey, String value) {
        ItemStack stack = new ItemStack(material);
        stack.editMeta(meta -> {
            meta.displayName(text(labelKey));
            meta.lore(List.of(mm.deserialize("<gray>" + value)));
        });
        return stack;
    }

    // ------------------------------------------------------------------ players

    public PagedMenu players() {
        PagedMenu menu = new PagedMenu(plugin, "players", 6, "manhunt.admin.roles", slots(6));
        menu.entries(plugin.getServer().getOnlinePlayers().stream().map(player ->
                Button.of(head(player), click -> {
                    if (click.shift()) {
                        Role role = plugin.game().session().roleOf(player.getUniqueId());
                        if (role != null) {
                            plugin.adminActions().removeRole(click.player(), List.of(player), role);
                        }
                    } else {
                        plugin.adminActions().cycleRole(click.player(), player);
                    }
                    plugin.menus().open(click.player(), players());
                })).toList());
        return menu;
    }

    private ItemStack head(Player player) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        stack.editMeta(SkullMeta.class, meta -> {
            meta.setOwningPlayer(player);
            Role role = plugin.game().session().roleOf(player.getUniqueId());
            meta.displayName(mm.deserialize("<white>" + player.getName()));
            meta.lore(List.of(mm.deserialize("<gray>Role: <white>" + (role == null ? "none" : role.name())),
                    mm.deserialize("<gray>Left-click: cycle · Shift-click: remove")));
        });
        return stack;
    }

    // ------------------------------------------------------------------ items

    public PagedMenu itemTargets() {
        PagedMenu menu = new PagedMenu(plugin, "items", 6, "manhunt.admin.items", slots(6));
        menu.entries(plugin.getServer().getOnlinePlayers().stream().map(player ->
                Button.of(head(player), click -> plugin.menus().open(click.player(), itemsFor(player))))
                .toList());
        return menu;
    }

    public Menu itemsFor(Player target) {
        Menu menu = new Menu(plugin, "items", 4, "manhunt.admin.items");
        menu.content(view -> {
            view.set(10, button(Material.COMPASS, "gui.items.compass", "gui.items.compass-lore",
                    click -> plugin.adminActions().giveCompass(click.player(), target)));
            view.set(12, button(Material.HEART_OF_THE_SEA, "gui.items.zone", "gui.items.zone-lore",
                    click -> plugin.menus().open(click.player(), tierMenu(target, view))));
            view.set(14, button(Material.FEATHER, "gui.items.flight", "gui.items.flight-lore",
                    click -> plugin.adminActions().giveBall(click.player(), target, AbilityType.FLIGHT, 1)));
            view.set(16, button(Material.SHULKER_BOX, "gui.items.kit", "gui.items.kit-lore",
                    click -> plugin.adminActions().giveKit(click.player(), target, 1)));
            view.set(31, Button.display(head(target)));
        });
        return menu;
    }

    private Menu tierMenu(Player target, Menu parent) {
        Menu menu = new Menu(plugin, "items", 3, "manhunt.admin.items");
        menu.parent(parent);
        menu.content(view -> {
            for (int tier = 1; tier <= plugin.config().maxTier(); tier++) {
                int value = tier;
                view.set(9 + tier, button(Material.HEART_OF_THE_SEA, "gui.items.tier", "gui.items.tier-lore",
                        click -> plugin.adminActions().giveBall(click.player(), target, AbilityType.DANGER_ZONE, value)));
            }
        });
        return menu;
    }

    // ------------------------------------------------------------------ effects

    public PagedMenu effectTargets() {
        PagedMenu menu = new PagedMenu(plugin, "effects", 6, "manhunt.admin.effects", slots(6));
        menu.entries(plugin.getServer().getOnlinePlayers().stream().map(player ->
                Button.of(head(player), click -> plugin.menus().open(click.player(), effectsFor(player))))
                .toList());
        return menu;
    }

    public PagedMenu effectsFor(Player target) {
        List<PotionEffectType> types = new ArrayList<>();
        for (PotionEffectType type : Registry.MOB_EFFECT) {
            types.add(type);
        }
        types.sort(java.util.Comparator.comparing(type -> type.getKey().getKey()));
        PagedMenu menu = new PagedMenu(plugin, "effects", 6, "manhunt.admin.effects", slots(6));
        menu.parent(effectTargets());
        menu.entries(types.stream().map(type -> Button.of(effectItem(type),
                click -> plugin.menus().open(click.player(), amplifierMenu(target, type, menu)))).toList());
        return menu;
    }

    private ItemStack effectItem(PotionEffectType type) {
        ItemStack stack = new ItemStack(Material.POTION);
        stack.editMeta(meta -> {
            meta.displayName(mm.deserialize("<white>" + type.getKey().getKey().replace('_', ' ')));
            meta.lore(List.of(mm.deserialize("<gray>Click to choose amplifier")));
        });
        return stack;
    }

    private Menu amplifierMenu(Player target, PotionEffectType type, Menu parent) {
        Menu menu = new Menu(plugin, "effects", 3, "manhunt.admin.effects");
        menu.parent(parent);
        menu.content(view -> {
            for (int amplifier = 0; amplifier < 5; amplifier++) {
                int value = amplifier;
                view.set(10 + amplifier, Button.of(new ItemStack(Material.GLOWSTONE_DUST),
                        click -> plugin.adminActions().givePerk(click.player(), target, type, value)));
            }
            view.set(22, button(Material.MILK_BUCKET, "gui.effects.clear", "gui.effects.clear-lore",
                    click -> plugin.adminActions().clearPerks(click.player(), target, null)));
        });
        return menu;
    }

    // ------------------------------------------------------------------ settings

    public PagedMenu settings() {
        PagedMenu menu = new PagedMenu(plugin, "settings", 6, "manhunt.admin.settings", slots(6));
        menu.entries(Setting.ALL.stream().map(setting -> Button.of(settingItem(setting),
                click -> {
                    Object next = setting.next(plugin.getConfig(), click.right(), click.shift());
                    plugin.adminActions().setSetting(click.player(), setting.path(), next);
                    plugin.menus().open(click.player(), settings());
                })).toList());
        menu.extra(page -> {
            page.set(45, button(Material.LIME_DYE, "gui.settings.save", "gui.settings.save-lore",
                    click -> plugin.adminActions().saveSettings(click.player())));
            page.set(48, button(Material.ARROW, "gui.settings.reload", "gui.settings.reload-lore",
                    click -> plugin.adminActions().reload(click.player())));
            page.set(50, button(Material.RED_DYE, "gui.settings.reset", "gui.settings.reset-lore",
                    click -> plugin.menus().open(click.player(), new ConfirmMenu(plugin,
                            text("gui.confirm.settings"), page,
                            () -> {
                                for (Setting setting : Setting.ALL) {
                                    plugin.adminActions().resetSetting(click.player(), setting.path(), setting.defaultValue());
                                }
                            }))));
        });
        return menu;
    }

    private ItemStack settingItem(Setting setting) {
        ItemStack stack = new ItemStack(Material.PAPER);
        stack.editMeta(meta -> {
            meta.displayName(mm.deserialize("<white>" + setting.label()));
            List<Component> lore = new ArrayList<>();
            lore.add(mm.deserialize("<gray>Current: <white>" + setting.displayValue(plugin.getConfig())));
            lore.add(mm.deserialize("<gray>Default: <white>" + setting.defaultValue()));
            lore.add(mm.deserialize("<gray>Path: <dark_gray>" + setting.path()));
            if (setting.nextHunt()) {
                lore.add(mm.deserialize("<yellow>Applies next hunt"));
            }
            lore.add(mm.deserialize("<gray>Left/right: change · Shift: x10"));
            meta.lore(lore);
        });
        return stack;
    }

    // ------------------------------------------------------------------ stats / help

    public PagedMenu stats() {
        PagedMenu menu = new PagedMenu(plugin, "stats", 6, "manhunt.admin.gui", slots(6));
        menu.entries(plugin.stats().debugSnapshot().entrySet().stream().map(entry -> {
            ItemStack stack = new ItemStack(Material.PAPER);
            stack.editMeta(meta -> {
                meta.displayName(mm.deserialize("<white>" + entry.getKey()));
                meta.lore(List.of(mm.deserialize("<gray>" + entry.getValue())));
            });
            return Button.display(stack);
        }).toList());
        return menu;
    }

    public Menu help() {
        Menu menu = new Menu(plugin, "help", 6, "manhunt.status");
        menu.content(view -> {
            view.set(13, button(Material.BOOK, "gui.help.title", "gui.help.lore", null));
            view.set(20, Button.display(info(Material.NAME_TAG, "gui.help.nodes", "manhunt.admin.*")));
            view.set(22, button(Material.WRITABLE_BOOK, "gui.help.commands", "gui.help.commands-lore",
                    click -> click.player().performCommand("manhunt help")));
            view.set(24, button(Material.REDSTONE_TORCH, "gui.help.doctor", "gui.help.doctor-lore", click -> {
                if (!click.player().hasPermission("manhunt.admin.doctor")) {
                    plugin.messages().send(click.player(), "general.no-permission");
                    return;
                }
                click.player().performCommand("manhunt doctor");
            }));
            link(view, 30, "gui.help.docs", plugin.config().docsLink());
            link(view, 32, "gui.help.support", plugin.config().supportLink());
        });
        return menu;
    }

    private void link(Menu menu, int slot, String labelKey, String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        Component name = text(labelKey).clickEvent(
                net.kyori.adventure.text.event.ClickEvent.openUrl(url));
        menu.set(slot, Button.of(Material.PAPER, name,
                List.of(mm.deserialize("<gray>" + url)), null));
    }
}
