package io.github.manhunt;

import io.github.manhunt.ability.AbilityItems;
import io.github.manhunt.ability.AbilityListener;
import io.github.manhunt.ability.DangerZoneManager;
import io.github.manhunt.ability.FlightManager;
import io.github.manhunt.ability.MilestoneTracker;
import io.github.manhunt.command.ManhuntCommand;
import io.github.manhunt.compass.CompassListener;
import io.github.manhunt.compass.CompassManager;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.ParticipantAccess;
import io.github.manhunt.admin.AdminActions;
import io.github.manhunt.gui.GuiConfig;
import io.github.manhunt.gui.MenuListener;
import io.github.manhunt.gui.MenuManager;
import io.github.manhunt.gui.Menus;
import io.github.manhunt.hook.LuckPermsHook;
import io.github.manhunt.debug.DebugCommands;
import io.github.manhunt.debug.DebugVerifyListener;
import io.github.manhunt.debug.DummyManager;
import io.github.manhunt.debug.DebugGuiExtension;
import io.github.manhunt.admin.Setting;
import io.github.manhunt.util.ConfigSaver;
import io.github.manhunt.perk.PerkListener;
import io.github.manhunt.perk.PerkManager;
import io.github.manhunt.stats.StatsManager;
import io.github.manhunt.ui.HudManager;
import io.github.manhunt.ui.StartSequence;
import io.github.manhunt.util.ConsoleLogger;
import io.github.manhunt.util.Messages;
import io.github.manhunt.util.PluginConfig;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.List;
import org.bukkit.plugin.java.JavaPlugin;

/** Entry point. Wiring only. */
public final class ManhuntPlugin extends JavaPlugin {

    private ConsoleLogger console;
    private PluginConfig config;
    private Messages messages;
    private GameManager game;
    private ParticipantAccess participants;
    private CompassManager compass;
    private PerkManager perks;
    private AbilityItems abilityItems;
    private DangerZoneManager dangerZones;
    private FlightManager flight;
    private HudManager hud;
    private StartSequence startSequence;
    private StatsManager stats;
    private MilestoneTracker milestones;
    private DummyManager dummies;
    private DebugCommands debugCommands;
    private DebugVerifyListener debugVerify;
    private GuiConfig guiConfig;
    private MenuManager menus;
    private Menus menuFactory;
    private AdminActions adminActions;
    private LuckPermsHook luckPermsHook;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // TODO(remove-debug)
        if (!getConfig().contains("debug.commands-enabled")) {
            getConfig().set("debug.commands-enabled", false);
            saveConfig();
        }
        config = new PluginConfig(this);
        messages = new Messages(this);
        messages.load();
        console = new ConsoleLogger(getComponentLogger());
        console.configure(config.debug(), config.fancyLogging());

        game = new GameManager(this);
        participants = new ParticipantAccess(this);
        compass = new CompassManager(this);
        perks = new PerkManager(this);
        abilityItems = new AbilityItems(this);
        dangerZones = new DangerZoneManager(this);
        flight = new FlightManager(this);
        hud = new HudManager(this);
        startSequence = new StartSequence(this);
        milestones = new MilestoneTracker(this);
        dummies = new DummyManager(this);
        debugCommands = new DebugCommands(this); // TODO(remove-debug)
        debugVerify = new DebugVerifyListener(this, debugCommands); // TODO(remove-debug)
        stats = new StatsManager(this);
        stats.load();
        guiConfig = new GuiConfig(this);
        guiConfig.load();
        menus = new MenuManager(this);
        menus.start();
        menus.addExtension(new DebugGuiExtension(this)); // TODO(remove-debug)
        menuFactory = new Menus(this);
        adminActions = new AdminActions(this);
        if (getServer().getPluginManager().getPlugin("LuckPerms") != null) {
            luckPermsHook = new LuckPermsHook(this);
            luckPermsHook.register();
        } else {
            console.info("LuckPerms not found - context hook disabled.");
        }

        registerListeners();
        registerCommands();

        compass.startTask();
        hud.start();

