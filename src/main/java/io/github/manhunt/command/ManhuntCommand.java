package io.github.manhunt.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.Role;
import io.github.manhunt.hook.SpinIntegration;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/** The /manhunt Brigadier tree. */
public final class ManhuntCommand {

    private static final List<String> GIVE_ITEMS = List.of("danger_zone", "flight", "compass", "kit");

    private final ManhuntPlugin plugin;

    public ManhuntCommand(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("manhunt")
                .executes(this::openMenu);
        root.then(Commands.literal("menu").executes(this::openMenu));
        root.then(node(roleNode("hunter", Role.HUNTER), "manhunt.admin.roles"));
        root.then(node(roleNode("runner", Role.RUNNER), "manhunt.admin.roles"));
        root.then(node(Commands.literal("list").executes(this::listRoles), "manhunt.admin.roles"));
        root.then(node(startNode(), "manhunt.admin.hunt"));
        root.then(node(Commands.literal("stop").executes(this::stop), "manhunt.admin.hunt"));
        root.then(node(winNode(), "manhunt.admin.hunt"));
        root.then(node(Commands.literal("reset").executes(this::reset), "manhunt.admin.hunt"));
        root.then(node(giveNode(), "manhunt.admin.items"));
        root.then(node(zoneNode(), "manhunt.admin.items"));
        root.then(statusNode());
        root.then(node(effectNode(), "manhunt.admin.effects"));
        root.then(Commands.literal("compass")
                .requires(src -> src.getSender() instanceof Player)
                .executes(this::compass));
        root.then(node(Commands.literal("reload").executes(this::reload), "manhunt.admin.settings"));
        root.then(node(doctorNode(), "manhunt.admin.doctor"));
        root.then(statsNode());
        root.then(node(Commands.literal("spin")
                .executes(ctx -> spin(ctx, null))
                .then(Commands.argument("ui", StringArgumentType.word())
                        .suggests(this::suggestUi)
                        .executes(ctx -> spin(ctx, StringArgumentType.getString(ctx, "ui")))), "manhunt.spin"));
        root.then(Commands.literal("help").executes(this::help));
        if (plugin.huntExtension() != null) {
            plugin.huntExtension().attachCommands(root);
        }
        return root.build();
    }

    // ------------------------------------------------------------------ nodes

    private LiteralArgumentBuilder<CommandSourceStack> startNode() {
        return Commands.literal("start")
                .executes(ctx -> start(ctx, false))
                .then(Commands.literal("force").executes(ctx -> start(ctx, true)));
    }

    private LiteralArgumentBuilder<CommandSourceStack> winNode() {
        return Commands.literal("win")
                .then(Commands.literal("runners")
                        .executes(ctx -> win(ctx, GameManager.Winner.RUNNERS)))
                .then(Commands.literal("hunters")
                        .executes(ctx -> win(ctx, GameManager.Winner.HUNTERS)));
    }

