package io.github.manhunt.command;

import io.github.manhunt.ManhuntPlugin;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Renders the grouped /manhunt help from {@link CommandRegistry}. */
public final class HelpCommand {

    private final ManhuntPlugin plugin;

    public HelpCommand(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public int show(CommandSender sender) {
        send(sender, plugin.messages().raw("help.header"));
        for (String group : CommandRegistry.GROUPS) {
            List<CommandRegistry.Entry> visible = CommandRegistry.ENTRIES.stream()
                    .filter(entry -> entry.group().equals(group))
                    .filter(entry -> entry.visibleTo(sender))
                    .toList();
            if (visible.isEmpty()) {
                continue;
            }
            send(sender, plugin.messages().raw("help.group",
                    placeholder("label", plugin.messages().string("help.groups." + group))));
            for (CommandRegistry.Entry entry : visible) {
                String usage = plugin.messages().string("help.entries." + entry.id() + ".usage", entry.id());
                String description = plugin.messages().string("help.entries." + entry.id() + ".description", "");
                String key = entry.permission().isEmpty() ? "help.entry-open" : "help.entry";
                send(sender, plugin.messages().raw(key,
                        placeholder("command", "/manhunt " + usage),
                        placeholder("description", description),
                        placeholder("permission", entry.permission())));
            }
        }
        sendLinks(sender);
        send(sender, plugin.messages().raw("help.footer"));
        return 1;
    }

    private void sendLinks(CommandSender sender) {
        List<Component> links = new ArrayList<>();
        String docs = plugin.config().docsLink();
        if (docs != null && !docs.isBlank()) {
            links.add(plugin.messages().raw("help.docs", placeholder("url", docs)));
        }
        String support = plugin.config().supportLink();
        if (support != null && !support.isBlank()) {
            links.add(plugin.messages().raw("help.support", placeholder("url", support)));
        }
        if (links.isEmpty()) {
            return;
        }
        Component line = Component.empty();
        for (int i = 0; i < links.size(); i++) {
            if (i > 0) {
                line = line.append(plugin.messages().raw("help.separator"));
            }
            line = line.append(links.get(i));
        }
        send(sender, line);
    }

    private void send(CommandSender sender, Component component) {
        if (sender instanceof Player) {
            sender.sendMessage(component);
        } else {
            sender.sendMessage(PlainTextComponentSerializer.plainText().serialize(component));
        }
    }

    private static TagResolver placeholder(String name, String value) {
        return Placeholder.unparsed(name, value);
    }
}
