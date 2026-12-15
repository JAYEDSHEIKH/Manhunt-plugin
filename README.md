# Manhunt (Dev Beta 6)

A Manhunt plugin for **PaperMC 26.1 - 26.3** (Java 25): hunter compasses, persistent perks,
head start, win conditions, a live HUD, stats, and two "ability balls" (Danger Zone and Flight).

## Build

```bash
./gradlew build          # or: gradle build
```

The plugin jar is written to `build/libs/manhunt-dev-beta-6.jar`. bStats is shaded and
relocated into `io.github.manhunt.libs` by the Shadow plugin.

## Run a test server

```bash
./gradlew runServer
```

Set `online-mode=false` on the test server only so you can join with two clients.

## Commands

`/manhunt` (alias `/mh`)

| Command | Permission |
|---------|------------|
| `menu` | `manhunt.admin.gui` |
| `hunter add/remove <players>` | `manhunt.admin.roles` |
| `runner add/remove <players>` | `manhunt.admin.roles` |
| `list` | `manhunt.admin.roles` |
| `start` / `stop` | `manhunt.admin.hunt` |
| `effect give <players> <effect> [amplifier]` | `manhunt.admin.effects` |
| `effect clear <players> [effect]` | `manhunt.admin.effects` |
| `effect list [player]` | `manhunt.admin.effects` |
| `compass` | hunters only |
| `spin [ui]` | `manhunt.spin` |
| `status` | `manhunt.status` |
| `reload` | `manhunt.admin.settings` |
| `doctor` / `doctor dump` | `manhunt.admin.doctor` |
| `help [page]` | everyone |

`/manhunt help` is paged and clickable in game. It is generated from one command
registry, so it always matches the real command tree (debug commands are excluded).

### Developer debug commands (temporary)

Enable them with `debug.commands-enabled: true` in `config.yml` and **restart** the server.
They require `manhunt.debug` (default: op), separate from `manhunt.admin`. They live under
`/manhunt debug` (or `/mh debug`) and are not shown in the `/` command list or `/manhunt help`.

## Permissions

| Node | Default | Grants |
|------|---------|--------|
| `manhunt.admin` | op | Parent of every admin node below |
| `manhunt.admin.gui` | false | Open the admin GUI |
| `manhunt.admin.hunt` | false | Start, stop, force-win and reset hunts |
| `manhunt.admin.roles` | false | Assign/remove roles and list the roster |
| `manhunt.admin.items` | false | Give compasses, ability balls and kits |
| `manhunt.admin.effects` | false | Manage persistent perks |
| `manhunt.admin.settings` | false | Reload and edit settings; receive update notices |
| `manhunt.admin.doctor` | false | Run `/manhunt doctor` |
| `manhunt.debug` | op | Temporary developer commands |
| `manhunt.status` | true | View hunt status |

## LuckPerms contexts

When LuckPerms is installed, Manhunt registers a context calculator (all LuckPerms code
lives in `LuckPermsHook`). Contexts are recalculated immediately when a role or the hunt
state changes, so rules apply without a relog.

| Context | Values |
|---------|--------|
| `manhunt:state` | `idle`, `countdown`, `headstart`, `running`, `ended` |
| `manhunt:role` | `hunter`, `runner`, `none` |

Example rule (give hunters access to the item menu only while a hunt runs):

```
/lp group hunter permission set manhunt.admin.items true context manhunt:role=hunter
/lp group hunter permission set manhunt.debug false context manhunt:state=idle
```

Without LuckPerms the hook is never created and every context call is a no-op.

## PlaceholderAPI

Soft dependency (`PlaceholderAPI`), isolated in `PlaceholderApiHook`. The expansion
identifier is `manhunt` and it is persistent.

| Placeholder | Value |
|-------------|-------|
| `%manhunt_state%` | `idle`, `countdown`, `headstart`, `running`, `ended` |
| `%manhunt_role%` | Player's role or `none` |
| `%manhunt_target%` | Hunter's current runner target or `none` |
| `%manhunt_distance%` | Distance to the target, or `?` |
| `%manhunt_timer%` | Elapsed hunt time (`mm:ss`) |
| `%manhunt_diamonds%` | Team diamonds mined |
| `%manhunt_diamonds_next%` | Next diamond milestone |
| `%manhunt_hunters%` | Online hunter count |
| `%manhunt_runners_alive%` | Online, non-eliminated runner count |
| `%manhunt_wins%` | Lifetime wins of the player (stats.yml) |
| `%manhunt_deaths%` | Lifetime deaths of the player (stats.yml) |

Debug dummies are never exposed through these placeholders; counts only include real
players. Without PlaceholderAPI the hook is never created.

## SpinToWin

Soft dependency (`SpinToWin`), isolated in `SpinToWinHook`. Manhunt registers an
item hook named `Manhunt` into SpinToWin's hook registry, so SpinToWin rewards and
prices can use `hook-plugin: Manhunt` with `compass`, `danger_zone[;;tier]` or
`flight`. `/manhunt spin [ui]` opens a SpinToWin UI. See `SPINTOWIN-HOOK.md`.
Without SpinToWin the hook is never created.

## Events and API

All events live in `io.github.manhunt.api.event` and are normal Bukkit events.