    private LiteralArgumentBuilder<CommandSourceStack> giveNode() {
        return Commands.literal("give")
                .then(Commands.argument("item", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            GIVE_ITEMS.forEach(builder::suggest);
                            return builder.buildFuture();
                        })
                        .then(Commands.argument("players", ArgumentTypes.players())
                                .executes(ctx -> give(ctx, 1))
                                .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                                        .executes(ctx -> give(ctx,
                                                IntegerArgumentType.getInteger(ctx, "tier"))))));
    }

    private LiteralArgumentBuilder<CommandSourceStack> zoneNode() {
        return Commands.literal("zone")
                .then(Commands.literal("place")
                        .executes(ctx -> placeZone(ctx, 1, senderLocation(ctx)))
                        .then(Commands.literal("here")
                                .executes(ctx -> placeZone(ctx, 1, senderLocation(ctx))))
                        .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                                .executes(ctx -> placeZone(ctx,
                                        IntegerArgumentType.getInteger(ctx, "tier"), senderLocation(ctx)))
                                .then(Commands.literal("here")
                                        .executes(ctx -> placeZone(ctx,
                                                IntegerArgumentType.getInteger(ctx, "tier"),
                                                senderLocation(ctx))))
                                .then(Commands.argument("x", IntegerArgumentType.integer())
                                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                                        .executes(ctx -> placeZone(ctx,
                                                                IntegerArgumentType.getInteger(ctx, "tier"),
                                                                new Location(senderWorld(ctx),
                                                                        IntegerArgumentType.getInteger(ctx, "x"),
                                                                        IntegerArgumentType.getInteger(ctx, "y"),
                                                                        IntegerArgumentType.getInteger(ctx, "z")))))))))
                .then(Commands.literal("clear").executes(this::clearZones));
    }

    private LiteralArgumentBuilder<CommandSourceStack> statusNode() {
        return Commands.literal("status")
                .requires(src -> src.getSender().hasPermission("manhunt.status"))
                .executes(ctx -> status(ctx, false))
                .then(Commands.literal("full")
                        .requires(src -> src.getSender().hasPermission("manhunt.admin.hunt"))
                        .executes(ctx -> status(ctx, true)));
    }

    private LiteralArgumentBuilder<CommandSourceStack> doctorNode() {
        return Commands.literal("doctor")
                .executes(this::doctor)
                .then(Commands.literal("dump").executes(this::doctorDump))
                .then(Commands.literal("verify").executes(this::doctorVerify))
                .then(Commands.literal("compass")
                        .then(Commands.argument("hunter", ArgumentTypes.player())
                                .executes(this::doctorCompass)));
    }

    private LiteralArgumentBuilder<CommandSourceStack> statsNode() {
        return Commands.literal("stats")
                .requires(src -> src.getSender().hasPermission("manhunt.status"))
                .executes(ctx -> stats(ctx, null))
                .then(Commands.argument("player", ArgumentTypes.player())
                        .executes(ctx -> {
                            Player player = resolveSingle(ctx, "player");
                            return player == null ? 0 : stats(ctx, player);
                        }))
                .then(Commands.literal("reset")
                        .requires(src -> src.getSender().hasPermission("manhunt.admin.settings"))
                        .executes(this::statsReset));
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

    // ------------------------------------------------------------------ hunt

    private int start(CommandContext<CommandSourceStack> ctx, boolean force) {
        CommandSender sender = ctx.getSource().getSender();
        boolean started = force
                ? plugin.adminActions().startForced(sender)
                : plugin.adminActions().start(sender);
        if (started && force) {
            plugin.messages().send(sender, "command.forced");
        }
        feedback(sender, started);
        return started ? 1 : 0;
    }

    private int stop(CommandContext<CommandSourceStack> ctx) {
        boolean stopped = plugin.adminActions().stop(ctx.getSource().getSender());
        feedback(ctx.getSource().getSender(), stopped);
        return stopped ? 1 : 0;
    }

    private int win(CommandContext<CommandSourceStack> ctx, GameManager.Winner winner) {
        CommandSender sender = ctx.getSource().getSender();
        boolean ended = plugin.adminActions().win(sender, winner);
        if (!ended) {
            plugin.messages().send(sender, "hunt.not-running");
        } else {
            plugin.messages().send(sender, "command.won",
                    Placeholder.unparsed("winner", winner.name()));
        }
        feedback(sender, ended);
        return ended ? 1 : 0;
    }

    private int reset(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        plugin.adminActions().reset(sender);
        plugin.messages().send(sender, "command.reset");
        plugin.feedback().success(sender);
        return 1;
    }

    private int status(CommandContext<CommandSourceStack> ctx, boolean full) {
        var session = plugin.game().session();
        long duration = session.startedAtMillis() == 0 ? 0
                : System.currentTimeMillis() - session.startedAtMillis();
        CommandSender sender = ctx.getSource().getSender();
        plugin.messages().send(sender, "status.line",
                Placeholder.unparsed("state", plugin.game().state().name()),
                Placeholder.unparsed("duration", io.github.manhunt.ui.HudManager.formatDuration(duration)),
                Placeholder.unparsed("diamonds", String.valueOf(session.diamondsMined())),
                Placeholder.unparsed("hunters", String.valueOf(plugin.game().countRole(Role.HUNTER))),
                Placeholder.unparsed("runners", String.valueOf(plugin.game().countRole(Role.RUNNER))));
        if (full) {
            plugin.messages().send(sender, "status.full",
                    Placeholder.unparsed("next", String.valueOf(session.nextDiamondMilestone())),
                    Placeholder.unparsed("alive", String.valueOf(plugin.game().countRunnersAlive())),
                    Placeholder.unparsed("zones", String.valueOf(session.activeZones().size())),
                    Placeholder.unparsed("flight", String.valueOf(session.flightAwarded())));
        }
        plugin.feedback().success(sender);
        return 1;
    }

    // ------------------------------------------------------------------ items

    private int give(CommandContext<CommandSourceStack> ctx, int tier) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        String item = StringArgumentType.getString(ctx, "item").toLowerCase(Locale.ROOT);
        List<Player> players = resolvePlayers(ctx, "players");
        if (players.isEmpty()) {
            plugin.messages().send(sender, "general.no-player");
            plugin.feedback().deny(sender);
            return 0;
        }
        if (!plugin.adminActions().give(sender, item, players, tier)) {
            plugin.messages().send(sender, "command.unknown-item",
                    Placeholder.unparsed("item", item));
            plugin.feedback().deny(sender);
            return 0;
        }
        plugin.messages().send(sender, "command.given",
                Placeholder.unparsed("item", item),
                Placeholder.unparsed("count", String.valueOf(players.size())));
        plugin.feedback().success(sender);
        return players.size();
    }

    private int placeZone(CommandContext<CommandSourceStack> ctx, int tier, Location location) {
        CommandSender sender = ctx.getSource().getSender();
        if (location == null) {
            plugin.messages().send(sender, "general.player-only");
            plugin.feedback().deny(sender);
            return 0;
        }
        if (plugin.game().state() != GameState.RUNNING) {
            plugin.messages().send(sender, "ability.not-running");
            plugin.feedback().deny(sender);
            return 0;
        }
        if (!plugin.adminActions().placeZone(sender, location, tier)) {
            plugin.messages().send(sender, "command.zone-max");
            plugin.feedback().deny(sender);
            return 0;
        }
        plugin.messages().send(sender, "command.zone-placed",
                Placeholder.unparsed("tier", String.valueOf(
                        Math.max(1, Math.min(plugin.config().maxTier(), tier)))),
                Placeholder.unparsed("location", location.getBlockX() + ", " + location.getBlockY()
                        + ", " + location.getBlockZ() + " (" + location.getWorld().getName() + ")"));
        plugin.feedback().success(sender);
        return 1;
    }

    private int clearZones(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        plugin.adminActions().clearZones(sender);
        plugin.messages().send(sender, "command.zone-cleared");
        plugin.feedback().success(sender);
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

    // ------------------------------------------------------------------ effects

    @SuppressWarnings("unchecked")
    private PotionEffectType effectType(CommandContext<CommandSourceStack> ctx) {
        TypedKey<PotionEffectType> key = (TypedKey<PotionEffectType>) ctx.getArgument("effect", TypedKey.class);
        PotionEffectType type = Registry.MOB_EFFECT.get(key);
        if (type == null) {
            plugin.messages().send(ctx.getSource().getSender(), "general.unknown-effect",
                    Placeholder.unparsed("effect", String.valueOf(key)));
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

    // ------------------------------------------------------------------ admin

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

    private int help(CommandContext<CommandSourceStack> ctx) {
        int result = new HelpCommand(plugin).show(ctx.getSource().getSender());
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

    private int doctorVerify(CommandContext<CommandSourceStack> ctx) {
        new io.github.manhunt.admin.Doctor(plugin).verify(ctx.getSource().getSender());
        plugin.feedback().success(ctx.getSource().getSender());
        return 1;
    }

    private int doctorCompass(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Player hunter = resolveSingle(ctx, "hunter");
        if (hunter == null) {
            return 0;
        }
        new io.github.manhunt.admin.Doctor(plugin).compass(ctx.getSource().getSender(), hunter);
        plugin.feedback().success(ctx.getSource().getSender());
        return 1;
    }

    private int stats(CommandContext<CommandSourceStack> ctx, Player target) {
        CommandSender sender = ctx.getSource().getSender();
        if (target == null && sender instanceof Player player) {
            target = player;
        }
        if (target == null) {
            printSnapshot(sender, plugin.stats().snapshot());
            return 1;
        }
        plugin.messages().send(sender, "stats.player-header",
                Placeholder.unparsed("player", target.getName()));
        plugin.messages().send(sender, "stats.player",
                Placeholder.unparsed("hunts", String.valueOf(plugin.stats().hunts(target.getUniqueId()))),
                Placeholder.unparsed("wins", String.valueOf(plugin.stats().wins(target.getUniqueId()))),
                Placeholder.unparsed("deaths", String.valueOf(plugin.stats().deaths(target.getUniqueId()))));
        return 1;
    }

    private void printSnapshot(CommandSender sender, java.util.Map<String, Object> snapshot) {
        plugin.messages().send(sender, "stats.header");
        if (snapshot.isEmpty()) {
            plugin.messages().send(sender, "stats.empty");
            return;
        }
        snapshot.forEach((key, value) -> plugin.messages().send(sender, "stats.entry",
                Placeholder.unparsed("key", key),
                Placeholder.unparsed("value", String.valueOf(value))));
    }

    private int statsReset(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        plugin.adminActions().statsReset(sender);
        plugin.messages().send(sender, "stats.reset");
        plugin.feedback().success(sender);
        return 1;
    }

    private int reload(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        plugin.adminActions().reload(sender);
        plugin.messages().send(sender, "general.reloaded");
        plugin.feedback().success(sender);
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

    // ------------------------------------------------------------------ roles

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

    // ------------------------------------------------------------------ helpers

    private List<Player> resolvePlayers(CommandContext<CommandSourceStack> ctx, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return ctx.getArgument(name, PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
    }

    private Player resolveSingle(CommandContext<CommandSourceStack> ctx, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, name);
        if (players.isEmpty()) {
            plugin.messages().send(ctx.getSource().getSender(), "general.no-player");
            return null;
        }
        return players.get(0);
    }

    private Location senderLocation(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getSender() instanceof Player player ? player.getLocation() : null;
    }

    private World senderWorld(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getSender() instanceof Player player
                ? player.getWorld()
                : plugin.getServer().getWorlds().get(0);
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
}
