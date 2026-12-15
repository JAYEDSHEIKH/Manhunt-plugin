package io.github.manhunt.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.Role;
import io.github.manhunt.debug.DebugCommands;
import io.github.manhunt.hook.SpinIntegration;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Registry;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/** The /manhunt Brigadier tree. */
public final class ManhuntCommand {

    private final ManhuntPlugin plugin;
    private final DebugCommands debug;

    public ManhuntCommand(ManhuntPlugin plugin, DebugCommands debug) {
        this.plugin = plugin;
        this.debug = debug;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("manhunt")
                .executes(this::openMenu);
        root.then(Commands.literal("menu")
                .then(Commands.literal("open").executes(this::openMenu)));
        root.then(node(roleNode("hunter", Role.HUNTER), "manhunt.admin.roles"));
        root.then(node(roleNode("runner", Role.RUNNER), "manhunt.admin.roles"));
        root.then(node(Commands.literal("list").executes(this::listRoles), "manhunt.admin.roles"));
        root.then(node(Commands.literal("start").executes(ctx -> {
            boolean started = plugin.adminActions().start(ctx.getSource().getSender());
            feedback(ctx.getSource().getSender(), started);
            return started ? 1 : 0;
        }), "manhunt.admin.hunt"));
        root.then(node(Commands.literal("stop").executes(ctx -> {
            boolean stopped = plugin.adminActions().stop(ctx.getSource().getSender());
            feedback(ctx.getSource().getSender(), stopped);
            return stopped ? 1 : 0;
        }), "manhunt.admin.hunt"));
        root.then(node(effectNode(), "manhunt.admin.effects"));
        root.then(Commands.literal("compass")
                .requires(src -> src.getSender() instanceof Player)
                .executes(this::compass));
        root.then(Commands.literal("status")
                .requires(src -> src.getSender().hasPermission("manhunt.status"))
                .executes(this::status));
        root.then(node(Commands.literal("reload").executes(ctx -> {
            plugin.adminActions().reload(ctx.getSource().getSender());
            plugin.messages().send(ctx.getSource().getSender(), "general.reloaded");
            feedback(ctx.getSource().getSender(), true);
            return 1;
        }), "manhunt.admin.settings"));
        root.then(Commands.literal("help")
                .executes(ctx -> help(ctx, 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1, 999))
                        .executes(ctx -> help(ctx, IntegerArgumentType.getInteger(ctx, "page")))));
        root.then(node(Commands.literal("doctor")
                .executes(this::doctor)
                .then(Commands.literal("dump").executes(this::doctorDump)), "manhunt.admin.doctor"));
        root.then(node(Commands.literal("spin")
                .executes(ctx -> spin(ctx, null))
                .then(Commands.argument("ui", StringArgumentType.word())
                        .suggests(this::suggestUi)
                        .executes(ctx -> spin(ctx, StringArgumentType.getString(ctx, "ui")))), "manhunt.spin"));
        if (debug != null) {
            try {
                debug.attach(root); // TODO(remove-debug)
            } catch (RuntimeException ex) {
                // TODO(remove-debug)
                plugin.console().error("Debug command registration failed: " + ex);
            }
        }
        return root.build();
    }

    private int openMenu(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getSender() instanceof Player player)) {
            plugin.messages().send(ctx.getSource().getSender(), "general.player-only");
            plugin.feedback().deny(ctx.getSource().getSender());
            return 0;
        }
        if (player.hasPermission("manhunt.admin.gui")) {
            plugin.menus().open(player, plugin.menuFactory().main(player));
        } else {
            plugin.menus().open(player, plugin.menuFactory().statusView());
        }
        plugin.feedback().success(player);
        return 1;
    }

    private int help(CommandContext<CommandSourceStack> ctx, int page) {
        int result = new HelpCommand(plugin).show(ctx.getSource().getSender(), page);
        feedback(ctx.getSource().getSender(), result > 0);
        return result;
    }

    private int doctor(CommandContext<CommandSourceStack> ctx) {
        new io.github.manhunt.admin.Doctor(plugin).report(ctx.getSource().getSender());
        plugin.feedback().success(ctx.getSource().getSender());
        return 1;
    }

    private int doctorDump(CommandContext<CommandSourceStack> ctx) {
        new io.github.manhunt.admin.Doctor(plugin).dump(ctx.getSource().getSender());
        plugin.feedback().success(ctx.getSource().getSender());
        return 1;
    }

    private int spin(CommandContext<CommandSourceStack> ctx, String ui) {
        CommandSender sender = ctx.getSource().getSender();
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "general.player-only");
            plugin.feedback().deny(sender);
            return 0;
        }
        SpinIntegration hook = plugin.spinIntegration();
        if (hook == null || !hook.isHooked()) {
            plugin.messages().send(player, "spin.not-installed");
            plugin.feedback().deny(player);
            return 0;
        }
        hook.openSpin(player, ui);
        plugin.feedback().success(player);
        return 1;
    }

    private java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestUi(
            CommandContext<CommandSourceStack> ctx,
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        SpinIntegration hook = plugin.spinIntegration();
        if (hook != null) {
            for (String name : hook.uiNames()) {
                builder.suggest(name);
            }
        }
        return builder.buildFuture();
    }

    private void feedback(CommandSender sender, boolean success) {
        if (success) {
            plugin.feedback().success(sender);
        } else {
            plugin.feedback().deny(sender);
        }
    }

    private static LiteralArgumentBuilder<CommandSourceStack> node(
            LiteralArgumentBuilder<CommandSourceStack> builder, String permission) {
        return builder.requires(src -> src.getSender().hasPermission(permission));
    }

    private LiteralArgumentBuilder<CommandSourceStack> roleNode(String name, Role role) {
        return Commands.literal(name)
                .then(Commands.literal("add")
                        .then(Commands.argument("players", ArgumentTypes.players())
                                .executes(ctx -> addPlayers(ctx, role))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("players", ArgumentTypes.players())
                                .executes(ctx -> removePlayers(ctx, role))));
    }

    private int addPlayers(CommandContext<CommandSourceStack> ctx, Role role) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, "players");
        plugin.game().addToRole(players, role, ctx.getSource().getSender());
        plugin.feedback().success(ctx.getSource().getSender());
        return players.size();
    }

    private int removePlayers(CommandContext<CommandSourceStack> ctx, Role role) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, "players");
        plugin.game().removeFromRole(players, role, ctx.getSource().getSender());
        plugin.feedback().success(ctx.getSource().getSender());
        return players.size();
    }

    private LiteralArgumentBuilder<CommandSourceStack> effectNode() {
        return Commands.literal("effect")
                .then(Commands.literal("give")
                        .then(Commands.argument("players", ArgumentTypes.players())
                                .then(Commands.argument("effect", ArgumentTypes.resource(RegistryKey.MOB_EFFECT))
                                        .executes(ctx -> giveEffect(ctx, 0))
                                        .then(Commands.argument("amplifier", IntegerArgumentType.integer(0, 255))
                                                .executes(ctx -> giveEffect(ctx,
                                                        IntegerArgumentType.getInteger(ctx, "amplifier")))))))
                .then(Commands.literal("clear")
                        .then(Commands.argument("players", ArgumentTypes.players())
                                .executes(ctx -> clearEffect(ctx, null))
                                .then(Commands.argument("effect", ArgumentTypes.resource(RegistryKey.MOB_EFFECT))
                                        .executes(ctx -> {
                                            PotionEffectType type = effectType(ctx);
                                            return type == null ? 0 : clearEffect(ctx, type);
                                        }))))
                .then(Commands.literal("list")
                        .executes(ctx -> listPerks(ctx, null))
                        .then(Commands.argument("player", ArgumentTypes.player())
                                .executes(ctx -> {
                                    Player player = resolveSingle(ctx, "player");
                                    return player == null ? 0 : listPerks(ctx, player);
                                })));
    }

    @SuppressWarnings("unchecked")
    private PotionEffectType effectType(CommandContext<CommandSourceStack> ctx) {
        TypedKey<PotionEffectType> key = (TypedKey<PotionEffectType>) ctx.getArgument("effect", TypedKey.class);
        PotionEffectType type = Registry.MOB_EFFECT.get(key);
        if (type == null) {
            plugin.messages().send(ctx.getSource().getSender(), "debug.unknown-ability",
                    Placeholder.unparsed("ability", String.valueOf(key)));
        }
        return type;
    }

    private int giveEffect(CommandContext<CommandSourceStack> ctx, int amplifier) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, "players");
        PotionEffectType type = effectType(ctx);
        if (type == null) {
            return 0;
        }
        for (Player player : players) {
            plugin.perks().give(player, type, amplifier);
        }
        plugin.console().event("Perk given: " + type.getKey() + " amplifier " + amplifier
                + " -> " + players.size() + " player(s)");
        plugin.feedback().success(ctx.getSource().getSender());
        return players.size();
    }

    private int clearEffect(CommandContext<CommandSourceStack> ctx, PotionEffectType type) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, "players");
        for (Player player : players) {
            plugin.perks().clear(player, type);
        }
        plugin.console().event("Perk cleared: " + (type == null ? "all" : type.getKey())
                + " -> " + players.size() + " player(s)");
        plugin.feedback().success(ctx.getSource().getSender());
        return players.size();
    }

    private int listPerks(CommandContext<CommandSourceStack> ctx, Player player) {
        if (player == null) {
            if (!(ctx.getSource().getSender() instanceof Player sender)) {
                plugin.messages().send(ctx.getSource().getSender(), "general.player-only");
                return 0;
            }
            player = sender;
        }
        plugin.perks().list(player);
        plugin.feedback().success(ctx.getSource().getSender());
        return 1;
    }

    private int compass(CommandContext<CommandSourceStack> ctx) {
        Player player = (Player) ctx.getSource().getSender();
        if (!plugin.game().session().isHunter(player.getUniqueId())) {
            plugin.messages().send(player, "compass.only-hunters");
            plugin.feedback().deny(player);
            return 0;
        }
        if (plugin.game().state() == GameState.IDLE) {
            plugin.messages().send(player, "hunt.not-running");
            plugin.feedback().deny(player);
            return 0;
        }
        plugin.compass().giveCompass(player);
        plugin.messages().send(player, "compass.given");
        plugin.console().event("Compass requested by " + player.getName());
        plugin.feedback().success(player);
        return 1;
    }

    private int status(CommandContext<CommandSourceStack> ctx) {
        var session = plugin.game().session();
        long duration = session.startedAtMillis() == 0 ? 0
                : System.currentTimeMillis() - session.startedAtMillis();
        plugin.messages().send(ctx.getSource().getSender(), "status.line",
                Placeholder.unparsed("state", plugin.game().state().name()),
                Placeholder.unparsed("duration", io.github.manhunt.ui.HudManager.formatDuration(duration)),
                Placeholder.unparsed("diamonds", String.valueOf(session.diamondsMined())),
                Placeholder.unparsed("hunters", String.valueOf(plugin.game().countRole(Role.HUNTER))),
                Placeholder.unparsed("runners", String.valueOf(plugin.game().countRole(Role.RUNNER))));
        // TODO(remove-debug)
        plugin.messages().send(ctx.getSource().getSender(), "status.debug",
                Placeholder.unparsed("enabled", String.valueOf(plugin.config().debugCommandsEnabled())),
                Placeholder.unparsed("permission", String.valueOf(ctx.getSource().getSender().hasPermission("manhunt.debug"))));
        plugin.feedback().success(ctx.getSource().getSender());
        return 1;
    }

    private int listRoles(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        var roles = plugin.game().session().roles();
        List<String> hunters = new ArrayList<>();
        List<String> runners = new ArrayList<>();
        roles.forEach((id, role) -> {
            Player online = plugin.getServer().getPlayer(id);
            String name = online != null ? online.getName() : id.toString().substring(0, 8);
            (role == Role.HUNTER ? hunters : runners).add(name);
        });
        plugin.messages().send(sender, "roles.list-header");
        plugin.messages().send(sender, "roles.list-hunters",
                Placeholder.unparsed("players", hunters.isEmpty() ? "none" : String.join(", ", hunters)));
        plugin.messages().send(sender, "roles.list-runners",
                Placeholder.unparsed("players", runners.isEmpty() ? "none" : String.join(", ", runners)));
        return 1;
    }

    private List<Player> resolvePlayers(CommandContext<CommandSourceStack> ctx, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return ctx.getArgument(name, PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
    }

    private Player resolveSingle(CommandContext<CommandSourceStack> ctx, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, name);
        if (players.isEmpty()) {
            plugin.messages().send(ctx.getSource().getSender(), "debug.no-player");
            return null;
        }
        return players.get(0);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(LiteralArgumentBuilder<CommandSourceStack> node) {
        return node.requires(src -> src.getSender().hasPermission("manhunt.admin"));
    }
}
