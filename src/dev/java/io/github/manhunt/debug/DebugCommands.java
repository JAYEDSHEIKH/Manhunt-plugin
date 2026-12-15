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
import io.github.manhunt.core.Participant;
import io.github.manhunt.core.Role;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Development test commands under /manhunt debug. Only compiled into the
 * {@code -Pdev} build; the production jar contains none of this package.
 */
public final class DebugCommands {

    private static final Map<String, List<String>> HELP = new LinkedHashMap<>();

    static {
        HELP.put("scenarios", List.of("scenario-runner", "scenario-hunter", "scenario-portal",
                "scenario-diamonds", "scenario-flight", "scenario-stop"));
        HELP.put("game", List.of("start", "win-runners", "win-hunters", "reset", "state",
                "dummy-spawn", "dummy-tp", "dummy-list", "dummy-clear"));
        HELP.put("items", List.of("give-danger-zone", "give-flight", "give-compass", "give-kit",
                "zone", "zone-clear", "zone-sim", "flight"));
        HELP.put("checks", List.of("verify", "verify-auto-on", "verify-auto-off", "compass-info"));
        HELP.put("tools", List.of("menu", "stats-dump", "stats-reset", "logs-debug-on", "logs-debug-off"));
        HELP.put("tips", List.of("tip-nether", "tip-kill", "tip-gamemode"));
    }

    private final ManhuntPlugin plugin;
    private final DummyManager dummies;
    private final DebugGuiExtension gui;
    private final DebugMessages debugMessages;
    private final java.util.Set<BukkitTask> verifyTasks = new java.util.HashSet<>();
    private final Map<String, Object> scenarioOverrides = new LinkedHashMap<>();
    private boolean verifyAuto;

    public DebugCommands(ManhuntPlugin plugin, DummyManager dummies, DebugGuiExtension gui,
                         DebugMessages debugMessages) {
        this.plugin = plugin;
        this.dummies = dummies;
        this.gui = gui;
        this.debugMessages = debugMessages;
    }

    // ------------------------------------------------------------------ tree

