package io.github.manhunt.perk;

import io.github.manhunt.ManhuntPlugin;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Stores and applies persistent player effects (perks). */
public final class PerkManager {

    private final ManhuntPlugin plugin;
    private final Map<UUID, List<Perk>> perks = new HashMap<>();
    private final Map<UUID, Set<PotionEffectType>> applied = new HashMap<>();

    public PerkManager(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void give(Player player, PotionEffectType type, int amplifier) {
        List<Perk> list = perks.computeIfAbsent(player.getUniqueId(), id -> new ArrayList<>());
        list.removeIf(perk -> perk.type().equals(type));
        list.add(new Perk(type, amplifier));
        applyPerks(player);
        plugin.messages().send(player, "perk.added",
                Placeholder.unparsed("player", player.getName()),
                Placeholder.unparsed("effect", effectName(type)));
        plugin.console().info("Perk added: " + player.getName() + " <- " + effectName(type)
                + " " + roman(amplifier) + " (infinite)");
    }

    public void clear(Player player, PotionEffectType type) {
        List<Perk> list = perks.get(player.getUniqueId());
        if (list == null) {
            return;
        }
        if (type == null) {
            list.clear();
            removeApplied(player, null);
            plugin.messages().send(player, "perk.cleared", Placeholder.unparsed("player", player.getName()));
            return;
        }
        list.removeIf(perk -> perk.type().equals(type));
        removeApplied(player, type);
        plugin.messages().send(player, "perk.removed",
                Placeholder.unparsed("player", player.getName()),
                Placeholder.unparsed("effect", effectName(type)));
    }

    public void list(Player player) {
        List<Perk> list = perks.getOrDefault(player.getUniqueId(), List.of());
        plugin.messages().send(player, "perk.list-header", Placeholder.unparsed("player", player.getName()));
        if (list.isEmpty()) {
            plugin.messages().send(player, "perk.list-empty");
            return;
        }
        for (Perk perk : list) {
            plugin.messages().send(player, "perk.list-entry",
                    Placeholder.unparsed("effect", effectName(perk.type())),
                    Placeholder.unparsed("amplifier", String.valueOf(perk.amplifier())));
        }
    }

    public boolean hasPerk(Player player, PotionEffectType type) {
        List<Perk> list = perks.get(player.getUniqueId());
        if (list == null) {
            return false;
        }
        return list.stream().anyMatch(perk -> perk.type().equals(type));
    }

    public void applyPerks(Player player) {
        List<Perk> list = perks.get(player.getUniqueId());
        if (list == null || list.isEmpty()) {
            return;
        }
        Set<PotionEffectType> types = applied.computeIfAbsent(player.getUniqueId(), id -> new HashSet<>());
        for (Perk perk : list) {
            player.addPotionEffect(new PotionEffect(perk.type(), PotionEffect.INFINITE_DURATION,
                    perk.amplifier(), true, plugin.config().showEffectParticles(), plugin.config().showEffectIcon()));
            types.add(perk.type());
        }
        plugin.console().debug("Applied " + list.size() + " perk(s) to " + player.getName());
    }

    /** Removes only effects the plugin applied. Perk assignments are kept. */
    public void cleanupApplied() {
        for (Map.Entry<UUID, Set<PotionEffectType>> entry : applied.entrySet()) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            for (PotionEffectType type : entry.getValue()) {
                player.removePotionEffect(type);
            }
        }
        applied.clear();
    }

    private void removeApplied(Player player, PotionEffectType type) {
        Set<PotionEffectType> types = applied.get(player.getUniqueId());
        if (type == null) {
            if (types != null) {
                for (PotionEffectType appliedType : types) {
                    player.removePotionEffect(appliedType);
                }
                types.clear();
            }
            return;
        }
        player.removePotionEffect(type);
        if (types != null) {
            types.remove(type);
        }
    }

    private static String effectName(PotionEffectType type) {
        return type.getKey().getKey().replace('_', ' ');
    }

    private static String roman(int amplifier) {
        int level = amplifier + 1;
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(level);
        };
    }
}
