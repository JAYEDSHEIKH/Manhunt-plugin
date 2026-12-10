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

/** Renders /manhunt help from {@link CommandRegistry}. */
public final class HelpCommand {

    private static final int PAGE_SIZE = 8;

    private final ManhuntPlugin plugin;

    public HelpCommand(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public int show(CommandSender sender, int requestedPage) {
        List<CommandRegistry.Entry> visible = CommandRegistry.ENTRIES.stream()
                .filter(entry -> entry.visibleTo(sender))
                .toList();
        int pages = Math.max(1, (visible.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.min(Math.max(1, requestedPage), pages);

        send(sender, plugin.messages().raw("help.header",
                placeholder("page", String.valueOf(page)),
                placeholder("pages", String.valueOf(pages))));
        int start = (page - 1) * PAGE_SIZE;
        for (int i = start; i < Math.min(visible.size(), start + PAGE_SIZE); i++) {
            CommandRegistry.Entry entry = visible.get(i);
            String usage = plugin.messages().string("help.entries." + entry.id() + ".usage", entry.id());
            String description = plugin.messages().string("help.entries." + entry.id() + ".description", "");
            String key = entry.permission().isEmpty() ? "help.entry-open" : "help.entry";
            send(sender, plugin.messages().raw(key,
                    placeholder("command", "/manhunt " + usage),
                    placeholder("description", description),
                    placeholder("permission", entry.permission())));
        }
        if (page > 1) {
            send(sender, plugin.messages().raw("help.prev", placeholder("page", String.valueOf(page - 1))));
        }
        if (page < pages) {
            send(sender, plugin.messages().raw("help.next", placeholder("page", String.valueOf(page + 1))));
        }
        sendLinks(sender);
        send(sender, plugin.messages().raw("help.footer"));
        if (visible.size() < CommandRegistry.ENTRIES.size()) {
            send(sender, plugin.messages().raw("help.filtered"));
        }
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
