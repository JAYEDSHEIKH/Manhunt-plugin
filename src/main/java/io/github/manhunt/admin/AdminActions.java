package io.github.manhunt.admin;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.ability.AbilityType;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.Role;
import java.util.List;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

/** One action layer shared by commands and the GUI. */
public final class AdminActions {

    private final ManhuntPlugin plugin;

    public AdminActions(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean start(CommandSender actor) {
        boolean started = plugin.game().start(actor);
        audit(actor, "hunt start", "-");
        return started;
    }

    public boolean stop(CommandSender actor) {
        boolean stopped = plugin.game().stop(actor);
        audit(actor, "hunt stop", "-");
        return stopped;
    }

    public void win(CommandSender actor, GameManager.Winner winner) {
        plugin.game().endHunt(winner);
        audit(actor, "hunt win", winner.name());
    }

    public void reset(CommandSender actor) {
        plugin.game().shutdown();
        audit(actor, "hunt reset", "-");
    }

    public void addRole(CommandSender actor, List<Player> players, Role role) {
        plugin.game().addToRole(players, role, actor);
        audit(actor, "role add " + role, names(players));
    }

    public void removeRole(CommandSender actor, List<Player> players, Role role) {
        plugin.game().removeFromRole(players, role, actor);
        audit(actor, "role remove " + role, names(players));
    }

    public void allHunters(CommandSender actor) {
        List<Player> players = List.copyOf(plugin.getServer().getOnlinePlayers());
        plugin.game().addToRole(players, Role.HUNTER, actor);
        audit(actor, "role all hunters", names(players));
    }

    public void cycleRole(CommandSender actor, Player player) {
        Role role = plugin.game().session().roleOf(player.getUniqueId());
        if (role == null) {
            addRole(actor, List.of(player), Role.HUNTER);
        } else if (role == Role.HUNTER) {
            addRole(actor, List.of(player), Role.RUNNER);
        } else {
            removeRole(actor, List.of(player), Role.RUNNER);
        }
    }

    public void giveCompass(CommandSender actor, Player target) {
        plugin.compass().giveCompass(target);
        audit(actor, "item compass", target.getName());
    }

    public void giveBall(CommandSender actor, Player target, AbilityType type, int tier) {
        int clamped = Math.max(1, Math.min(plugin.config().maxTier(), tier));
        Delivery delivery = giveItem(target, plugin.abilityItems().create(type, clamped));
        if (!delivery.delivered()) {
            audit(actor, "item " + type.id() + " T" + clamped + " failed", target.getName());
            return;
        }
        plugin.getServer().getPluginManager().callEvent(
                new io.github.manhunt.api.event.AbilityAwardEvent(plugin, target, type, clamped, "admin"));
        audit(actor, "item " + type.id() + " T" + clamped
                + (delivery.dropped() ? " dropped" : ""), target.getName());
        if (delivery.dropped()) {
            plugin.messages().send(actor, "ability.inventory-full-sender",
                    Placeholder.unparsed("player", target.getName()),
                    Placeholder.unparsed("ability", type.display()),
                    Placeholder.unparsed("tier", String.valueOf(clamped)));
        }
    }

    private record Delivery(boolean delivered, boolean dropped) {
    }

    /** Adds the item, dropping owner-bound leftovers so a full inventory never loses the ball. */
    private Delivery giveItem(Player player, ItemStack stack) {
        var leftover = player.getInventory().addItem(stack);
        if (leftover.isEmpty()) {
            return new Delivery(true, false);
        }
        boolean duringHunt = plugin.game().isHuntActive();
        boolean delivered = false;
        for (ItemStack remaining : leftover.values()) {
            Item item = dropOwnerBound(player, remaining);
            if (item != null) {
                delivered = true;
                retryReturn(player, item, duringHunt);
            }
        }
        if (delivered) {
            plugin.messages().send(player, "ability.inventory-full");
        }
        return new Delivery(delivered, delivered);
    }

    private Item dropOwnerBound(Player player, ItemStack stack) {
        Item item = player.getWorld().dropItemNaturally(player.getLocation(), stack);
        item.setOwner(player.getUniqueId());
        item.setPickupDelay(0);
        return item;
    }

    private void retryReturn(Player player, Item item, boolean duringHunt) {
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || !item.isValid()) {
                return;
            }
            if (duringHunt && !plugin.game().isHuntActive()) {
                return;
            }
            if (player.getInventory().firstEmpty() == -1) {
                return;
            }
            ItemStack stack = item.getItemStack().clone();
            item.remove();
            var leftover = player.getInventory().addItem(stack);
            if (leftover.isEmpty()) {
                plugin.messages().send(player, "ability.inventory-returned");
                return;
            }
            for (ItemStack remaining : leftover.values()) {
                dropOwnerBound(player, remaining);
            }
            plugin.messages().send(player, "ability.inventory-full");
        }, 100L);
    }

    public void giveKit(CommandSender actor, Player target, int tier) {
        plugin.compass().giveCompass(target);
        for (AbilityType type : AbilityType.values()) {
            giveBall(actor, target, type, tier);
        }
    }

    public void givePerk(CommandSender actor, Player target, PotionEffectType type, int amplifier) {
        plugin.perks().give(target, type, amplifier);
        audit(actor, "perk give " + type.getKey().getKey() + " " + amplifier, target.getName());
    }

    public void clearPerks(CommandSender actor, Player target, PotionEffectType type) {
        plugin.perks().clear(target, type);
        audit(actor, "perk clear " + (type == null ? "all" : type.getKey().getKey()), target.getName());
    }

    public void setSetting(CommandSender actor, String path, Object value) {
        plugin.getConfig().set(path, value);
        audit(actor, "setting " + path, String.valueOf(value));
    }

    public void saveSettings(CommandSender actor) {
        plugin.saveConfigPreservingComments();
        audit(actor, "settings save", "config.yml");
    }

    public void reload(CommandSender actor) {
        plugin.reload();
        audit(actor, "settings reload", "config.yml");
    }

    public void resetSetting(CommandSender actor, String path, Object value) {
        plugin.getConfig().set(path, value);
        audit(actor, "setting reset " + path, String.valueOf(value));
    }

    public void statsReset(CommandSender actor) {
        plugin.stats().debugReset();
        audit(actor, "stats reset", "stats.yml");
    }

    public void scenario(CommandSender actor, String scenario) {
        audit(actor, "debug scenario", scenario);
    }

    public void debugAction(CommandSender actor, String action, String target) {
        audit(actor, "debug " + action, target);
    }

    private void audit(CommandSender actor, String what, String target) {
        plugin.console().info("AUDIT " + actor.getName() + " | " + what + " | " + target);
    }

    private static String names(List<Player> players) {
        return players.stream().map(Player::getName).reduce((a, b) -> a + "," + b).orElse("-");
    }
}
