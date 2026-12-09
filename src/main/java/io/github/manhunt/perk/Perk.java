package io.github.manhunt.perk;

import org.bukkit.potion.PotionEffectType;

/** A persistent potion effect assigned by an admin. */
public record Perk(PotionEffectType type, int amplifier) {
}
