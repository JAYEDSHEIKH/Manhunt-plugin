package io.github.manhunt.ability;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.util.Keys;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Creates and identifies the ability balls through the Persistent Data Container. */
public final class AbilityItems {

    private final ManhuntPlugin plugin;

    public AbilityItems(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public ItemStack create(AbilityType type, int tier) {
        Material material = type == AbilityType.DANGER_ZONE
                ? plugin.config().dangerZoneItem()
                : plugin.config().flightItem();
        ItemStack stack = new ItemStack(material);
        stack.editMeta(meta -> {
            meta.displayName(plugin.messages().raw(nameKey(type), Placeholder.unparsed("tier", String.valueOf(tier)))
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(java.util.List.of(lore(type, tier).decoration(TextDecoration.ITALIC, false)));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(Keys.ABILITY, PersistentDataType.STRING, type.id());
            meta.getPersistentDataContainer().set(Keys.TIER, PersistentDataType.INTEGER, tier);
        });
        return stack;
    }

    private net.kyori.adventure.text.Component lore(AbilityType type, int tier) {
        if (type == AbilityType.DANGER_ZONE) {
            var zone = plugin.config().zoneTier(tier);
            return plugin.messages().raw("ability.lore.danger-zone",
                    Placeholder.unparsed("size", String.valueOf(plugin.config().zoneSize())),
                    Placeholder.unparsed("seconds", String.valueOf(zone.durationSeconds())),
                    Placeholder.unparsed("interval", String.valueOf(zone.strikeIntervalTicks())));
        }
        return plugin.messages().raw("ability.lore.flight",
                Placeholder.unparsed("seconds", String.valueOf(plugin.config().flightDurationSeconds())));
    }

    private String nameKey(AbilityType type) {
        return type == AbilityType.DANGER_ZONE ? "ability.name.danger-zone" : "ability.name.flight";
    }

    public AbilityType abilityOf(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return null;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return null;
        }
        String id = meta.getPersistentDataContainer().get(Keys.ABILITY, PersistentDataType.STRING);
        return id == null ? null : AbilityType.fromId(id);
    }

    public int tierOf(ItemStack stack) {
        if (stack == null) {
            return 1;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return 1;
        }
        Integer tier = meta.getPersistentDataContainer().get(Keys.TIER, PersistentDataType.INTEGER);
        return tier == null ? 1 : tier;
    }

    public boolean isAbility(ItemStack stack) {
        return abilityOf(stack) != null;
    }
}
