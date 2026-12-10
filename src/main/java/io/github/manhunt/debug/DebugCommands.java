package io.github.manhunt.debug;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.ability.AbilityType;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.HuntSession;
import io.github.manhunt.core.Role;
import io.github.manhunt.perk.Perk;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

/**
 * Temporary developer test commands. Everything here is registered only when
 * debug.commands-enabled is true, and the whole package can be deleted later.
 */
public final class DebugCommands {

    private final ManhuntPlugin plugin;

    public DebugCommands(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public static DebugCommands createIfEnabled(ManhuntPlugin plugin) {
        return plugin.config().debugCommandsEnabled() ? new DebugCommands(plugin) : null;
    }

    public void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> debug = Commands.literal("debug")
                .requires(src -> src.getSender().hasPermission("manhunt.debug"));
        debug.then(giveNode());
        debug.then(Commands.literal("start").executes(this::start));
        debug.then(Commands.literal("win")
                .then(Commands.literal("runners").executes(ctx -> win(ctx, GameManager.Winner.RUNNERS)))
                .then(Commands.literal("hunters").executes(ctx -> win(ctx, GameManager.Winner.HUNTERS))));
        debug.then(Commands.literal("reset").executes(this::reset));
        debug.then(Commands.literal("state").executes(this::state));
        debug.then(diamondsNode());
        debug.then(netherNode());
        debug.then(zoneNode());
        debug.then(Commands.literal("zone-sim")
                .then(Commands.argument("runs", IntegerArgumentType.integer(1, 1_000_000))
                        .executes(this::zoneSim)));
        debug.then(Commands.literal("flight")
                .then(Commands.argument("player", ArgumentTypes.player())
                        .executes(ctx -> flight(ctx, plugin.config().flightDurationSeconds()))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 3600))
                                .executes(ctx -> flight(ctx, IntegerArgumentType.getInteger(ctx, "seconds"))))));
        debug.then(Commands.literal("compass")
                .then(Commands.literal("info")
                        .then(Commands.argument("hunter", ArgumentTypes.player()).executes(this::compassInfo)))
                .then(Commands.literal("strip")
                        .then(Commands.argument("player", ArgumentTypes.player()).executes(this::compassStrip))));
        debug.then(Commands.literal("perks")
                .then(Commands.literal("reapply")
                        .then(Commands.argument("player", ArgumentTypes.player()).executes(this::perksReapply))));
        debug.then(Commands.literal("cleanup-check").executes(this::cleanupCheck));
        debug.then(Commands.literal("fx")
                .then(Commands.literal("start")
                        .executes(this::fxStartSelf)
                        .then(Commands.argument("player", ArgumentTypes.player()).executes(this::fxStart))));
        debug.then(Commands.literal("logs")
                .then(Commands.literal("test").executes(this::logsTest))
                .then(Commands.literal("debug")
                        .then(Commands.literal("on").executes(ctx -> logsDebug(ctx, true)))
                        .then(Commands.literal("off").executes(ctx -> logsDebug(ctx, false)))));
        debug.then(Commands.literal("stats")
                .then(Commands.literal("dump").executes(this::statsDump))
                .then(Commands.literal("reset").executes(this::statsReset)));
        root.then(debug);
        plugin.console().info("Debug command subtree attached (permission: manhunt.debug).");
    }

    // ------------------------------------------------------------------ give

    private LiteralArgumentBuilder<CommandSourceStack> giveNode() {
        return Commands.literal("give")
                .then(Commands.argument("ability", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            builder.suggest("danger_zone");
                            builder.suggest("flight");
                            builder.suggest("compass");
                            return builder.buildFuture();
                        })
                        .then(Commands.argument("players", ArgumentTypes.players())
                                .executes(ctx -> give(ctx, 1))
                                .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                                        .executes(ctx -> give(ctx, IntegerArgumentType.getInteger(ctx, "tier"))))));
    }

    private int give(CommandContext<CommandSourceStack> ctx, int tier) throws CommandSyntaxException {
        String id = StringArgumentType.getString(ctx, "ability");
        List<Player> players = players(ctx, "players");
        CommandSender sender = ctx.getSource().getSender();
        if (players.isEmpty()) {
            msg(sender, "debug.no-player");
            return 0;
        }
        int clamped = Math.max(1, Math.min(plugin.config().maxTier(), tier));
        if (id.equalsIgnoreCase("compass")) {
            for (Player player : players) {
                plugin.compass().giveCompass(player);
                msg(sender, "debug.give-compass", placeholder("player", player.getName()));
            }
            return players.size();
        }
        AbilityType type = AbilityType.fromId(id);
        if (type == null) {
            msg(sender, "debug.unknown-ability", placeholder("ability", id));
            return 0;
        }
        for (Player player : players) {
            giveItem(player, plugin.abilityItems().create(type, clamped));
            msg(sender, "debug.give",
                    placeholder("ability", type.display()),
                    placeholder("tier", String.valueOf(clamped)),
                    placeholder("player", player.getName()));
            plugin.console().event("Debug give: " + type.id() + " T" + clamped + " -> " + player.getName());
        }
        return players.size();
    }

    private void giveItem(Player player, ItemStack stack) {
        var leftover = player.getInventory().addItem(stack);
        for (ItemStack remaining : leftover.values()) {
            Item item = player.getWorld().dropItemNaturally(player.getLocation(), remaining);
            item.setOwner(player.getUniqueId());
            item.setPickupDelay(0);
        }
    }

    // ------------------------------------------------------------------ flow

    private int start(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!plugin.game().debugStart(sender)) {
            return 0;
        }
        msg(sender, "debug.start");
        return 1;
    }

    private int win(CommandContext<CommandSourceStack> ctx, GameManager.Winner winner) {
        CommandSender sender = ctx.getSource().getSender();
        if (!plugin.game().endHunt(winner)) {
            msg(sender, "hunt.not-running");
            return 0;
        }
        msg(sender, "debug.win", placeholder("winner", winner.name()));
        return 1;
    }

    private int reset(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        plugin.game().shutdown();
        msg(sender, "debug.reset");
        return 1;
    }

    private int state(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        HuntSession session = plugin.game().session();
        String state = plugin.game().state().name();
        String roles = session.roles().entrySet().stream()
                .map(entry -> name(entry.getKey()) + "=" + entry.getValue())
                .collect(Collectors.joining(", "));
        String targets = session.hunterTarget().entrySet().stream()
                .map(entry -> name(entry.getKey()) + "->" + name(entry.getValue()))
                .collect(Collectors.joining(", "));
        String visited = session.huntersVisitedNether().stream().map(this::name).collect(Collectors.joining(", "));
        String returned = session.huntersReturnedFromNether().stream().map(this::name).collect(Collectors.joining(", "));
        String zones = session.activeZones().stream()
                .map(zone -> "T" + zone.tier() + "@" + zone.center().getBlockX() + ","
                        + zone.center().getBlockY() + "," + zone.center().getBlockZ())
                .collect(Collectors.joining(", "));
        String fall = session.fallImmune().stream().map(this::name).collect(Collectors.joining(", "));
        String perks = plugin.perks().debugPerks().entrySet().stream()
                .map(entry -> name(entry.getKey()) + "=" + entry.getValue().stream()
                        .map(perk -> effectName(perk.type()) + " " + (perk.amplifier() + 1))
                        .collect(Collectors.joining("/")))
                .collect(Collectors.joining(", "));

        report(sender, "debug.state.header", "Hunt state: " + state, placeholder("state", state));
        report(sender, "debug.state.roles", "Roles: " + orNone(roles), placeholder("roles", orNone(roles)));
        report(sender, "debug.state.targets", "Targets: " + orNone(targets), placeholder("targets", orNone(targets)));
        report(sender, "debug.state.diamonds", "Diamonds: " + session.diamondsMined()
                        + " | next milestone: " + session.nextDiamondMilestone(),
                placeholder("diamonds", String.valueOf(session.diamondsMined())),
                placeholder("next", String.valueOf(session.nextDiamondMilestone())));
        report(sender, "debug.state.nether", "Nether visited: " + orNone(visited)
                        + " | returned: " + orNone(returned),
                placeholder("visited", orNone(visited)), placeholder("returned", orNone(returned)));
        report(sender, "debug.state.zones", "Active zones: " + orNone(zones), placeholder("zones", orNone(zones)));
        report(sender, "debug.state.fall", "Fall immune: " + orNone(fall), placeholder("players", orNone(fall)));
        report(sender, "debug.state.perks", "Perks: " + orNone(perks), placeholder("perks", orNone(perks)));
        return 1;
    }

    // ------------------------------------------------------------------ milestones

    private LiteralArgumentBuilder<CommandSourceStack> diamondsNode() {
        return Commands.literal("diamonds")
                .then(Commands.literal("add")
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, 1_000_000))
                                .executes(ctx -> diamonds(ctx, true))))
                .then(Commands.literal("set")
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, 1_000_000))
                                .executes(ctx -> diamonds(ctx, false))));
    }

    private int diamonds(CommandContext<CommandSourceStack> ctx, boolean add) {
        int requested = IntegerArgumentType.getInteger(ctx, "n");
        int cap = Math.max(1, plugin.config().maxTier() * plugin.config().diamondsPerTier());
        int effective = Math.min(requested, cap);
        int total = add
                ? Math.min(plugin.game().session().diamondsMined() + effective, cap)
                : effective;
        plugin.milestones().debugSetDiamonds(total);
        CommandSender sender = ctx.getSource().getSender();
        if (requested > cap) {
            msg(sender, "debug.diamonds-capped", placeholder("cap", String.valueOf(cap)));
        }
        msg(sender, "debug.diamonds",
                placeholder("total", String.valueOf(plugin.game().session().diamondsMined())));
        return 1;
    }

    private LiteralArgumentBuilder<CommandSourceStack> netherNode() {
        return Commands.literal("nether")
                .then(Commands.literal("all")
                        .then(netherFlagNode("visited", null))
                        .then(netherFlagNode("returned", null)))
                .then(Commands.argument("player", ArgumentTypes.player())
                        .then(netherFlagNode("visited", "player"))
                        .then(netherFlagNode("returned", "player")));
    }

    private LiteralArgumentBuilder<CommandSourceStack> netherFlagNode(String flag, String playerArgument) {
        return Commands.literal(flag).executes(ctx -> {
            List<Player> targets = new ArrayList<>();
            if (playerArgument == null) {
                targets.addAll(plugin.game().session().onlineHunters(plugin.getServer()));
            } else {
                Player player = single(ctx, playerArgument);
                if (player == null) {
                    return 0;
                }
                targets.add(player);
            }
            CommandSender sender = ctx.getSource().getSender();
            if (targets.isEmpty()) {
                msg(sender, "debug.no-player");
                return 0;
            }
            for (Player player : targets) {
                UUID id = player.getUniqueId();
                plugin.game().session().huntersVisitedNether().add(id);
                if (flag.equals("returned")) {
                    plugin.game().session().huntersReturnedFromNether().add(id);
                }
                msg(sender, "debug.nether",
                        placeholder("player", player.getName()),
                        placeholder("flag", flag));
            }
            plugin.milestones().checkFlight();
            return targets.size();
        });
    }

    // ------------------------------------------------------------------ abilities

    private LiteralArgumentBuilder<CommandSourceStack> zoneNode() {
        return Commands.literal("zone")
                .executes(ctx -> placeZone(ctx, 1, senderLocation(ctx)))
                .then(Commands.literal("here")
                        .executes(ctx -> placeZone(ctx, 1, senderLocation(ctx))))
                .then(Commands.literal("clear").executes(ctx -> {
                    plugin.dangerZones().shutdown();
                    msg(ctx.getSource().getSender(), "debug.zone.cleared");
                    return 1;
                }))
                .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                        .executes(ctx -> placeZone(ctx, IntegerArgumentType.getInteger(ctx, "tier"),
                                senderLocation(ctx)))
                        .then(Commands.literal("here")
                                .executes(ctx -> placeZone(ctx, IntegerArgumentType.getInteger(ctx, "tier"),
                                        senderLocation(ctx))))
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(ctx -> {
                                                    Location location = new Location(
                                                            senderWorld(ctx),
                                                            IntegerArgumentType.getInteger(ctx, "x"),
                                                            IntegerArgumentType.getInteger(ctx, "y"),
                                                            IntegerArgumentType.getInteger(ctx, "z"));
                                                    return placeZone(ctx,
                                                            IntegerArgumentType.getInteger(ctx, "tier"),
                                                            location);
                                                })))));
    }

    private int placeZone(CommandContext<CommandSourceStack> ctx, int tier, Location location) {
        CommandSender sender = ctx.getSource().getSender();
        if (location == null) {
            msg(sender, "general.player-only");
            return 0;
        }
        if (plugin.game().state() != io.github.manhunt.core.GameState.RUNNING) {
            msg(sender, "ability.not-running");
            return 0;
        }
        int clamped = Math.max(1, Math.min(plugin.config().maxTier(), tier));
        if (!plugin.dangerZones().debugPlace(location, clamped)) {
            msg(sender, "debug.zone.max");
            return 0;
        }
        msg(sender, "debug.zone.placed",
                placeholder("tier", String.valueOf(clamped)),
                placeholder("location", location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ()
                        + " (" + location.getWorld().getName() + ")"));
        return 1;
    }

    private int zoneSim(CommandContext<CommandSourceStack> ctx) {
        int runs = IntegerArgumentType.getInteger(ctx, "runs");
        int[] hits = plugin.dangerZones().simulateHits(runs);
        msg(ctx.getSource().getSender(), "debug.zone-sim",
                placeholder("runs", String.valueOf(runs)),
                placeholder("runner", String.valueOf(hits[0])),
                placeholder("runner-rate", rate(hits[0], runs)),
                placeholder("hunter", String.valueOf(hits[1])),
                placeholder("hunter-rate", rate(hits[1], runs)));
        return 1;
    }

    private int flight(CommandContext<CommandSourceStack> ctx, int seconds) throws CommandSyntaxException {
        Player player = single(ctx, "player");
        if (player == null) {
            return 0;
        }
        plugin.flight().debugUse(player, seconds);
        msg(ctx.getSource().getSender(), "debug.flight",
                placeholder("player", player.getName()),
                placeholder("seconds", String.valueOf(seconds)));
        return 1;
    }

    // ------------------------------------------------------------------ compass / perks

    private int compassInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player hunter = single(ctx, "hunter");
        if (hunter == null) {
            return 0;
        }
        Player target = plugin.compass().resolveTarget(hunter);
        if (target == null) {
            msg(ctx.getSource().getSender(), "compass.no-target");
            return 0;
        }
        boolean live = target.getWorld().equals(hunter.getWorld());
        Location lastKnown = plugin.compass().lastKnownLocation(target, hunter.getWorld());
        Location aim = live ? target.getLocation() : lastKnown;
        String mode = live ? "live" : (lastKnown == null ? "none" : "last-known");
        String world = aim == null ? hunter.getWorld().getName() : aim.getWorld().getName();
        String distance = live
                ? String.valueOf(Math.round(Math.sqrt(target.getLocation().distanceSquared(hunter.getLocation()))))
                : "?";
        msg(ctx.getSource().getSender(), "debug.compass.info",
                placeholder("target", target.getName()),
                placeholder("mode", mode),
                placeholder("world", world),
                placeholder("distance", distance));
        return 1;
    }

    private int compassStrip(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = single(ctx, "player");
        if (player == null) {
            return 0;
        }
        int removed = plugin.compass().stripTrackers(player);
        msg(ctx.getSource().getSender(), "debug.compass.stripped",
                placeholder("player", player.getName()),
                placeholder("count", String.valueOf(removed)));
        return 1;
    }

    private int perksReapply(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = single(ctx, "player");
        if (player == null) {
            return 0;
        }
        plugin.perks().applyPerks(player);
        msg(ctx.getSource().getSender(), "debug.perks-reapplied",
                placeholder("player", player.getName()));
        return 1;
    }

    // ------------------------------------------------------------------ tools

    private int cleanupCheck(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        plugin.messages().send(sender, "debug.cleanup.header");
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            int compass = plugin.compass().trackerCount(player);
            int balls = countBalls(player);
            String effects = plugin.perks().debugApplied(player.getUniqueId()).stream()
                    .map(this::effectName).collect(Collectors.joining(", "));
            boolean bossBar = plugin.hud().isBossBarShown(player);
            boolean flight = plugin.flight().hasFlightState(player.getUniqueId());
            plugin.messages().send(sender, "debug.cleanup.player",
                    placeholder("player", player.getName()),
                    placeholder("compass", String.valueOf(compass)),
                    placeholder("balls", String.valueOf(balls)),
                    placeholder("effects", effects.isEmpty() ? "none" : effects),
                    placeholder("bossbar", String.valueOf(bossBar)),
                    placeholder("flight", String.valueOf(flight)));
            plugin.console().info("cleanup-check " + player.getName() + ": compass=" + compass
                    + " balls=" + balls + " effects=" + (effects.isEmpty() ? "none" : effects)
                    + " bossbar=" + bossBar + " flight=" + flight);
        }
        plugin.messages().send(sender, "debug.cleanup.note");
        return 1;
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

    private int fxStartSelf(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getSender() instanceof Player player)) {
            msg(ctx.getSource().getSender(), "general.player-only");
            return 0;
        }
        return fx(ctx, player);
    }

    private int fxStart(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = single(ctx, "player");
        if (player == null) {
            return 0;
        }
        return fx(ctx, player);
    }

    private int fx(CommandContext<CommandSourceStack> ctx, Player target) {
        plugin.startSequence().debugPlayBeginEffects(target);
        msg(ctx.getSource().getSender(), "debug.fx-start", placeholder("player", target.getName()));
        return 1;
    }

    private int logsTest(CommandContext<CommandSourceStack> ctx) {
        plugin.console().info("log test: INFO");
        plugin.console().success("log test: SUCCESS");
        plugin.console().warn("log test: WARN");
        plugin.console().error("log test: ERROR");
        plugin.console().milestone("log test: MILESTONE");
        plugin.console().event("log test: EVENT");
        plugin.console().debug("log test: DEBUG (visible only when debug is on)");
        msg(ctx.getSource().getSender(), "debug.logs-test");
        return 1;
    }

    private int logsDebug(CommandContext<CommandSourceStack> ctx, boolean on) {
        plugin.console().configure(on, plugin.config().fancyLogging());
        msg(ctx.getSource().getSender(), "debug.logs-debug", placeholder("state", on ? "on" : "off"));
        return 1;
    }

    private int statsDump(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        Map<String, Object> snapshot = plugin.stats().debugSnapshot();
        plugin.messages().send(sender, "debug.stats.header");
        if (snapshot.isEmpty()) {
            plugin.messages().send(sender, "debug.stats.empty");
            return 1;
        }
        snapshot.forEach((key, value) -> plugin.messages().send(sender, "debug.stats.entry",
                placeholder("key", key), placeholder("value", String.valueOf(value))));
        return 1;
    }

    private int statsReset(CommandContext<CommandSourceStack> ctx) {
        plugin.stats().debugReset();
        msg(ctx.getSource().getSender(), "debug.stats.reset");
        return 1;
    }

    // ------------------------------------------------------------------ helpers

    private List<Player> players(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        return ctx.getArgument(name, PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
    }

    private Player single(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        List<Player> players = players(ctx, name);
        if (players.isEmpty()) {
            msg(ctx.getSource().getSender(), "debug.no-player");
            return null;
        }
        return players.get(0);
    }

    private Location senderLocation(CommandContext<CommandSourceStack> ctx) {
        if (ctx.getSource().getSender() instanceof Player player) {
            return player.getLocation();
        }
        return null;
    }

    private World senderWorld(CommandContext<CommandSourceStack> ctx) {
        if (ctx.getSource().getSender() instanceof Player player) {
            return player.getWorld();
        }
        return plugin.getServer().getWorlds().get(0);
    }

    private void report(CommandSender sender, String key, String consoleText, TagResolver... resolvers) {
        plugin.messages().send(sender, key, resolvers);
        plugin.console().info(consoleText);
    }

    private void msg(CommandSender sender, String key, TagResolver... resolvers) {
        plugin.messages().send(sender, key, resolvers);
    }

    private static TagResolver placeholder(String name, String value) {
        return Placeholder.unparsed(name, value);
    }

    private String name(UUID id) {
        Player player = plugin.getServer().getPlayer(id);
        return player != null ? player.getName() : id.toString().substring(0, 8);
    }

    private String effectName(PotionEffectType type) {
        return type.getKey().getKey().replace('_', ' ');
    }

    private static String orNone(String value) {
        return value == null || value.isEmpty() ? "none" : value;
    }

    private static String rate(int hits, int runs) {
        return String.format(java.util.Locale.ROOT, "%.1f", hits * 100.0 / runs);
    }
}