        console.banner(getPluginMeta().getVersion());
        console.success("Config loaded         (config.yml, messages.yml)");
        console.success("Commands registered   (/manhunt, /mh)");
        console.success("Listeners registered  (5)");
        console.success("Ready");
        if (config.debugCommandsEnabled()) { // TODO(remove-debug)
            console.warn("!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
            console.warn("DEBUG COMMANDS ENABLED - do not run this on production!");
            console.warn("Set debug.commands-enabled: false in config.yml to disable.");
            console.warn("!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
        } else { // TODO(remove-debug)
            console.info("Debug commands disabled (debug.commands-enabled=false).");
        }
    }

    private void registerListeners() {
        var manager = getServer().getPluginManager();
        manager.registerEvents(game, this);
        manager.registerEvents(new CompassListener(this), this);
        manager.registerEvents(new PerkListener(this), this);
        manager.registerEvents(new AbilityListener(this), this);
        manager.registerEvents(milestones, this);
        manager.registerEvents(dummies, this); // TODO(remove-debug)
        manager.registerEvents(debugVerify, this); // TODO(remove-debug)
        manager.registerEvents(new MenuListener(this), this);
    }

    private void registerCommands() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(new ManhuntCommand(this, debugCommands).build(),
                        "Manhunt control", List.of("mh")));
    }

    public void reload() {
        config.reload();
        messages.load();
        console.configure(config.debug(), config.fancyLogging());
        compass.startTask();
        compass.refreshItems();
        if (game.state() != io.github.manhunt.core.GameState.IDLE) {
            var session = game.session();
            int perTier = config.diamondsPerTier();
            session.setNextDiamondMilestone(((session.diamondsMined() / perTier) + 1) * perTier);
        }
    }

    @Override
    public void onDisable() {
        if (game != null) {
            game.shutdown();
        }
        if (dummies != null) { // TODO(remove-debug)
            dummies.shutdown();
        }
        if (debugCommands != null) { // TODO(remove-debug)
            debugCommands.shutdown();
        }
        if (menus != null) {
            menus.shutdown();
        }
        if (luckPermsHook != null) {
            luckPermsHook.unregister();
        }
        if (compass != null) {
            compass.shutdown();
        }
        if (hud != null) {
            hud.shutdown();
        }
        if (startSequence != null) {
            startSequence.shutdown();
        }
        if (stats != null) {
            stats.save();
        }
        if (console != null) {
            console.success("Disabled");
        }
    }

    public ConsoleLogger console() {
        return console;
    }

    public PluginConfig config() {
        return config;
    }

    public Messages messages() {
        return messages;
    }

    public GameManager game() {
        return game;
    }

    public ParticipantAccess participants() {
        return participants;
    }

    public CompassManager compass() {
        return compass;
    }

    public PerkManager perks() {
        return perks;
    }

    public AbilityItems abilityItems() {
        return abilityItems;
    }

    public DangerZoneManager dangerZones() {
        return dangerZones;
    }

    public FlightManager flight() {
        return flight;
    }

    public HudManager hud() {
        return hud;
    }

    public StartSequence startSequence() {
        return startSequence;
    }

    public StatsManager stats() {
        return stats;
    }

    public MilestoneTracker milestones() {
        return milestones;
    }

    public DummyManager dummies() {
        return dummies;
    }

    public DebugVerifyListener debugVerify() {
        return debugVerify;
    }

    public GuiConfig guiConfig() {
        return guiConfig;
    }

    public MenuManager menus() {
        return menus;
    }

    public Menus menuFactory() {
        return menuFactory;
    }

    public AdminActions adminActions() {
        return adminActions;
    }

    public void saveConfigPreservingComments() {
        try {
            List<String> paths = new java.util.ArrayList<>(
                    Setting.ALL.stream().map(Setting::path).toList());
            paths.add("debug.commands-enabled");
            ConfigSaver.save(new java.io.File(getDataFolder(), "config.yml"), getConfig(), paths);
            console.success("Saved config.yml (comments preserved).");
        } catch (Exception ex) {
            console.error("Could not save config.yml: " + ex.getMessage());
        }
    }
}