    public void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> debug = Commands.literal("debug")
                .requires(src -> src.getSender().hasPermission("manhunt.admin"))
                .executes(ctx -> help(ctx, null));
        debug.then(Commands.literal("help")
                .executes(ctx -> help(ctx, null))
                .then(Commands.argument("group", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            HELP.keySet().forEach(builder::suggest);
                            return builder.buildFuture();
                        })
                        .executes(ctx -> help(ctx, StringArgumentType.getString(ctx, "group")))));
        debug.then(Commands.literal("menu").executes(this::openDebugMenu));
        debug.then(Commands.literal("scenario")
                .executes(ctx -> help(ctx, "scenarios"))
                .then(Commands.literal("runner")
                        .executes(ctx -> scenario(ctx, "runner", 2))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 10))
                                .executes(ctx -> scenario(ctx, "runner", IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("hunter")
                        .executes(ctx -> scenario(ctx, "hunter", 2))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 10))
                                .executes(ctx -> scenario(ctx, "hunter", IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("portal").executes(ctx -> scenario(ctx, "portal", 1)))
                .then(Commands.literal("diamonds").executes(ctx -> scenario(ctx, "diamonds", 1)))
                .then(Commands.literal("flight").executes(ctx -> scenario(ctx, "flight", 1)))
                .then(Commands.literal("stop").executes(this::scenarioStop)));
        debug.then(dummyNode());
        debug.then(giveNode());
        debug.then(Commands.literal("state").executes(this::state));
        debug.then(Commands.literal("start").executes(this::start));
        debug.then(Commands.literal("win")
                .then(Commands.literal("runners").executes(ctx -> win(ctx, GameManager.Winner.RUNNERS)))
                .then(Commands.literal("hunters").executes(ctx -> win(ctx, GameManager.Winner.HUNTERS))));
        debug.then(Commands.literal("reset").executes(this::reset));
        debug.then(zoneNode());
        debug.then(Commands.literal("zone-sim")
                .then(Commands.argument("runs", IntegerArgumentType.integer(1, 1_000_000))
                        .executes(this::zoneSim)));
        debug.then(Commands.literal("verify")
                .executes(ctx -> verify(ctx.getSource().getSender(), false))
                .then(Commands.literal("auto")
                        .then(Commands.literal("on").executes(ctx -> verifyAuto(ctx, true)))
                        .then(Commands.literal("off").executes(ctx -> verifyAuto(ctx, false)))));
        debug.then(Commands.literal("stats")
                .then(Commands.literal("dump").executes(this::statsDump))
                .then(Commands.literal("reset").executes(this::statsReset)));
        debug.then(Commands.literal("logs")
                .then(Commands.literal("debug")
                        .then(Commands.literal("on").executes(ctx -> logsDebug(ctx, true)))
                        .then(Commands.literal("off").executes(ctx -> logsDebug(ctx, false)))));
        debug.then(Commands.literal("flight")
                .then(Commands.argument("player", ArgumentTypes.player())
                        .executes(ctx -> flight(ctx, plugin.config().flightDurationSeconds()))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 3600))
                                .executes(ctx -> flight(ctx, IntegerArgumentType.getInteger(ctx, "seconds"))))));
        debug.then(Commands.literal("compass")
                .then(Commands.literal("info")
                        .then(Commands.argument("hunter", ArgumentTypes.player()).executes(this::compassInfo))));
        root.then(debug);
    }

    // ------------------------------------------------------------------ help

    private int help(CommandContext<CommandSourceStack> ctx, String group) {
        CommandSender sender = ctx.getSource().getSender();
        if (group == null) {
            sendHelpLine(sender, "debug.help.title");
            for (String name : HELP.keySet()) {
                sendHelpLine(sender, "debug.help.group",
                        placeholder("group", name),
                        placeholder("label", debugMessages.string("debug.help.groups." + name + ".label")),
                        placeholder("description", debugMessages.string("debug.help.groups." + name + ".description")));
            }
            sendHelpLine(sender, "debug.help.hint");
            return 1;
        }
        if (!HELP.containsKey(group)) {
            fail(sender, "debug.help.unknown-group", "debug.usage.help",
                    placeholder("group", group));
            return 0;
        }
        sendHelpLine(sender, "debug.help.group-title",
                placeholder("label", debugMessages.string("debug.help.groups." + group + ".label")),
                placeholder("description", debugMessages.string("debug.help.groups." + group + ".description")));
        for (String id : HELP.get(group)) {
            String command = debugMessages.string("debug.help.entries." + id + ".command");
            boolean runnable = debugMessages.getBoolean("debug.help.entries." + id + ".run", false);
            sendHelpLine(sender, runnable ? "debug.help.entry-run" : "debug.help.entry",
                    placeholder("command", command),
                    placeholder("usage", debugMessages.string("debug.help.entries." + id + ".usage")),
                    placeholder("description", debugMessages.string("debug.help.entries." + id + ".description")));
        }
        return 1;
    }

    private void sendHelpLine(CommandSender sender, String key, TagResolver... resolvers) {
        sender.sendMessage(debugMessages.raw(key, resolvers));
    }

    private int openDebugMenu(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!(sender instanceof Player player)) {
            fail(sender, "debug.players-only", "debug.usage.menu");
            return 0;
        }
        plugin.menus().open(player, gui.debugMenu());
        return 1;
    }

    // ------------------------------------------------------------------ scenarios

    private int scenario(CommandContext<CommandSourceStack> ctx, String name, int count) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        if (!(sender instanceof Player player)) {
            fail(sender, "debug.players-only", "debug.usage.scenario");
            return 0;
        }
        restoreScenarioOverrides();
        dummies.clear();
        if (plugin.game().state() != io.github.manhunt.core.GameState.IDLE) {
            plugin.game().shutdown();
        }
        plugin.game().session().reset();

        boolean started = false;
        try {
            applyScenarioOverride("hunt.countdown-seconds", 3);
            applyScenarioOverride("hunt.head-start-seconds", 5);
            applyScenarioOverride("abilities.danger-zone.diamonds-per-tier", 3);

            HuntSession session = plugin.game().session();
            switch (name) {
                case "runner" -> {
                    session.roles().put(player.getUniqueId(), Role.RUNNER);
                    dummies.spawn(Role.HUNTER, count, player.getLocation());
                }
                case "hunter" -> {
                    session.roles().put(player.getUniqueId(), Role.HUNTER);
                    dummies.spawn(Role.RUNNER, count, player.getLocation());
                }
                default -> {
                    session.roles().put(player.getUniqueId(), Role.HUNTER);
                    dummies.spawn(Role.RUNNER, 1, player.getLocation());
                }
            }

            if (name.equals("diamonds")) {
                placeDiamondPatch(player);
                player.getInventory().addItem(new ItemStack(Material.IRON_PICKAXE));
            }

            started = plugin.game().start(player);
        } finally {
            if (!started) {
                dummies.clear();
                restoreScenarioOverrides();
            }
        }
        if (!started) {
            msg(sender, "debug.scenario.failed", placeholder("scenario", name));
            return 0;
        }
        msg(sender, "debug.scenario.started", placeholder("scenario", name));
        msg(sender, "debug.scenario.check." + name);
        return 1;
    }

    private void applyScenarioOverride(String path, Object value) {
        if (!scenarioOverrides.containsKey(path)) {
            scenarioOverrides.put(path, plugin.getConfig().get(path));
        }
        plugin.getConfig().set(path, value);
    }

    /** Restores config values changed by the last scenario. Safe to call repeatedly. */
    public void restoreScenarioOverrides() {
        if (scenarioOverrides.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : scenarioOverrides.entrySet()) {
            plugin.getConfig().set(entry.getKey(), entry.getValue());
        }
        scenarioOverrides.clear();
    }

    private void placeDiamondPatch(Player player) {
        Block target = player.getTargetBlockExact(10);
        Location base = target != null ? target.getLocation() : player.getLocation().clone()
                .add(player.getLocation().getDirection().multiply(4));
        World world = base.getWorld();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                world.getBlockAt(base.getBlockX() + dx, base.getBlockY() + dy, base.getBlockZ()).setType(Material.DIAMOND_ORE);
            }
        }
    }

    private int scenarioStop(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        dummies.clear();
        plugin.game().shutdown();
        restoreScenarioOverrides();
        plugin.reload();
        plugin.game().session().reset();
        msg(sender, "debug.scenario.stopped");
        return 1;
    }

    // ------------------------------------------------------------------ dummies

    private LiteralArgumentBuilder<CommandSourceStack> dummyNode() {
        return Commands.literal("dummy")
                .then(Commands.literal("spawn")
                        .then(Commands.literal("hunter")
                                .executes(ctx -> spawnDummies(ctx, Role.HUNTER, 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 20))
                                        .executes(ctx -> spawnDummies(ctx, Role.HUNTER,
                                                IntegerArgumentType.getInteger(ctx, "count")))))
                        .then(Commands.literal("runner")
                                .executes(ctx -> spawnDummies(ctx, Role.RUNNER, 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 20))
                                        .executes(ctx -> spawnDummies(ctx, Role.RUNNER,
                                                IntegerArgumentType.getInteger(ctx, "count"))))))
                .then(tpNode())
                .then(Commands.literal("list").executes(this::listDummies))
                .then(Commands.literal("clear").executes(this::clearDummies));
    }

    private LiteralArgumentBuilder<CommandSourceStack> tpNode() {
        LiteralArgumentBuilder<CommandSourceStack> tp = Commands.literal("tp");
        var allNode = Commands.literal("all");
        addDimensionNodes(allNode, null, true);
        tp.then(allNode);
        var indexNode = Commands.argument("index", IntegerArgumentType.integer(1, 1000));
        addDimensionNodes(indexNode, "index", false);
        tp.then(indexNode);
        return tp;
    }

    private void addDimensionNodes(com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> parent,
                                   String indexArgument, boolean all) {
        parent.then(Commands.literal("here")
                .executes(ctx -> tpDummies(ctx, indexArgument, all, "here")));
        for (String dimension : List.of("overworld", "nether", "end")) {
            parent.then(Commands.literal(dimension)
                    .executes(ctx -> tpDummies(ctx, indexArgument, all, dimension)));
        }
    }

    private int spawnDummies(CommandContext<CommandSourceStack> ctx, Role role, int count) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        Location base = sender instanceof Player player
                ? player.getLocation()
                : plugin.getServer().getWorlds().get(0).getSpawnLocation();
        int spawned = dummies.spawn(role, count, base).size();
        msg(sender, "debug.dummy.spawned",
                placeholder("count", String.valueOf(spawned)),
                placeholder("role", role.name()));
        return spawned;
    }

    private int tpDummies(CommandContext<CommandSourceStack> ctx, String indexArgument, boolean all, String dimension) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        Location target;
        if (dimension.equals("here")) {
            if (!(sender instanceof Player player)) {
                fail(sender, "debug.players-only", "debug.usage.dummy");
                return 0;
            }
            target = player.getLocation();
        } else {
            World world = worldFor(dimension);
            if (world == null) {
                fail(sender, "debug.dummy.missing-world", "debug.usage.dummy",
                        placeholder("dimension", dimension));
                return 0;
            }
            target = world.getSpawnLocation();
        }
        List<DummyManager.Dummy> targets = new ArrayList<>();
        List<DummyManager.Dummy> allDummies = new ArrayList<>(dummies.dummies());
        if (all) {
            targets.addAll(allDummies);
        } else if (indexArgument != null) {
            int index = IntegerArgumentType.getInteger(ctx, indexArgument);
            if (index < 1 || index > allDummies.size()) {
                fail(sender, "debug.dummy.missing", "debug.usage.dummy",
                        placeholder("index", String.valueOf(index)));
                return 0;
            }
            targets.add(allDummies.get(index - 1));
        }
        if (targets.isEmpty()) {
            msg(sender, "debug.dummy.none");
            return 0;
        }
        for (DummyManager.Dummy dummy : targets) {
            dummies.teleport(dummy, target);
            msg(sender, "debug.dummy.teleported",
                    placeholder("name", dummy.name()),
                    placeholder("dimension", dimension));
        }
        return targets.size();
    }

    private World worldFor(String dimension) {
        World.Environment environment = switch (dimension) {
            case "nether" -> World.Environment.NETHER;
            case "end" -> World.Environment.THE_END;
            default -> World.Environment.NORMAL;
        };
        for (World world : plugin.getServer().getWorlds()) {
            if (world.getEnvironment() == environment) {
                return world;
            }
        }
        return null;
    }

    private int listDummies(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        if (dummies.isEmpty()) {
            msg(sender, "debug.dummy.none");
            return 1;
        }
        msg(sender, "debug.dummy.list-header");
        for (DummyManager.Dummy dummy : dummies.dummies()) {
            Participant participant = plugin.participants().resolve(dummy.id());
            Location location = participant == null ? null : participant.location();
            msg(sender, "debug.dummy.list-entry",
                    placeholder("name", dummy.name()),
                    placeholder("role", dummy.role().name()),
                    placeholder("world", location == null ? "?" : location.getWorld().getName()),
                    placeholder("x", location == null ? "?" : String.valueOf(location.getBlockX())),
                    placeholder("y", location == null ? "?" : String.valueOf(location.getBlockY())),
                    placeholder("z", location == null ? "?" : String.valueOf(location.getBlockZ())),
                    placeholder("id", dummy.id().toString().substring(0, 8)));
        }
        return 1;
    }

    private int clearDummies(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        dummies.clear();
        msg(sender, "debug.dummy.cleared");
        return 1;
    }

    // ------------------------------------------------------------------ items

    private LiteralArgumentBuilder<CommandSourceStack> giveNode() {
        return Commands.literal("give")
                .then(Commands.argument("ability", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            builder.suggest("danger_zone");
                            builder.suggest("flight");
                            builder.suggest("compass");
                            builder.suggest("kit");
                            return builder.buildFuture();
                        })
                        .then(Commands.argument("players", ArgumentTypes.players())
                                .executes(ctx -> give(ctx, 1))
                                .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                                        .executes(ctx -> give(ctx, IntegerArgumentType.getInteger(ctx, "tier"))))));
    }

    private int give(CommandContext<CommandSourceStack> ctx, int tier) throws CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        String id = StringArgumentType.getString(ctx, "ability");
        List<Player> players = players(ctx, "players");
        if (players.isEmpty()) {
            fail(sender, "debug.no-player", "debug.usage.give");
            return 0;
        }
        int clamped = Math.max(1, Math.min(plugin.config().maxTier(), tier));
        for (Player player : players) {
            if (id.equalsIgnoreCase("compass")) {
                plugin.compass().giveCompass(player);
                msg(sender, "debug.give-compass", placeholder("player", player.getName()));
            } else if (id.equalsIgnoreCase("kit")) {
                plugin.compass().giveCompass(player);
                for (AbilityType type : AbilityType.values()) {
                    giveItem(player, plugin.abilityItems().create(type, clamped));
                }
                msg(sender, "debug.give-kit", placeholder("player", player.getName()));
            } else {
                AbilityType type = AbilityType.fromId(id);
                if (type == null) {
                    fail(sender, "debug.unknown-ability", "debug.usage.give",
                            placeholder("ability", id));
                    return 0;
                }
                giveItem(player, plugin.abilityItems().create(type, clamped));
                msg(sender, "debug.give",
                        placeholder("ability", type.display()),
                        placeholder("tier", String.valueOf(clamped)),
                        placeholder("player", player.getName()));
            }
        }
        return players.size();
    }

    private void giveItem(Player player, ItemStack stack) {
        var leftover = player.getInventory().addItem(stack);
        for (ItemStack remaining : leftover.values()) {
            var item = player.getWorld().dropItemNaturally(player.getLocation(), remaining);
            item.setOwner(player.getUniqueId());
            item.setPickupDelay(0);
        }
    }

    // ------------------------------------------------------------------ game flow

    private int start(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        if (!plugin.game().forceStart(sender)) {
            msg(sender, "debug.usage-line",
                    placeholder("usage", debugMessages.string("debug.usage.start")));
            return 0;
        }
        msg(sender, "debug.start");
        return 1;
    }

    private int win(CommandContext<CommandSourceStack> ctx, GameManager.Winner winner) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        if (!plugin.game().endHunt(winner)) {
            fail(sender, "hunt.not-running", "debug.usage.win");
            return 0;
        }
        msg(sender, "debug.win", placeholder("winner", winner.name()));
        return 1;
    }

    private int reset(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        plugin.game().shutdown();
        msg(sender, "debug.reset");
        return 1;
    }

    private int state(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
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
        String perks = plugin.getServer().getOnlinePlayers().stream()
                .map(player -> {
                    var assigned = plugin.perks().perksOf(player.getUniqueId());
                    return assigned.isEmpty() ? "" : player.getName() + "=" + assigned.stream()
                            .map(perk -> effectName(perk.type()) + " " + (perk.amplifier() + 1))
                            .collect(Collectors.joining("/"));
                })
                .filter(text -> !text.isEmpty())
                .collect(Collectors.joining(", "));
        String dummyNames = dummies.dummies().stream()
                .map(dummy -> dummy.name() + "(" + dummy.role() + ")")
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
        report(sender, "debug.state.dummies", "Dummies: " + orNone(dummyNames),
                placeholder("dummies", orNone(dummyNames)));
        return 1;
    }

    // ------------------------------------------------------------------ zone

    private LiteralArgumentBuilder<CommandSourceStack> zoneNode() {
        return Commands.literal("zone")
                .executes(ctx -> placeZone(ctx, 1, senderLocation(ctx)))
                .then(Commands.literal("here")
                        .executes(ctx -> placeZone(ctx, 1, senderLocation(ctx))))
                .then(Commands.literal("clear").executes(this::zoneClear))
                .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                        .executes(ctx -> placeZone(ctx, IntegerArgumentType.getInteger(ctx, "tier"),
                                senderLocation(ctx)))
                        .then(Commands.literal("here")
                                .executes(ctx -> placeZone(ctx, IntegerArgumentType.getInteger(ctx, "tier"),
                                        senderLocation(ctx))))
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(ctx -> placeZone(ctx,
                                                        IntegerArgumentType.getInteger(ctx, "tier"),
                                                        new Location(senderWorld(ctx),
                                                                IntegerArgumentType.getInteger(ctx, "x"),
                                                                IntegerArgumentType.getInteger(ctx, "y"),
                                                                IntegerArgumentType.getInteger(ctx, "z"))))))));
    }

    private int placeZone(CommandContext<CommandSourceStack> ctx, int tier, Location location) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        if (location == null) {
            fail(sender, "debug.players-only", "debug.usage.zone");
            return 0;
        }
        if (plugin.game().state() != io.github.manhunt.core.GameState.RUNNING) {
            fail(sender, "ability.not-running", "debug.usage.zone");
            return 0;
        }
        int clamped = Math.max(1, Math.min(plugin.config().maxTier(), tier));
        if (!plugin.dangerZones().placeAt(location, clamped)) {
            fail(sender, "debug.zone.max", "debug.usage.zone");
            return 0;
        }
        msg(sender, "debug.zone.placed",
                placeholder("tier", String.valueOf(clamped)),
                placeholder("location", location.getBlockX() + ", " + location.getBlockY() + ", "
                        + location.getBlockZ() + " (" + location.getWorld().getName() + ")"));
        return 1;
    }

    private int zoneClear(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        plugin.dangerZones().shutdown();
        msg(sender, "debug.zone.cleared");
        return 1;
    }

    private int zoneSim(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        int runs = IntegerArgumentType.getInteger(ctx, "runs");
        int[] hits = simulateHits(runs);
        msg(sender, "debug.zone-sim",
                placeholder("runs", String.valueOf(runs)),
                placeholder("runner", String.valueOf(hits[0])),
                placeholder("runner-rate", rate(hits[0], runs)),
                placeholder("hunter", String.valueOf(hits[1])),
                placeholder("hunter-rate", rate(hits[1], runs)));
        return 1;
    }

    private int flight(CommandContext<CommandSourceStack> ctx, int seconds) throws CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        Player player = single(ctx, "player");
        if (player == null) {
            return 0;
        }
        if (!startFlight(player, seconds)) {
            fail(sender, "debug.flight-failed", "debug.usage.flight",
                    placeholder("player", player.getName()),
                    placeholder("seconds", String.valueOf(seconds)));
            return 0;
        }
        msg(sender, "debug.flight",
                placeholder("player", player.getName()),
                placeholder("seconds", String.valueOf(seconds)));
        return 1;
    }

    private int compassInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        Player hunter = single(ctx, "hunter");
        if (hunter == null) {
            return 0;
        }
        Participant target = plugin.compass().resolveTarget(hunter);
        if (target == null) {
            msg(sender, "compass.no-target");
            return 0;
        }
        boolean live = target.world().equals(hunter.getWorld());
        Location lastKnown = plugin.compass().lastKnownLocation(target.uuid(), hunter.getWorld());
        Location aim = live ? target.location() : lastKnown;
        String mode = live ? "live" : (lastKnown == null ? "none" : "last-known");
        String world = aim == null ? hunter.getWorld().getName() : aim.getWorld().getName();
        String distance = live
                ? String.valueOf(Math.round(Math.sqrt(target.location().distanceSquared(hunter.getLocation()))))
                : "?";
        msg(sender, "debug.compass.info",
                placeholder("target", target.displayName()),
                placeholder("mode", mode),
                placeholder("world", world),
                placeholder("distance", distance));
        return 1;
    }

    // ------------------------------------------------------------------ verify

    private int verify(CommandSender sender, boolean compact) {
        if (!enabled(sender)) {
            return 0;
        }
        List<String[]> failures = new ArrayList<>();
        checkRule(sender, "compass", compassFailure(), compact, failures);
        checkRule(sender, "leftovers", leftoversFailure(), compact, failures);
        checkRule(sender, "perks", perksFailure(), compact, failures);

        if (compact) {
            if (failures.isEmpty()) {
                msg(sender, "debug.verify.auto-pass");
            } else {
                for (String[] failure : failures) {
                    msg(sender, "debug.verify.fail",
                            placeholder("rule", failure[0]), placeholder("details", failure[1]));
                }
            }
        } else if (failures.isEmpty()) {
            msg(sender, "debug.verify.summary-pass");
        }
        plugin.console().info("verify: " + (failures.isEmpty()
                ? "PASS"
                : "FAIL " + failures.stream().map(f -> f[0] + "=" + f[1]).collect(Collectors.joining("; "))));
        return failures.isEmpty() ? 3 : 0;
    }

    private void checkRule(CommandSender sender, String ruleId, String failure,
                           boolean compact, List<String[]> failures) {
        String rule = debugMessages.string("debug.verify.rule." + ruleId);
        if (failure == null) {
            if (!compact) {
                msg(sender, "debug.verify.pass", placeholder("rule", rule));
            }
        } else {
            failures.add(new String[]{rule, failure});
            if (!compact) {
                msg(sender, "debug.verify.fail",
                        placeholder("rule", rule), placeholder("details", failure));
            }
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
        if (!plugin.game().state().equals(io.github.manhunt.core.GameState.IDLE)) {
            return null;
        }
        List<String> failures = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            int balls = countBalls(player);
            if (balls > 0) {
                failures.add(player.getName() + " balls=" + balls);
            }
            var effects = plugin.perks().appliedEffects(player.getUniqueId());
            if (!effects.isEmpty()) {
                failures.add(player.getName() + " effects=" + effects);
            }

        }
        if (!plugin.game().session().activeZones().isEmpty()) {
            failures.add("zones=" + plugin.game().session().activeZones().size());
        }
        if (!dummies.isEmpty()) {
            failures.add("dummies=" + dummies.dummies().size());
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
            List<io.github.manhunt.perk.Perk> assigned = plugin.perks().perksOf(player.getUniqueId());
            var applied = plugin.perks().appliedEffects(player.getUniqueId());
            for (var perk : assigned) {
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

    private int verifyAuto(CommandContext<CommandSourceStack> ctx, boolean on) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        verifyAuto = on;
        msg(sender, "debug.verify.auto", placeholder("state", on ? "on" : "off"));
        return 1;
    }

    public boolean verifyAuto() {
        return verifyAuto;
    }

    public void runVerify(CommandSender sender) {
        verify(sender, true);
    }

    public void scheduleVerify(CommandSender sender) {
        if (!verifyAuto) {
            return;
        }
        BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (sender instanceof Player player && !player.isOnline()) {
                return;
            }
            verify(sender, true);
        }, 2L);
        verifyTasks.add(task);
    }

    public void shutdown() {
        for (BukkitTask task : verifyTasks) {
            task.cancel();
        }
        verifyTasks.clear();
    }

    /** Scheduled tasks owned by this manager, for diagnostics. */
    public int activeTaskCount() {
        return verifyTasks.size();
    }

    // ------------------------------------------------------------------ stats / logs

    private int statsDump(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        Map<String, Object> snapshot = plugin.stats().snapshot();
        msg(sender, "debug.stats.header");
        if (snapshot.isEmpty()) {
            msg(sender, "debug.stats.empty");
            return 1;
        }
        snapshot.forEach((key, value) -> msg(sender, "debug.stats.entry",
                placeholder("key", key), placeholder("value", String.valueOf(value))));
        return 1;
    }

    private int statsReset(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        plugin.stats().reset();
        msg(sender, "debug.stats.reset");
        return 1;
    }

    private int logsDebug(CommandContext<CommandSourceStack> ctx, boolean on) {
        CommandSender sender = ctx.getSource().getSender();
        if (!enabled(sender)) {
            return 0;
        }
        plugin.console().configure(on, plugin.config().fancyLogging());
        msg(sender, "debug.logs-debug", placeholder("state", on ? "on" : "off"));
        return 1;
    }

    // ------------------------------------------------------------------ helpers

    private boolean enabled(CommandSender sender) {
        return true;
    }

    private int[] simulateHits(int runs) {
        int runner = 0;
        int hunter = 0;
        int runnerChance = plugin.config().runnerChance();
        int hunterChance = plugin.config().hunterChance();
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < runs; i++) {
            if (random.nextInt(100) < runnerChance) {
                runner++;
            }
            if (random.nextInt(100) < hunterChance) {
                hunter++;
            }
        }
        return new int[]{runner, hunter};
    }

    private boolean startFlight(Player player, int seconds) {
        int oldDuration = plugin.getConfig().getInt("abilities.flight.duration-seconds", 10);
        boolean oldRepeatable = plugin.getConfig().getBoolean("abilities.flight.repeatable", false);
        plugin.getConfig().set("abilities.flight.duration-seconds", Math.max(1, Math.min(3600, seconds)));
        plugin.getConfig().set("abilities.flight.repeatable", true);
        try {
            return plugin.flight().use(player);
        } finally {
            plugin.getConfig().set("abilities.flight.duration-seconds", oldDuration);
            plugin.getConfig().set("abilities.flight.repeatable", oldRepeatable);
        }
    }

    private void fail(CommandSender sender, String messageKey, String usageKey, TagResolver... resolvers) {
        msg(sender, messageKey, resolvers);
        msg(sender, "debug.usage-line", placeholder("usage", debugMessages.string(usageKey)));
    }

    private List<Player> players(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        return ctx.getArgument(name, PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
    }

    private Player single(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        List<Player> players = players(ctx, name);
        if (players.isEmpty()) {
            fail(ctx.getSource().getSender(), "debug.no-player", "debug.usage.player");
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

    private void report(CommandSender sender, String key, String consoleText, TagResolver... resolvers) {
        msg(sender, key, resolvers);
        plugin.console().info(consoleText);
    }

    private void msg(CommandSender sender, String key, TagResolver... resolvers) {
        if (key.startsWith("debug.")) {
            debugMessages.send(sender, key, resolvers);
        } else {
            plugin.messages().send(sender, key, resolvers);
        }
    }

    private static TagResolver placeholder(String name, String value) {
        return Placeholder.unparsed(name, value);
    }

    private String name(UUID id) {
        Participant participant = plugin.participants().resolve(id);
        if (participant != null) {
            return participant.displayName();
        }
        return id.toString().substring(0, 8);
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
