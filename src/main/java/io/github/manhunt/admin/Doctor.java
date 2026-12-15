package io.github.manhunt.admin;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.HuntSession;
import io.github.manhunt.core.Participant;
import io.github.manhunt.hook.LuckPermsHook;
import io.github.manhunt.hook.PlaceholderApiHook;
import io.github.manhunt.hook.SpinIntegration;
import io.github.manhunt.perk.Perk;
import io.github.manhunt.util.ConfigValidator;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

/** Runtime diagnostics for /manhunt doctor. */
public final class Doctor {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final ManhuntPlugin plugin;

    public Doctor(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void report(CommandSender sender) {
        for (Component line : lines()) {
            send(sender, line);
        }
    }

    public void dump(CommandSender sender) {
        File file = new File(plugin.getDataFolder(), "doctor-" + LocalDateTime.now().format(STAMP) + ".txt");
        try {
            Files.createDirectories(file.toPath().getParent());
            StringBuilder builder = new StringBuilder();
            for (Component line : lines()) {
                builder.append(PlainTextComponentSerializer.plainText().serialize(line))
                        .append(System.lineSeparator());
            }
            Files.writeString(file.toPath(), builder.toString(), StandardCharsets.UTF_8);
            plugin.messages().send(sender, "doctor.dumped", Placeholder.unparsed("file", file.getName()));
        } catch (IOException ex) {
            plugin.messages().send(sender, "doctor.dump-failed",
                    Placeholder.unparsed("file", file.getName()),
                    Placeholder.unparsed("error", String.valueOf(ex.getMessage())));
        }
    }

    public List<Component> lines() {
        List<Component> lines = new ArrayList<>();
        lines.add(msg("doctor.header"));
        lines.add(msg("doctor.separator"));
        lines.add(version("doctor.plugin", plugin.getPluginMeta().getVersion()));
        lines.add(version("doctor.server", plugin.getServer().getName() + " "
                + plugin.getServer().getMinecraftVersion() + " (" + plugin.getServer().getVersion() + ")"));
        lines.add(version("doctor.java", System.getProperty("java.version")
                + " (" + System.getProperty("java.vendor") + ")"));
        lines.add(msg("doctor.separator"));
        lines.add(hook("doctor.luckperms", luckPermsStatus()));
        lines.add(hook("doctor.placeholderapi", placeholderApiStatus()));
        lines.add(hook("doctor.spintowin", spinToWinStatus()));
        List<ConfigValidator.Issue> issues = ConfigValidator.validate(plugin, plugin.getConfig());
        lines.add(configLine(issues));
        for (ConfigValidator.Issue issue : issues) {
            lines.add(msg("doctor.issue",
                    Placeholder.unparsed("path", issue.path()),
                    Placeholder.unparsed("message", issue.message())));
        }
        lines.add(msg("doctor.counts",
                Placeholder.unparsed("tasks", String.valueOf(activeTasks())),
                Placeholder.unparsed("menus", String.valueOf(plugin.menus().openCount())),
                Placeholder.unparsed("zones", String.valueOf(plugin.game().session().activeZones().size()))));
        if (plugin.huntExtension() != null) {
            for (Map.Entry<String, String> entry : plugin.huntExtension().diagnostics().entrySet()) {
                lines.add(msg("doctor.extension",
                        Placeholder.unparsed("label", entry.getKey()),
                        Placeholder.unparsed("value", entry.getValue())));
            }
        }
        return lines;
    }

    public void verify(CommandSender sender) {
        List<String[]> failures = new ArrayList<>();
        checkRule(sender, "compass", compassFailure(), failures);
        checkRule(sender, "leftovers", leftoversFailure(), failures);
        checkRule(sender, "perks", perksFailure(), failures);
        if (failures.isEmpty()) {
            plugin.messages().send(sender, "doctor.verify.summary-pass");
        }
        plugin.console().info("verify: " + (failures.isEmpty()
                ? "PASS"
                : "FAIL " + failures.stream()
                        .map(failure -> failure[0] + "=" + failure[1])
                        .reduce((a, b) -> a + "; " + b)
                        .orElse("")));
    }

    public void compass(CommandSender sender, Player hunter) {
        Participant target = plugin.compass().resolveTarget(hunter);
        if (target == null) {
            plugin.messages().send(sender, "compass.no-target");
            return;
        }
        boolean live = target.world().equals(hunter.getWorld());
        Location lastKnown = plugin.compass().lastKnownLocation(target.uuid(), hunter.getWorld());
        Location aim = live ? target.location() : lastKnown;
        String mode = live ? "live" : (lastKnown == null ? "none" : "last-known");
        String world = aim == null ? hunter.getWorld().getName() : aim.getWorld().getName();
        String distance = live
                ? String.valueOf(Math.round(Math.sqrt(target.location().distanceSquared(hunter.getLocation()))))
                : "?";
        plugin.messages().send(sender, "doctor.compass.info",
                Placeholder.unparsed("hunter", hunter.getName()),
                Placeholder.unparsed("target", target.displayName()),
                Placeholder.unparsed("mode", mode),
                Placeholder.unparsed("world", world),
                Placeholder.unparsed("distance", distance));
    }

    private void checkRule(CommandSender sender, String ruleId, String failure, List<String[]> failures) {
        String rule = plugin.messages().string("doctor.verify.rule." + ruleId);
        if (failure == null) {
            plugin.messages().send(sender, "doctor.verify.pass", Placeholder.unparsed("rule", rule));
        } else {
            failures.add(new String[]{rule, failure});
            plugin.messages().send(sender, "doctor.verify.fail",
                    Placeholder.unparsed("rule", rule), Placeholder.unparsed("details", failure));
        }
    }

    private String compassFailure() {
        HuntSession session = plugin.game().session();
        List<String> failures = new ArrayList<>();
        if (plugin.game().isHuntActive()) {
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                if (session.isHunter(player.getUniqueId())) {
                    int count = plugin.compass().trackerCount(player);
                    if (count != 1) {
                        failures.add(player.getName() + "=" + count);
                    }
                }
            }
        } else {
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                int count = plugin.compass().trackerCount(player);
                if (count != 0) {
                    failures.add(player.getName() + "=" + count);
                }
            }
        }
        return failures.isEmpty() ? null : String.join(", ", failures);
    }

    private String leftoversFailure() {
        if (plugin.game().state() != GameState.IDLE) {
            return null;
        }
        List<String> failures = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            int balls = countBalls(player);
            if (balls > 0) {
                failures.add(player.getName() + " balls=" + balls);
            }
            Set<PotionEffectType> effects = plugin.perks().appliedEffects(player.getUniqueId());
            if (!effects.isEmpty()) {
                failures.add(player.getName() + " effects=" + effects);
            }
        }
        if (!plugin.game().session().activeZones().isEmpty()) {
            failures.add("zones=" + plugin.game().session().activeZones().size());
        }
        return failures.isEmpty() ? null : String.join(", ", failures);
    }

    private String perksFailure() {
        if (!plugin.game().isHuntActive()) {
            return null;
        }
        List<String> failures = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (plugin.game().session().roleOf(player.getUniqueId()) == null) {
                continue;
            }
            List<Perk> assigned = plugin.perks().perksOf(player.getUniqueId());
            Set<PotionEffectType> applied = plugin.perks().appliedEffects(player.getUniqueId());
            for (Perk perk : assigned) {
                if (!applied.contains(perk.type())) {
                    failures.add(player.getName() + " missing " + effectName(perk.type()));
                }
            }
        }
        return failures.isEmpty() ? null : String.join(", ", failures);
    }

    private int countBalls(Player player) {
        int count = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (plugin.abilityItems().isAbility(stack)) {
                count++;
            }
        }
        return count;
    }

    private int activeTasks() {
        int tasks = plugin.game().activeTaskCount()
                + plugin.compass().activeTaskCount()
                + plugin.hud().activeTaskCount()
                + plugin.menus().activeTaskCount()
                + plugin.dangerZones().activeTaskCount()
                + plugin.startSequence().activeTaskCount()
                + plugin.flight().activeTaskCount();
        if (plugin.huntExtension() != null) {
            tasks += plugin.huntExtension().activeTaskCount();
        }
        return tasks;
    }

    private Component version(String labelKey, String value) {
        return msg("doctor.version",
                Placeholder.unparsed("label", plugin.messages().string(labelKey)),
                Placeholder.unparsed("value", value));
    }

    private Component hook(String labelKey, String statusKey) {
        return msg("doctor.hook",
                Placeholder.unparsed("hook", plugin.messages().string(labelKey)),
                Placeholder.component("status", plugin.messages().raw(statusKey)));
    }

    private String luckPermsStatus() {
        LuckPermsHook hook = plugin.luckPermsHook();
        if (hook == null) {
            return "doctor.status.not-installed";
        }
        return hook.isRegistered() ? "doctor.status.hooked" : "doctor.status.failed";
    }

    private String placeholderApiStatus() {
        PlaceholderApiHook hook = plugin.placeholderApiHook();
        if (hook == null) {
            return "doctor.status.not-installed";
        }
        return hook.isHooked() ? "doctor.status.hooked" : "doctor.status.failed";
    }

    private String spinToWinStatus() {
        SpinIntegration hook = plugin.spinIntegration();
        if (hook == null) {
            return "doctor.status.not-installed";
        }
        return hook.isHooked() ? "doctor.status.hooked" : "doctor.status.failed";
    }

    private Component configLine(List<ConfigValidator.Issue> issues) {
        Component status = issues.isEmpty()
                ? plugin.messages().raw("doctor.config-valid")
                : plugin.messages().raw("doctor.config-issues",
                        Placeholder.unparsed("count", String.valueOf(issues.size())));
        return msg("doctor.config", Placeholder.component("status", status));
    }

    private void send(CommandSender sender, Component line) {
        if (sender instanceof Player) {
            sender.sendMessage(line);
        } else {
            sender.sendMessage(PlainTextComponentSerializer.plainText().serialize(line));
        }
    }

    private Component msg(String key, TagResolver... resolvers) {
        return plugin.messages().raw(key, resolvers);
    }

    private static String effectName(PotionEffectType type) {
        return type.getKey().getKey().replace('_', ' ');
    }
}
