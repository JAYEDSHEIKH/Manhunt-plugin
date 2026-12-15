package io.github.manhunt.ability;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.HuntSession;
import java.util.List;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.inventory.ItemStack;

/** Diamond milestone and Nether round-trip tracking. */
public final class MilestoneTracker implements Listener {

    private final ManhuntPlugin plugin;

    public MilestoneTracker(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        if (plugin.game().state() != GameState.RUNNING) {
            return;
        }
        Player player = event.getPlayer();
        HuntSession session = plugin.game().session();
        if (!session.isHunter(player.getUniqueId())) {
            return;
        }
        Block block = event.getBlockState().getBlock();
        if (block.getType() != Material.DIAMOND_ORE && block.getType() != Material.DEEPSLATE_DIAMOND_ORE) {
            return;
        }
        int diamonds = 0;
        for (Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            if (stack.getType() == Material.DIAMOND) {
                diamonds += stack.getAmount();
            }
        }
        if (diamonds <= 0) {
            return;
        }
        session.addDiamonds(diamonds);
        plugin.console().debug("Diamonds mined: +" + diamonds + " (team total " + session.diamondsMined() + ")");
        awardMilestones();
        plugin.hud().updateDiamondProgress();
    }

    private void awardMilestones() {
        HuntSession session = plugin.game().session();
        int perTier = plugin.config().diamondsPerTier();
        int maxTier = plugin.config().maxTier();
        while (session.diamondsMined() >= session.nextDiamondMilestone()) {
            int milestone = session.nextDiamondMilestone();
            int tier = Math.min(milestone / perTier, maxTier);
            List<Player> recipients = plugin.game().participants().stream()
                    .filter(plugin.game()::isActiveParticipant).toList();
            int awarded = 0;
            for (Player recipient : recipients) {
                if (give(recipient, AbilityType.DANGER_ZONE, tier)) {
                    awarded++;
                }
            }
            plugin.console().milestone("Milestone " + milestone + "/" + milestone + " diamonds -> Danger Zone T"
                    + tier + " given to " + awarded + " participant(s)");
            for (Player online : plugin.getServer().getOnlinePlayers()) {
                if (plugin.game().isParticipant(online)) {
                    online.sendMessage(plugin.messages().prefixed("ability.milestone",
                            Placeholder.unparsed("diamonds", String.valueOf(milestone)),
                            Placeholder.unparsed("tier", String.valueOf(tier))));
                    online.showTitle(net.kyori.adventure.title.Title.title(
                            plugin.messages().raw("ability.milestone-title",
                                    Placeholder.unparsed("tier", String.valueOf(tier))),
                            plugin.messages().raw("ability.milestone-subtitle"),
                            net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO,
                                    java.time.Duration.ofSeconds(2), java.time.Duration.ofMillis(500))));
                    online.playSound(online.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                }
            }
            session.setNextDiamondMilestone(milestone + perTier);
        }
    }

    // TODO(remove-debug)
    public void debugSetDiamonds(int value) {
        HuntSession session = plugin.game().session();
        session.setDiamonds(value);
        awardMilestones();
        int perTier = plugin.config().diamondsPerTier();
        session.setNextDiamondMilestone(((session.diamondsMined() / perTier) + 1) * perTier);
        plugin.hud().updateDiamondProgress();
    }

    private boolean give(Player player, AbilityType type, int tier) {
        ItemStack stack = plugin.abilityItems().create(type, tier);
        boolean delivered = false;
        var leftover = player.getInventory().addItem(stack);
        if (leftover.isEmpty()) {
            delivered = true;
        } else {
            for (ItemStack remaining : leftover.values()) {
                Item item = player.getWorld().dropItemNaturally(player.getLocation(), remaining);
                item.setOwner(player.getUniqueId());
                item.setPickupDelay(0);
                delivered = true;
            }
            if (delivered) {
                plugin.messages().send(player, "ability.inventory-full");
            }
        }
        if (!delivered) {
            return false;
        }
        plugin.getServer().getPluginManager().callEvent(new io.github.manhunt.api.event.AbilityAwardEvent(
                plugin, player, type, tier, type == AbilityType.FLIGHT ? "flight" : "milestone"));
        plugin.messages().send(player, "ability.ball-given",
                Placeholder.unparsed("ability", type.display()),
                Placeholder.unparsed("tier", String.valueOf(tier)));
        return true;
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        if (plugin.game().state() != GameState.RUNNING) {
            return;
        }
        Player player = event.getPlayer();
        HuntSession session = plugin.game().session();
        if (!session.isHunter(player.getUniqueId())) {
            return;
        }
        World from = event.getFrom();
        World to = player.getWorld();
        if (to.getEnvironment() == World.Environment.NETHER) {
            session.huntersVisitedNether().add(player.getUniqueId());
            plugin.console().debug(player.getName() + " entered the Nether");
        }
        if (from.getEnvironment() == World.Environment.NETHER
                && to.getEnvironment() == World.Environment.NORMAL
                && session.huntersVisitedNether().contains(player.getUniqueId())) {
            session.huntersReturnedFromNether().add(player.getUniqueId());
            plugin.console().debug(player.getName() + " returned from the Nether");
        }
        checkFlight();
    }

    public void checkFlight() {
        HuntSession session = plugin.game().session();
        if (session.flightAwarded() || plugin.game().state() != GameState.RUNNING) {
            return;
        }
        List<Player> hunters = session.onlineHunters(plugin.getServer()).stream()
                .filter(plugin.game()::isActiveParticipant).toList();
        if (hunters.isEmpty()) {
            return;
        }
        for (Player hunter : hunters) {
            if (!session.huntersReturnedFromNether().contains(hunter.getUniqueId())) {
                return;
            }
        }
        session.setFlightAwarded(true);
        List<Player> recipients = plugin.game().participants().stream()
                .filter(plugin.game()::isActiveParticipant).toList();
        for (Player recipient : recipients) {
            give(recipient, AbilityType.FLIGHT, 1);
        }
        plugin.console().event("Flight ball awarded to " + recipients.size()
                + " participant(s) (Nether round trip complete)");
        for (Player recipient : recipients) {
            recipient.sendMessage(plugin.messages().prefixed("ability.flight-awarded"));
        }
    }
}
