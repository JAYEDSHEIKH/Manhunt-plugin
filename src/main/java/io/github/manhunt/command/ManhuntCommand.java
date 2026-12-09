package io.github.manhunt.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.ability.AbilityType;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.Role;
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

    public ManhuntCommand(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("manhunt");
        root.then(admin(roleNode("hunter", Role.HUNTER)));
        root.then(admin(roleNode("runner", Role.RUNNER)));
        root.then(admin(Commands.literal("list").executes(this::listRoles)));
        root.then(admin(Commands.literal("start").executes(ctx -> {
            plugin.game().start(ctx.getSource().getSender());
            return 1;
        })));
        root.then(admin(Commands.literal("stop").executes(ctx -> {
            plugin.game().stop(ctx.getSource().getSender());
            return 1;
        })));
        root.then(admin(effectNode()));
        root.then(Commands.literal("compass")
                .requires(src -> src.getSender() instanceof Player)
                .executes(this::compass));
        root.then(Commands.literal("status")
                .requires(src -> src.getSender().hasPermission("manhunt.status"))
                .executes(this::status));
        root.then(admin(Commands.literal("reload").executes(ctx -> {
            plugin.reload();
            plugin.messages().send(ctx.getSource().getSender(), "general.reloaded");
            return 1;
        })));
        root.then(admin(debugNode()));
        return root.build();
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
        return players.size();
    }

    private int removePlayers(CommandContext<CommandSourceStack> ctx, Role role) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, "players");
        plugin.game().removeFromRole(players, role, ctx.getSource().getSender());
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
                                        .executes(ctx -> clearEffect(ctx, effectType(ctx))))))
                .then(Commands.literal("list")
                        .executes(ctx -> listPerks(ctx, null))
                        .then(Commands.argument("player", ArgumentTypes.player())
                                .executes(ctx -> listPerks(ctx, resolveSingle(ctx, "player")))));
    }

    @SuppressWarnings("unchecked")
    private PotionEffectType effectType(CommandContext<CommandSourceStack> ctx) {
        TypedKey<PotionEffectType> key = (TypedKey<PotionEffectType>) ctx.getArgument("effect", TypedKey.class);
        return Registry.MOB_EFFECT.get(key);
    }

    private int giveEffect(CommandContext<CommandSourceStack> ctx, int amplifier) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, "players");
        PotionEffectType type = effectType(ctx);
        for (Player player : players) {
            plugin.perks().give(player, type, amplifier);
        }
        return players.size();
    }

    private int clearEffect(CommandContext<CommandSourceStack> ctx, PotionEffectType type) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, "players");
        for (Player player : players) {
            plugin.perks().clear(player, type);
        }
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
        return 1;
    }

    private int compass(CommandContext<CommandSourceStack> ctx) {
        Player player = (Player) ctx.getSource().getSender();
        if (!plugin.game().session().isHunter(player.getUniqueId())) {
            plugin.messages().send(player, "compass.only-hunters");
            return 0;
        }
        if (plugin.game().state() == GameState.IDLE) {
            plugin.messages().send(player, "hunt.not-running");
            return 0;
        }
        plugin.compass().giveCompass(player);
        plugin.messages().send(player, "compass.given");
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

    private LiteralArgumentBuilder<CommandSourceStack> debugNode() {
        return Commands.literal("debug")
                .then(Commands.literal("give")
                        .then(Commands.argument("ability", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (AbilityType type : AbilityType.values()) {
                                        builder.suggest(type.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .then(Commands.argument("player", ArgumentTypes.player())
                                        .executes(ctx -> debugGive(ctx, 1))
                                        .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                                                .executes(ctx -> debugGive(ctx,
                                                        IntegerArgumentType.getInteger(ctx, "tier")))))));
    }

    private int debugGive(CommandContext<CommandSourceStack> ctx, int tier) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String id = StringArgumentType.getString(ctx, "ability");
        AbilityType type = AbilityType.fromId(id);
        if (type == null) {
            plugin.messages().send(ctx.getSource().getSender(), "debug.unknown-ability",
                    Placeholder.unparsed("ability", id));
            return 0;
        }
        Player player = resolveSingle(ctx, "player");
        player.getInventory().addItem(plugin.abilityItems().create(type, tier));
        plugin.messages().send(ctx.getSource().getSender(), "debug.gave",
                Placeholder.unparsed("ability", type.display()),
                Placeholder.unparsed("tier", String.valueOf(tier)),
                Placeholder.unparsed("player", player.getName()));
        return 1;
    }

    private List<Player> resolvePlayers(CommandContext<CommandSourceStack> ctx, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return ctx.getArgument(name, PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
    }

    private Player resolveSingle(CommandContext<CommandSourceStack> ctx, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<Player> players = resolvePlayers(ctx, name);
        return players.get(0);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(LiteralArgumentBuilder<CommandSourceStack> node) {
        return node.requires(src -> src.getSender().hasPermission("manhunt.admin"));
    }
}
