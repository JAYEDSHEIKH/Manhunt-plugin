package io.github.manhunt.hook;

import cn.myrealm.spintowin.hooks.items.AbstractItemHook;
import cn.myrealm.spintowin.manager.HookManager;
import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.ability.AbilityType;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Every SpinToWin-specific line lives here. Only instantiated when SpinToWin is present.
 *
 * <p>Registers a Manhunt item hook so SpinToWin reward/price configs can use
 * {@code hook-plugin: Manhunt} with the ids {@code compass}, {@code danger_zone} and
 * {@code flight}. An optional {@code ;;tier} suffix is accepted for ability balls,
 * e.g. {@code danger_zone;;3}. It also opens a SpinToWin UI for the {@code /manhunt spin}
 * command.</p>
 */
public final class SpinToWinHook extends AbstractItemHook implements SpinIntegration {

    private final ManhuntPlugin plugin;
    private boolean hooked;

    public SpinToWinHook(ManhuntPlugin plugin) {
        super("Manhunt");
        this.plugin = plugin;
    }

    public boolean register() {
        try {
            if (HookManager.hookManager == null) {
                plugin.console().warn("SpinToWin hook manager is not ready - item hook skipped.");
                return false;
            }
            HookManager.hookManager.registerNewItemHook(getPluginName(), this);
            hooked = true;
            plugin.console().success("SpinToWin hook enabled (items: compass, danger_zone, flight)");
            return true;
        } catch (Throwable ex) {
            plugin.console().warn("SpinToWin hook failed to load: " + ex.getMessage());
            return false;
        }
    }

    @Override
    public boolean isHooked() {
        return hooked;
    }

    @Override
    public ItemStack getHookItemByID(Player player, String itemID) {
        if (itemID == null) {
            return returnNullItem("null");
        }
        String id = itemID;
        int tier = 1;
        int separator = itemID.indexOf(";;");
        if (separator >= 0) {
            id = itemID.substring(0, separator);
            try {
                tier = Math.max(1, Integer.parseInt(itemID.substring(separator + 2)));
            } catch (NumberFormatException ignored) {
                tier = 1;
            }
        }
        return switch (id.toLowerCase(Locale.ROOT)) {
            case "compass", "tracker" -> plugin.compass().createCompass();
            case "danger_zone", "danger-zone" -> plugin.abilityItems().create(AbilityType.DANGER_ZONE, tier);
            case "flight" -> plugin.abilityItems().create(AbilityType.FLIGHT, tier);
            default -> returnNullItem(itemID);
        };
    }

    @Override
    public String getIDByItemStack(ItemStack stack) {
        if (plugin.compass().isTracker(stack)) {
            return "compass";
        }
        AbilityType type = plugin.abilityItems().abilityOf(stack);
        return type == null ? null : type.id();
    }

    @Override
    public void openSpin(Player player, String ui) {
        if (player == null) {
            return;
        }
        List<String> available = uiNames();
        String target = ui == null || ui.isBlank() ? defaultUi(available) : ui;
        if (target == null || !available.contains(target)) {
            plugin.messages().send(player, "spin.no-ui");
            return;
        }
        // SpinToWin has no API for opening a UI; its own command is the supported entry point.
        player.performCommand("s2w open " + target);
    }

    @Override
    public List<String> uiNames() {
        List<String> names = new ArrayList<>();
        Plugin spinToWin = plugin.getServer().getPluginManager().getPlugin("SpinToWin");
        if (spinToWin == null) {
            return names;
        }
        File[] files = new File(spinToWin.getDataFolder(), "ui").listFiles();
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                if (file.isFile() && name.endsWith(".yml")) {
                    names.add(name.substring(0, name.length() - 4));
                }
            }
        }
        names.sort(String::compareTo);
        return names;
    }

    private String defaultUi(List<String> names) {
        if (names.contains("example")) {
            return "example";
        }
        return names.isEmpty() ? null : names.get(0);
    }
}
