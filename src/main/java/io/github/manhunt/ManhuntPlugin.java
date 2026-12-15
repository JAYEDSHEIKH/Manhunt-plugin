package io.github.manhunt;

import io.github.manhunt.ability.AbilityItems;
import io.github.manhunt.ability.AbilityListener;
import io.github.manhunt.ability.DangerZoneManager;
import io.github.manhunt.ability.FlightManager;
import io.github.manhunt.ability.MilestoneTracker;
import io.github.manhunt.admin.AdminActions;
import io.github.manhunt.admin.Setting;
import io.github.manhunt.api.ManhuntApi;
import io.github.manhunt.api.ManhuntApiImpl;
import io.github.manhunt.command.ManhuntCommand;
import io.github.manhunt.compass.CompassListener;
import io.github.manhunt.compass.CompassManager;
import io.github.manhunt.core.GameManager;
import io.github.manhunt.core.ParticipantAccess;
import io.github.manhunt.debug.DebugCommands;
import io.github.manhunt.debug.DebugGuiExtension;
import io.github.manhunt.debug.DebugVerifyListener;
import io.github.manhunt.debug.DummyManager;
import io.github.manhunt.gui.GuiConfig;
import io.github.manhunt.gui.MenuListener;
import io.github.manhunt.gui.MenuManager;
import io.github.manhunt.gui.Menus;
import io.github.manhunt.hook.LuckPermsHook;
import io.github.manhunt.hook.PlaceholderApiHook;
import io.github.manhunt.hook.SpinIntegration;
import io.github.manhunt.hook.SpinToWinHook;
import io.github.manhunt.metrics.BStats;
import io.github.manhunt.perk.PerkListener;
import io.github.manhunt.perk.PerkManager;
import io.github.manhunt.stats.StatsManager;
import io.github.manhunt.ui.HudManager;
import io.github.manhunt.ui.StartSequence;
import io.github.manhunt.update.UpdateChecker;
import io.github.manhunt.util.ConfigMerger;
import io.github.manhunt.util.ConfigSaver;
import io.github.manhunt.util.ConfigVersion;
import io.github.manhunt.util.ConsoleLogger;
import io.github.manhunt.util.Feedback;
import io.github.manhunt.util.Messages;
import io.github.manhunt.util.PluginConfig;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

/** Entry point. Wiring only. */
public final class ManhuntPlugin extends JavaPlugin {

    private ConsoleLogger console;
    private PluginConfig config;
    private Messages messages;
    private Feedback feedback;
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
    private DebugGuiExtension debugGuiExtension;
    private GuiConfig guiConfig;
    private MenuManager menus;
    private Menus menuFactory;
    private AdminActions adminActions;
    private LuckPermsHook luckPermsHook;
    private PlaceholderApiHook placeholderApiHook;
    private SpinIntegration spinIntegration;
    private UpdateChecker updateChecker;
    private ManhuntApi manhuntApi;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        console = new ConsoleLogger(getComponentLogger());
        config = new PluginConfig(this);
        console.configure(config.debug(), config.fancyLogging());
        // TODO(remove-debug)
        if (!getConfig().contains("debug.commands-enabled")) {
            getConfig().set("debug.commands-enabled", false);
        }
        mergeMainConfig();
        feedback = new Feedback(this);
        messages = new Messages(this);
        messages.load();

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
        debugGuiExtension = new DebugGuiExtension(this); // TODO(remove-debug)
        menus.addExtension(debugGuiExtension); // TODO(remove-debug)
        menuFactory = new Menus(this);
        adminActions = new AdminActions(this);

        registerHooks();
        registerApi();

        updateChecker = new UpdateChecker(this);
        updateChecker.start();
        BStats.start(this);

        registerListeners();
        registerCommands();

        compass.startTask();
        hud.start();

        console.banner(getPluginMeta().getVersion());
        console.success("Config loaded         (config.yml, gui.yml, lang/" + config.language() + ".yml)");
        console.success("Commands registered   (/manhunt, /mh)");
        console.success("Listeners registered  (" + listenerCount() + ")");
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

    private void mergeMainConfig() {
        File file = new File(getDataFolder(), "config.yml");
        YamlConfiguration user = YamlConfiguration.loadConfiguration(file);
        YamlConfiguration defaults = resourceConfig("config.yml");
        if (defaults == null) {
            return;
        }
        try {
            ConfigMerger.Result result = ConfigMerger.merge(file, user, defaults, "config-version",
                    ConfigVersion.CONFIG, new File(getDataFolder(), "backups"));
            if (result.changed()) {
                console.info("config.yml: added " + result.addedKeys().size()
                        + " key(s): " + String.join(", ", result.addedKeys()));
                reloadConfig();
            }
            if (!result.skippedKeys().isEmpty()) {
                console.warn("config.yml: could not add " + result.skippedKeys());
            }
        } catch (IOException ex) {
            console.warn("Could not update config.yml: " + ex.getMessage());
        }
    }

