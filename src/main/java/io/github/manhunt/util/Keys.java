package io.github.manhunt.util;

import java.util.Objects;
import org.bukkit.NamespacedKey;

/** All persistent-data keys used by the plugin. */
public final class Keys {

    public static final NamespacedKey TRACKER = key("tracker");
    public static final NamespacedKey ABILITY = key("ability");
    public static final NamespacedKey TIER = key("tier");
    public static final NamespacedKey DUMMY = key("dummy"); // TODO(remove-debug)
    public static final NamespacedKey MENU_ITEM = key("menu_item");

    private Keys() {
    }

    private static NamespacedKey key(String value) {
        return Objects.requireNonNull(NamespacedKey.fromString("manhunt:" + value), "invalid key " + value);
    }
}
