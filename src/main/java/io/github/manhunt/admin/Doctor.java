package io.github.manhunt.admin;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.hook.LuckPermsHook;
import io.github.manhunt.hook.PlaceholderApiHook;
import io.github.manhunt.util.ConfigValidator;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;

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
                Placeholder.unparsed("zones", String.valueOf(plugin.game().session().activeZones().size())),
                Placeholder.unparsed("dummies", String.valueOf(plugin.dummies().dummies().size()))));
        lines.add(msg("doctor.debug-flag", Placeholder.component("state",
                plugin.messages().raw(plugin.config().debugCommandsEnabled()
                        ? "doctor.enabled" : "doctor.disabled")))); // TODO(remove-debug)
        return lines;
    }

    private int activeTasks() {
        return plugin.game().activeTaskCount()
                + plugin.compass().activeTaskCount()
                + plugin.hud().activeTaskCount()
                + plugin.menus().activeTaskCount()
                + plugin.dummies().activeTaskCount()
                + plugin.dangerZones().activeTaskCount()
                + plugin.startSequence().activeTaskCount()
                + plugin.flight().activeTaskCount()
                + (plugin.debugCommands() == null ? 0 : plugin.debugCommands().activeTaskCount());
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
        io.github.manhunt.hook.SpinIntegration hook = plugin.spinIntegration();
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
        if (sender instanceof org.bukkit.entity.Player) {
            sender.sendMessage(line);
        } else {
            sender.sendMessage(PlainTextComponentSerializer.plainText().serialize(line));
        }
    }

    private Component msg(String key, TagResolver... resolvers) {
        return plugin.messages().raw(key, resolvers);
    }
}