| Event | Cancellable | Payload |
|-------|-------------|---------|
| `HuntStartEvent` | no | `plugin()` |
| `HuntEndEvent` | no | `winner()`, `durationMillis()`, `diamondsMined()`, `zoneHits()`, `deaths()`, `hunters()`, `runners()`, `roles()` (immutable snapshot) |
| `RunnerEliminatedEvent` | no | `runnerId()`, `runnerName()`, `reason()` |
| `AbilityAwardEvent` | no | `player()`, `ability()`, `tier()`, `source()` (`milestone`, `flight`, `admin`) |
| `AbilityUseEvent` | yes | `player()`, `ability()`, `tier()` |

```java
@EventHandler
public void onAbilityUse(AbilityUseEvent event) {
    if (event.ability() == AbilityType.FLIGHT) {
        event.setCancelled(true); // the ball stays in the inventory
    }
}
```

The read-only `io.github.manhunt.api.ManhuntApi` is registered in the ServicesManager:

```java
ManhuntApi api = getServer().getServicesManager().load(ManhuntApi.class);
GameState state = api.state();
Role role = api.roleOf(playerId);
Map<UUID, Role> roles = api.roles();
long elapsed = api.elapsedMillis();
String timer = api.formattedTimer();
int diamonds = api.diamondsMined();
int next = api.nextDiamondMilestone();
int hunters = api.hunters();
int runners = api.runnersAlive();
```

## Configuration

`config.yml`, `gui.yml` and `lang/<language>.yml` all carry a `config-version`.
On every load, Manhunt merges missing keys from the bundled defaults **without
overwriting user values**. Before a file is changed, a timestamped copy is written to
`plugins/Manhunt/backups/`, and every added key is logged.

### config.yml

| Key | Default | Meaning |
|-----|---------|---------|
| `config-version` | `6` | Managed automatically |
| `language` | `en` | Language file in `lang/`, missing keys fall back to `en` |
| `hunt.countdown-seconds` | `5` | Countdown before the head start |
| `hunt.head-start-seconds` | `30` | Head start length |
| `hunt.freeze-hunters-during-head-start` | `true` | Freeze hunters during the head start |
| `hunt.min-hunters` / `hunt.min-runners` | `1` | Minimum players to start |
| `runners.lives` | `1` | Runner lives |
| `runners.eliminated-gamemode` | `SPECTATOR` | Game mode after elimination |
| `runners.disconnect-grace-seconds` | `60` | Reconnect grace period |
| `compass.update-ticks` | `20` | Compass update period |
| `compass.show-distance` | `true` | Show distance on the action bar |
| `compass.block-moving-to-containers` | `true` | Block storing the tracker |
| `effects.show-particles` / `effects.show-icon` | `false` / `true` | Perk visuals |
| `abilities.danger-zone.*` | see file | Item, tiers, size, chances, damage, max zones |
| `abilities.flight.*` | see file | Item, duration, repeatable, fall immunity |
| `logging.debug` / `logging.fancy` | `false` / `true` | Console verbosity and style |
| `stats.enabled` | `true` | Cumulative stats |
| `updates.check` | `false` | Async update check (source comes from the build) |
| `metrics.enabled` | `true` | bStats (only active when a plugin id is configured) |
| `sounds.success` / `sounds.deny` | orb pickup / bass | Command feedback sounds |
| `links.docs` / `links.support` | empty | URLs shown in Help/Info |
| `debug.commands-enabled` | `false` | Temporary debug commands |

### gui.yml

Titles, filler material, button materials/names and GUI sounds. Missing entries are
merged from the bundled defaults.

### lang/en.yml

Every player-facing string in MiniMessage format. To translate, copy `en.yml` to
`lang/<code>.yml`, translate what you want, and set `language: <code>` in `config.yml`.
Missing keys automatically fall back to English. Only English is shipped; no machine
translations are included.

An old `messages.yml` is migrated automatically: it is backed up into `backups/`, its
customizations are merged into `lang/en.yml`, and the old file is removed.

## /manhunt doctor

`/manhunt doctor` prints plugin/server/Java versions, LuckPerms and PlaceholderAPI hook
status, config validation results (out-of-range or unknown values) and counts of active
tasks, open menus, active zones and dummies. `doctor dump` writes the same report to
`plugins/Manhunt/doctor-<timestamp>.txt` (no secrets). A Doctor button is available in
the GUI Help/Info menu.

## FAQ

**Does `/reload` work?** No. Restart the server. `/manhunt reload` only reloads this
plugin's config, language and GUI files.

**Does hunt state survive a restart?** No, it is in memory only.

**Where are the messages?** `plugins/Manhunt/lang/en.yml`. Edit it and run
`/manhunt reload`.

**Do I need LuckPerms or PlaceholderAPI?** No. Both are soft dependencies; without them
the matching hook is never created.

**Are dummies shown in placeholders?** No. Debug dummies are excluded from all
PlaceholderAPI values.

**Why are update checks / bStats silent?** Both stay inactive until real IDs are set in
`BuildInfo`; the plugin logs a debug message and continues.

**Are ability balls lost on death?** No. Unused balls are returned on respawn and cannot
be dropped. Danger Zone damage uses `Player#damage`, so armor reduces it.

**Where do wins and deaths come from?** `stats.yml`: global hunt totals plus per-player
`players.<uuid>.wins` / `.deaths` used by PlaceholderAPI.