    private YamlConfiguration resourceConfig(String name) {
        try (InputStream stream = getResource(name)) {
            if (stream == null) {
                return null;
            }
            return YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            console.warn("Could not read bundled " + name + ": " + ex.getMessage());
            return null;
        }
    }

    private void registerHooks() {
        if (getServer().getPluginManager().getPlugin("LuckPerms") != null) {
            luckPermsHook = new LuckPermsHook(this);
            luckPermsHook.register();
        } else {
            console.info("LuckPerms not found - context hook disabled.");
        }
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            placeholderApiHook = new PlaceholderApiHook(this);
            placeholderApiHook.register();
        } else {
            console.info("PlaceholderAPI not found - placeholders disabled.");
        }
        if (getServer().getPluginManager().getPlugin("SpinToWin") != null) {
            SpinToWinHook spinToWinHook = new SpinToWinHook(this);
            spinToWinHook.register();
            spinIntegration = spinToWinHook;
        } else {
            console.info("SpinToWin not found - spin hook disabled.");
        }
    }

    private void registerApi() {
        manhuntApi = new ManhuntApiImpl(this);
        getServer().getServicesManager().register(ManhuntApi.class, manhuntApi, this, ServicePriority.Normal);
        console.success("API registered        (ManhuntApi)");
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
        manager.registerEvents(updateChecker, this);
    }

    private int listenerCount() {
        // 7 always-on (game, compass, perk, ability, milestone, menu, update) + 2 debug.
        return 7 + (dummies == null ? 0 : 1) + (debugVerify == null ? 0 : 1);
    }

    private void registerCommands() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(new ManhuntCommand(this, debugCommands).build(),
                        "Manhunt control", List.of("mh")));
    }

    public void reload() {
        config.reload();
        messages.load();
        guiConfig.load();
        console.configure(config.debug(), config.fancyLogging());
        compass.startTask();
        compass.refreshItems();
        updateChecker.start();
        if (game.state() != io.github.manhunt.core.GameState.IDLE) {
            var session = game.session();
            int perTier = config.diamondsPerTier();
            session.setNextDiamondMilestone(((session.diamondsMined() / perTier) + 1) * perTier);
        }
    }

    @Override
    public void onDisable() {
        if (updateChecker != null) {
            updateChecker.shutdown();
        }
        BStats.shutdown();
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
        if (placeholderApiHook != null) {
            placeholderApiHook.unregisterExpansion();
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
        getServer().getServicesManager().unregisterAll(this);
        if (console != null) {
            console.success("Disabled");
        }
    }

    // ------------------------------------------------------------------ contexts

    /** Refreshes LuckPerms contexts for every online player (no-op without LuckPerms). */
    public void refreshLuckPermsContexts() {
        if (luckPermsHook == null) {
            return;
        }
        for (Player player : getServer().getOnlinePlayers()) {
            luckPermsHook.signalContextUpdate(player);
        }
    }

    /** Refreshes the LuckPerms context of one player (no-op without LuckPerms). */
    public void refreshLuckPermsContext(Player player) {
        if (luckPermsHook != null && player != null) {
            luckPermsHook.signalContextUpdate(player);
        }
    }

    // ------------------------------------------------------------------ accessors

    public ConsoleLogger console() {
        return console;
    }

    public PluginConfig config() {
        return config;
    }

    public Messages messages() {
        return messages;
    }

    public Feedback feedback() {
        return feedback;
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

    public DebugCommands debugCommands() { // TODO(remove-debug)
        return debugCommands;
    }

    public DebugGuiExtension debugGuiExtension() { // TODO(remove-debug)
        return debugGuiExtension;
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

    public LuckPermsHook luckPermsHook() {
        return luckPermsHook;
    }

    public PlaceholderApiHook placeholderApiHook() {
        return placeholderApiHook;
    }

    public SpinIntegration spinIntegration() {
        return spinIntegration;
    }

    public UpdateChecker updateChecker() {
        return updateChecker;
    }

    public ManhuntApi manhuntApi() {
        return manhuntApi;
    }

    public void saveConfigPreservingComments() {
        try {
            List<String> paths = new java.util.ArrayList<>(
                    Setting.ALL.stream().map(Setting::path).toList());
            paths.addAll(List.of("config-version", "language", "updates.check", "metrics.enabled",
                    "sounds.success", "sounds.deny", "links.docs", "links.support",
                    "debug.commands-enabled"));
            ConfigSaver.save(new File(getDataFolder(), "config.yml"), getConfig(), paths);
            console.success("Saved config.yml (comments preserved).");
        } catch (Exception ex) {
            console.error("Could not save config.yml: " + ex.getMessage());
        }
    }
}
