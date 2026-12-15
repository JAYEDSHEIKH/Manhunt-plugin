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
    private final Map<UUID, Map<PotionEffectType, PotionEffect>> previousEffects = new HashMap<>();
    private boolean cleaning;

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
            removeApplied(player, null);
            list.clear();
            plugin.messages().send(player, "perk.cleared", Placeholder.unparsed("player", player.getName()));
            return;
        }
        removeApplied(player, type);
        list.removeIf(perk -> perk.type().equals(type));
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

    public boolean hasAnyPerk(Player player) {
        List<Perk> list = perks.get(player.getUniqueId());
        return list != null && !list.isEmpty();
    }

    /** Assigned perks for one player (diagnostics). */
    public List<Perk> perksOf(UUID id) {
        return List.copyOf(perks.getOrDefault(id, List.of()));
    }

    /** Effect types currently applied by the plugin to one player (diagnostics). */
    public Set<PotionEffectType> appliedEffects(UUID id) {
        return Set.copyOf(applied.getOrDefault(id, Set.of()));
    }

    /** True while the plugin is restoring/removing its own effects. */
    public boolean isCleaning() {
        return cleaning;
    }

    public void applyPerks(Player player) {
        if (!player.isOnline()) {
            plugin.console().debug("Skipped perk apply for offline player " + player.getName());
            return;
        }
        if (!plugin.game().isHuntActive()) {
            plugin.console().debug("Skipped perk apply for " + player.getName() + " (no active hunt)");
            return;
        }
        if (player.isDead()) {
            // Respawn reapplies the perks.
            plugin.console().debug("Skipped perk apply for dead player " + player.getName());
            return;
        }
        List<Perk> list = perks.get(player.getUniqueId());
        if (list == null || list.isEmpty()) {
            return;
        }
        UUID id = player.getUniqueId();
        Set<PotionEffectType> types = applied.computeIfAbsent(id, key -> new HashSet<>());
        Map<PotionEffectType, PotionEffect> previous = previousEffects.get(id);
        for (Perk perk : list) {
            PotionEffect effect = new PotionEffect(perk.type(), PotionEffect.INFINITE_DURATION,
                    perk.amplifier(), true, plugin.config().showEffectParticles(), plugin.config().showEffectIcon());
            PotionEffect existing = player.getPotionEffect(perk.type());
            if (existing != null && !isPluginEffect(existing, perk) && !types.contains(perk.type())
                    && (previous == null || !previous.containsKey(perk.type()))) {
                if (previous == null) {
                    previous = new HashMap<>();
                    previousEffects.put(id, previous);
                }
                previous.put(perk.type(), existing);
                plugin.console().debug("Saved pre-existing " + effectName(perk.type())
                        + " for " + player.getName() + " before applying perk");
            }
            player.addPotionEffect(effect);
            types.add(perk.type());
        }
        plugin.console().debug("Applied " + list.size() + " perk(s) to " + player.getName());
    }

    /** Removes only effects the plugin applied, restoring any pre-existing ones. Perk assignments are kept. */
    public void cleanupApplied() {
        cleaning = true;
        try {
            for (Map.Entry<UUID, Set<PotionEffectType>> entry : applied.entrySet()) {
                Player player = plugin.getServer().getPlayer(entry.getKey());
                if (player == null) {
                    continue;
                }
                Map<PotionEffectType, PotionEffect> previous = previousEffects.get(entry.getKey());
                for (PotionEffectType type : entry.getValue()) {
                    restore(player, type, previous);
                }
            }
        } finally {
            cleaning = false;
        }
        applied.clear();
        previousEffects.clear();
    }

    private void removeApplied(Player player, PotionEffectType type) {
        UUID id = player.getUniqueId();
        Set<PotionEffectType> types = applied.get(id);
        Map<PotionEffectType, PotionEffect> previous = previousEffects.get(id);
        cleaning = true;
        try {
            if (type == null) {
                if (types != null) {
                    for (PotionEffectType appliedType : types) {
                        restore(player, appliedType, previous);
                    }
                    types.clear();
                }
            } else {
                restore(player, type, previous);
                if (types != null) {
                    types.remove(type);
                }
            }
        } finally {
            cleaning = false;
        }
        if (type == null) {
            previousEffects.remove(id);
        } else if (previous != null) {
            previous.remove(type);
            if (previous.isEmpty()) {
                previousEffects.remove(id);
            }
        }
    }

    private void restore(Player player, PotionEffectType type, Map<PotionEffectType, PotionEffect> previous) {
        if (previous != null && previous.containsKey(type)) {
            player.removePotionEffect(type);
            player.addPotionEffect(previous.get(type));
            plugin.console().debug("Restored pre-existing " + effectName(type) + " for " + player.getName());
            return;
        }
        PotionEffect current = player.getPotionEffect(type);
        Perk perk = perkFor(player, type);
        if (current == null || perk == null) {
            return;
        }
        if (isPluginEffect(current, perk)) {
            player.removePotionEffect(type);
            plugin.console().debug("Removed applied perk " + effectName(type) + " from " + player.getName());
        } else {
            plugin.console().debug("Kept stronger " + effectName(type) + " on " + player.getName());
        }
    }

    private Perk perkFor(Player player, PotionEffectType type) {
        List<Perk> list = perks.get(player.getUniqueId());
        if (list == null) {
            return null;
        }
        for (Perk perk : list) {
            if (perk.type().equals(type)) {
                return perk;
            }
        }
        return null;
    }

    private static boolean isPluginEffect(PotionEffect effect, Perk perk) {
        return effect.getType().equals(perk.type())
                && effect.getAmplifier() == perk.amplifier()
                && effect.getDuration() == PotionEffect.INFINITE_DURATION;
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
